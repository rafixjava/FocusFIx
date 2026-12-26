package com.example.domain

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class ScheduleKind(val storageValue: String, val displayLabel: String) {
    SLEEP("sleep", "Sleep"),
    STUDY("study", "Study"),
    CUSTOM("custom", "Custom");

    companion object {
        fun fromStorage(raw: String?): ScheduleKind =
            entries.firstOrNull { it.storageValue == raw } ?: CUSTOM
    }
}

data class ScheduleRule(
    val id: Long,
    val name: String,
    val kind: ScheduleKind,
    /** 7-bit mask: bit 0 = Monday ... bit 6 = Sunday. */
    val daysOfWeekMask: Int,
    /** Minutes since local midnight (0..1439). */
    val startMinutesOfDay: Int,
    /** Minutes since local midnight (0..1439). When start > end, the window crosses midnight. */
    val endMinutesOfDay: Int,
    val isPaused: Boolean,
    val packageNames: Set<String>,
    val createdAtEpochMs: Long = 0L,
) {
    val isOvernight: Boolean
        get() = startMinutesOfDay > endMinutesOfDay
}

data class ActiveScheduleStatus(
    val rule: ScheduleRule,
    val endsAtEpochMs: Long,
    val millisUntilEnd: Long,
    val endTimeLabel: String,
)

/**
 * Pure Kotlin schedule evaluation engine supporting same-day, overnight (crossing midnight),
 * overlapping schedules, DST transitions, and time-zone changes.
 */
object ScheduleEngine {

    const val ALL_DAYS_MASK: Int = 0b1111111
    const val WEEKDAYS_MASK: Int = 0b0011111 // Mon..Fri
    const val WEEKENDS_MASK: Int = 0b1100000 // Sat..Sun

