package com.example.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class LimitEvaluationEngineTest {

    private val policy = ProtectedPackagePolicy(
        selfPackageName = "com.aistudio.focuslock.qxvrmk",
        launcherPackages = setOf("com.launcher.home"),
        dialerPackages = setOf("com.phone.dialer"),
        smsPackages = setOf("com.sms.app"),
        emergencyPackages = setOf("com.sos.app"),
        settingsPackages = setOf("com.android.settings"),
    )

    private val min = 60_000L
    private val ig = "com.instagram.android"
    private val tt = "com.zhiliaoapp.musically"
    private val yt = "com.google.android.youtube"

    @Test
    fun `group limit sums non-protected member usage and ignores protected apps`() {
        val group = LimitRule(
            id = 1L,
            name = "Social",
            isGroup = true,
            dailyLimitMs = 30 * min,
            isPaused = false,
            packageNames = setOf(ig, tt, "com.android.settings"),
        )
        val progresses = LimitEvaluationEngine.evaluateLimits(
            rules = listOf(group),
            usageByPackageMs = mapOf(ig to 12 * min, tt to 10 * min, "com.android.settings" to 45 * min),
            policy = policy,
        )
        val p = progresses.single()
        assertEquals(22 * min, p.usedMs)
        assertEquals(8 * min, p.remainingMs)
        assertFalse(p.isReached)
        assertFalse("com.android.settings" in p.rule.packageNames)
    }

    @Test
    fun `overlapping limits block app when any single active limit runs out`() {
        val singleIg = LimitRule(
            id = 1L,
            name = "Instagram",
            isGroup = false,
            dailyLimitMs = 40 * min,
            isPaused = false,
            packageNames = setOf(ig),
        )
        val socialGroup = LimitRule(
            id = 2L,
            name = "Social",
            isGroup = true,
            dailyLimitMs = 30 * min,
            isPaused = false,
            packageNames = setOf(ig, tt),
        )
        val usage = mapOf(ig to 18 * min, tt to 15 * min)
        val progresses = LimitEvaluationEngine.evaluateLimits(
            rules = listOf(singleIg, socialGroup),
            usageByPackageMs = usage,
            policy = policy,
        )
        val snap = UsageSnapshot(0L, 100 * min, ig, setOf(ig), usage, 4)

        val decision = BlockDecisionEngine.evaluateLimits(
            snapshot = snap,
            limitProgresses = progresses,
            policy = policy,
            isScreenInteractive = true,
            hasUsageAccess = true,
            hasOverlayPermission = true,
            millisUntilReset = 3_600_000L,
        )
        assertTrue(decision is BlockDecision.Block)
        val block = decision as BlockDecision.Block
        assertEquals(ig, block.packageName)
        assertEquals("Social", block.triggeredRuleName)
    }

    @Test
    fun `paused limits do not block warn or affect budget summary`() {
        val paused = LimitRule(
            id = 1L,
            name = "Video",
            isGroup = false,
            dailyLimitMs = 10 * min,
            isPaused = true,
            packageNames = setOf(yt),
        )
        val progresses = LimitEvaluationEngine.evaluateLimits(
            rules = listOf(paused),
            usageByPackageMs = mapOf(yt to 25 * min),
            policy = policy,
        )
        assertFalse(progresses.single().isReached)

        val warnings = LimitEvaluationEngine.evaluateWarnings(progresses, "2026-12-26", emptySet())
        assertTrue(warnings.isEmpty())

        val summary = LimitEvaluationEngine.summarizeBudget(progresses)
        assertFalse(summary.hasActiveLimits)
        assertNull(summary.budgetProgress)
    }

    @Test
    fun `warnings fire once per day at 80 percent and 1 minute left and reset at midnight`() {
        val rule = LimitRule(
            id = 10L,
            name = "Social",
            isGroup = true,
            dailyLimitMs = 10 * min,
            isPaused = false,
            packageNames = setOf(ig, tt),
        )

        // At 7m59s (below 80%): no warning
        val p79 = LimitEvaluationEngine.evaluateLimits(listOf(rule), mapOf(ig to 7 * min + 59_000L), policy)
        assertTrue(LimitEvaluationEngine.evaluateWarnings(p79, "2026-12-26", emptySet()).isEmpty())

        // At 8m (exact 80%, 2m left): fires EIGHTY_PERCENT once
        val p80 = LimitEvaluationEngine.evaluateLimits(listOf(rule), mapOf(ig to 8 * min), policy)
        val first80 = LimitEvaluationEngine.evaluateWarnings(p80, "2026-12-26", emptySet())
        assertEquals(1, first80.size)
        assertEquals(WarningKind.EIGHTY_PERCENT, first80[0].kind)

        val sentAfter80 = setOf(first80[0].dedupeKey)
        assertTrue(LimitEvaluationEngine.evaluateWarnings(p80, "2026-12-26", sentAfter80).isEmpty())

        // At 9m10s (50s left): fires ONE_MINUTE_LEFT once
        val p1m = LimitEvaluationEngine.evaluateLimits(listOf(rule), mapOf(ig to 9 * min + 10_000L), policy)
        val first1m = LimitEvaluationEngine.evaluateWarnings(p1m, "2026-12-26", sentAfter80)
        assertEquals(1, first1m.size)
        assertEquals(WarningKind.ONE_MINUTE_LEFT, first1m[0].kind)

        val sentAllToday = sentAfter80 + first1m[0].dedupeKey
        assertTrue(LimitEvaluationEngine.evaluateWarnings(p1m, "2026-12-26", sentAllToday).isEmpty())

        // After midnight rollover ("2026-12-27"), warnings reset cleanly
        val nextDay80 = LimitEvaluationEngine.evaluateWarnings(p80, "2026-12-27", sentAllToday)
        assertEquals(1, nextDay80.size)
        assertEquals("2026-12-27", nextDay80[0].dayKey)
    }

    @Test
    fun `short limit prefers 1 minute warning over 80 percent when both overlap`() {
        val rule = LimitRule(
            id = 5L,
            name = "Short",
            isGroup = false,
            dailyLimitMs = 2 * min,
            isPaused = false,
            packageNames = setOf(ig),
        )
        val p = LimitEvaluationEngine.evaluateLimits(listOf(rule), mapOf(ig to 100_000L), policy)
        val triggers = LimitEvaluationEngine.evaluateWarnings(p, "2026-12-26", emptySet())
        assertEquals(1, triggers.size)
        assertEquals(WarningKind.ONE_MINUTE_LEFT, triggers[0].kind)
    }

    @Test
    fun `budget summary tracks tightest remaining and hits 100 percent when any limit reached`() {
        val r1 = LimitRule(1L, "YouTube", false, 60 * min, false, setOf(yt))
        val r2 = LimitRule(2L, "Social", true, 30 * min, false, setOf(ig, tt))
        val progresses = LimitEvaluationEngine.evaluateLimits(
            rules = listOf(r1, r2),
            usageByPackageMs = mapOf(yt to 20 * min, ig to 30 * min),
            policy = policy,
        )
        val summary = LimitEvaluationEngine.summarizeBudget(progresses)
        assertTrue(summary.hasActiveLimits)
        assertTrue(summary.anyLimitReached)
        assertEquals(1f, summary.budgetProgress)
        assertEquals(0L, summary.remainingMs)
        assertEquals("Social", summary.tightestLimitName)
    }

    @Test
    fun `buildSevenDayHistory returns 7 ordered days ending today with zero fill`() {
        val zone = ZoneId.of("UTC")
        val todayMs = LocalDateTime.of(2026, 12, 26, 14, 0).atZone(zone).toInstant().toEpochMilli()
        val points = LimitEvaluationEngine.buildSevenDayHistory(
            totalsByDayKey = mapOf(
                "2026-12-24" to 45 * min,
                "2026-12-26" to 90 * min,
            ),
            todayEpochMs = todayMs,
            zoneId = zone,
        )
        assertEquals(7, points.size)
        assertEquals("2026-12-20", points.first().dayKey)
        assertEquals("2026-12-26", points.last().dayKey)
        assertTrue(points.last().isToday)
        assertEquals(0L, points[0].totalUsageMs)
        assertEquals(45 * min, points[4].totalUsageMs)
        assertEquals(90 * min, points[6].totalUsageMs)
    }
}
