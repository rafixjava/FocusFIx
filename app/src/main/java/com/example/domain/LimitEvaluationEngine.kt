package com.example.domain

import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

data class LimitRule(
    val id: Long,
    val name: String,
    val isGroup: Boolean,
    val dailyLimitMs: Long,
    val isPaused: Boolean,
    val packageNames: Set<String>,
    val createdAtEpochMs: Long = 0L,
)

data class LimitProgress(
    val rule: LimitRule,
    val usedMs: Long,
    val remainingMs: Long,
    val fractionUsed: Float,
    val isReached: Boolean,
)

enum class WarningKind(val thresholdKey: String) {
    EIGHTY_PERCENT("80"),
    ONE_MINUTE_LEFT("1m"),
}

data class WarningTrigger(
    val limitId: Long,
    val limitName: String,
    val kind: WarningKind,
    val remainingMs: Long,
    val dayKey: String,
) {
    val dedupeKey: String
        get() = LimitEvaluationEngine.warningKey(dayKey, limitId, kind)
}

data class DailyBarPoint(
    val dayKey: String,
    val weekdayLetter: String,
    val shortDateLabel: String,
    val totalUsageMs: Long,
    val isToday: Boolean,
)

data class BudgetSummary(
    val hasActiveLimits: Boolean,
    val budgetProgress: Float?,
    val remainingMs: Long?,
    val tightestLimitName: String?,
    val anyLimitReached: Boolean,
)

/**
 * Pure Kotlin engine for daily app & group limits, overlapping limit enforcement,
 * 80% / 1-minute warning deduplication, budget-driven Daylight progress, and 7-day history.
 */
object LimitEvaluationEngine {

    const val ONE_MINUTE_MS: Long = 60_000L

    fun warningKey(dayKey: String, limitId: Long, kind: WarningKind): String =
        "$dayKey:$limitId:${kind.thresholdKey}"

    fun evaluateLimits(
        rules: List<LimitRule>,
        usageByPackageMs: Map<String, Long>,
        policy: ProtectedPackagePolicy,
    ): List<LimitProgress> {
        return rules.map { rule ->
            val eligiblePackages = rule.packageNames
                .asSequence()
                .filter { it.isNotBlank() && !policy.isProtected(it) }
                .distinct()
                .toList()

            val usedMs = eligiblePackages.sumOf { pkg ->
                (usageByPackageMs[pkg] ?: 0L).coerceAtLeast(0L)
            }
            val safeLimit = rule.dailyLimitMs.coerceAtLeast(0L)
            val remainingMs = (safeLimit - usedMs).coerceAtLeast(0L)
            val fraction = if (safeLimit > 0L) {
                (usedMs.toFloat() / safeLimit.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            val isReached = !rule.isPaused && safeLimit > 0L && eligiblePackages.isNotEmpty() && usedMs >= safeLimit

            LimitProgress(
                rule = rule.copy(packageNames = eligiblePackages.toSet()),
                usedMs = usedMs,
                remainingMs = remainingMs,
                fractionUsed = fraction,
                isReached = isReached,
            )
        }.sortedWith(
            compareBy<LimitProgress> { it.rule.isPaused }
                .thenByDescending { it.isReached }
                .thenByDescending { it.fractionUsed }
                .thenBy { it.rule.name.lowercase() },
        )
    }

    /**
     * Evaluates which active limit warnings should be sent now.
     * Each warning key ("dayKey:limitId:80" or "dayKey:limitId:1m") fires at most once per day.
     */
    fun evaluateWarnings(
        progressList: List<LimitProgress>,
        dayKey: String,
        alreadySentKeys: Set<String>,
    ): List<WarningTrigger> {
        val triggers = ArrayList<WarningTrigger>()
        for (progress in progressList) {
            val rule = progress.rule
            if (rule.isPaused || rule.dailyLimitMs <= 0L || rule.packageNames.isEmpty()) continue
            if (progress.isReached) continue

            val oneMinKey = warningKey(dayKey, rule.id, WarningKind.ONE_MINUTE_LEFT)
            val eightyKey = warningKey(dayKey, rule.id, WarningKind.EIGHTY_PERCENT)

            // Prefer the urgent 1-minute warning when a short limit overlaps 80% and <=1m.
            val qualifiesOneMin = rule.dailyLimitMs > ONE_MINUTE_MS &&
                progress.remainingMs in 1L..ONE_MINUTE_MS
            val qualifiesEighty = progress.usedMs * 5L >= rule.dailyLimitMs * 4L

            when {
                qualifiesOneMin -> {
                    if (oneMinKey !in alreadySentKeys) {
                        triggers.add(
                            WarningTrigger(
                                limitId = rule.id,
                                limitName = rule.name,
                                kind = WarningKind.ONE_MINUTE_LEFT,
                                remainingMs = progress.remainingMs,
                                dayKey = dayKey,
                            ),
                        )
                    }
                }

                qualifiesEighty -> {
                    if (eightyKey !in alreadySentKeys) {
                        triggers.add(
                            WarningTrigger(
                                limitId = rule.id,
                                limitName = rule.name,
                                kind = WarningKind.EIGHTY_PERCENT,
                                remainingMs = progress.remainingMs,
                                dayKey = dayKey,
                            ),
                        )
                    }
                }
            }
        }
        return triggers
    }

    /**
     * Computes overall Daylight budget summary across all active (non-paused) limits.
     * Returns hasActiveLimits = false when no limits are active so Home falls back to day elapsed.
     */
    fun summarizeBudget(progressList: List<LimitProgress>): BudgetSummary {
        val active = progressList.filter { !it.rule.isPaused && it.rule.dailyLimitMs > 0L && it.rule.packageNames.isNotEmpty() }
        if (active.isEmpty()) {
            return BudgetSummary(
                hasActiveLimits = false,
                budgetProgress = null,
                remainingMs = null,
                tightestLimitName = null,
                anyLimitReached = false,
            )
        }
        val tightest = active.minBy { it.remainingMs }
        val maxFraction = active.maxOf { it.fractionUsed }.coerceIn(0f, 1f)
        return BudgetSummary(
            hasActiveLimits = true,
            budgetProgress = maxFraction,
            remainingMs = tightest.remainingMs,
            tightestLimitName = tightest.rule.name,
            anyLimitReached = active.any { it.isReached },
        )
    }

    fun buildSevenDayHistory(
        totalsByDayKey: Map<String, Long>,
        todayEpochMs: Long,
        zoneId: ZoneId,
    ): List<DailyBarPoint> {
        val today = DayWindowCalculator.localDate(todayEpochMs, zoneId)
        return (6 downTo 0).map { daysAgo ->
            val date: LocalDate = today.minusDays(daysAgo.toLong())
            val key = date.toString()
            val weekday = date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault())
            val month = date.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())
            DailyBarPoint(
                dayKey = key,
                weekdayLetter = weekday,
                shortDateLabel = "$month ${date.dayOfMonth}",
                totalUsageMs = (totalsByDayKey[key] ?: 0L).coerceAtLeast(0L),
                isToday = daysAgo == 0,
            )
        }
    }
}