    private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())

    fun dayBit(dayOfWeek: DayOfWeek): Int = 1 shl (dayOfWeek.value - 1)

    fun isDaySelected(mask: Int, dayOfWeek: DayOfWeek): Boolean =
        (mask and dayBit(dayOfWeek)) != 0

    fun toggleDay(mask: Int, dayOfWeek: DayOfWeek): Int = mask xor dayBit(dayOfWeek)

    fun countSelectedDays(mask: Int): Int = Integer.bitCount(mask and ALL_DAYS_MASK)

    fun isValidWindow(startMinutes: Int, endMinutes: Int): Boolean =
        startMinutes in 0..1439 && endMinutes in 0..1439 && startMinutes != endMinutes

    /**
     * Evaluates which schedules are active right now in [zoneId].
     * Protected apps are always excluded from every schedule's package set.
     */
    fun evaluateActiveSchedules(
        rules: List<ScheduleRule>,
        nowEpochMs: Long,
        zoneId: ZoneId,
        policy: ProtectedPackagePolicy,
    ): List<ActiveScheduleStatus> {
        val zonedNow = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId)
        val today = zonedNow.toLocalDate()
        val yesterday = today.minusDays(1)
        val currentMinutes = zonedNow.hour * 60 + zonedNow.minute

        val active = ArrayList<ActiveScheduleStatus>()

        for (rule in rules) {
            if (rule.isPaused) continue
            if (!isValidWindow(rule.startMinutesOfDay, rule.endMinutesOfDay)) continue

            val eligiblePackages = rule.packageNames
                .filter { it.isNotBlank() && !policy.isProtected(it) }
                .toSet()
            if (eligiblePackages.isEmpty()) continue

            val endDate: LocalDate? = if (rule.startMinutesOfDay < rule.endMinutesOfDay) {
                // Same-day schedule (e.g., 09:00..17:00)
                if (isDaySelected(rule.daysOfWeekMask, today.dayOfWeek) &&
                    currentMinutes in rule.startMinutesOfDay until rule.endMinutesOfDay
                ) {
                    today
                } else {
                    null
                }
            } else {
                // Overnight schedule crossing midnight (e.g., 22:30..07:00)
                when {
                    // Evening leg on a scheduled day -> ends tomorrow morning
                    isDaySelected(rule.daysOfWeekMask, today.dayOfWeek) &&
                        currentMinutes >= rule.startMinutesOfDay -> today.plusDays(1)
                    // Early-morning leg carried over from yesterday -> ends this morning
                    isDaySelected(rule.daysOfWeekMask, yesterday.dayOfWeek) &&
                        currentMinutes < rule.endMinutesOfDay -> today
                    else -> null
                }
            }

            if (endDate != null) {
                val endLocalTime = LocalTime.of(
                    rule.endMinutesOfDay / 60,
                    rule.endMinutesOfDay % 60,
                )
                val endInstantMs = endDate.atTime(endLocalTime).atZone(zoneId).toInstant().toEpochMilli()
                val millisLeft = (endInstantMs - nowEpochMs).coerceAtLeast(0L)
                if (millisLeft > 0L) {
                    active.add(
                        ActiveScheduleStatus(
                            rule = rule.copy(packageNames = eligiblePackages),
                            endsAtEpochMs = endInstantMs,
                            millisUntilEnd = millisLeft,
                            endTimeLabel = endLocalTime.format(timeFormatter),
                        ),
                    )
                }
            }
        }

        // Order longest-remaining first so overlapping schedules display the true unlock time.
        return active.sortedByDescending { it.endsAtEpochMs }
    }

    /**
     * Checks whether editing a schedule weakens enforcement (triggering strict mode).
     * Tightening (adding days, adding apps, or lengthening duration) is always allowed instantly.
     */
    fun doesEditWeakenSchedule(existing: ScheduleRule, updated: ScheduleRule): Boolean {
        if (!existing.isPaused && updated.isPaused) return true
        // Removing any previously selected day weakens it.
        if ((existing.daysOfWeekMask and updated.daysOfWeekMask.inv()) != 0) return true
        // Removing any previously covered app weakens it.
        if (existing.packageNames.any { it !in updated.packageNames }) return true
        // Shortening daily active minutes weakens it.
        if (durationMinutes(updated.startMinutesOfDay, updated.endMinutesOfDay) <
            durationMinutes(existing.startMinutesOfDay, existing.endMinutesOfDay)
        ) {
            return true
        }
        // Shifting the window also counts as weakening so users can't move Sleep away from "now".
        if (existing.startMinutesOfDay != updated.startMinutesOfDay ||
            existing.endMinutesOfDay != updated.endMinutesOfDay
        ) {
            return true
        }
        return false
    }

    fun durationMinutes(startMinutes: Int, endMinutes: Int): Int {
        if (!isValidWindow(startMinutes, endMinutes)) return 0
        return if (startMinutes < endMinutes) {
            endMinutes - startMinutes
        } else {
            (1440 - startMinutes) + endMinutes
        }
    }

    fun formatMinutesOfDay(minutes: Int): String {
        val safe = minutes.coerceIn(0, 1439)
        return LocalTime.of(safe / 60, safe % 60).format(timeFormatter)
    }

    fun formatWindow(startMinutes: Int, endMinutes: Int): String =
        "${formatMinutesOfDay(startMinutes)} – ${formatMinutesOfDay(endMinutes)}"

    fun formatDaysSummary(mask: Int): String {
        val clean = mask and ALL_DAYS_MASK
        return when (clean) {
            0 -> "No days"
            ALL_DAYS_MASK -> "Every day"
            WEEKDAYS_MASK -> "Weekdays"
            WEEKENDS_MASK -> "Weekends"
            else -> {
                val names = listOf(
                    DayOfWeek.MONDAY to "Mon",
                    DayOfWeek.TUESDAY to "Tue",
                    DayOfWeek.WEDNESDAY to "Wed",
                    DayOfWeek.THURSDAY to "Thu",
                    DayOfWeek.FRIDAY to "Fri",
                    DayOfWeek.SATURDAY to "Sat",
                    DayOfWeek.SUNDAY to "Sun",
                )
                names.filter { isDaySelected(clean, it.first) }.joinToString(", ") { it.second }
            }
        }
    }
}
