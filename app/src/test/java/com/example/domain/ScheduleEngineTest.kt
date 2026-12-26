package com.example.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class ScheduleEngineTest {

    private val policy = ProtectedPackagePolicy(
        selfPackageName = "com.aistudio.focuslock.qxvrmk",
        launcherPackages = setOf("com.android.launcher3"),
        dialerPackages = setOf("com.google.android.dialer"),
        smsPackages = setOf("com.google.android.apps.messaging"),
        settingsPackages = setOf("com.android.settings"),
        emergencyPackages = setOf("com.android.emergency"),
    )

    private val utc = ZoneId.of("UTC")

    private fun epochAt(date: LocalDate, hour: Int, minute: Int, zone: ZoneId = utc): Long =
        date.atTime(LocalTime.of(hour, minute)).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun sameDaySchedule_activeOnlyInsideWindowAndSelectedDay() {
        // 2026-12-21 is a Monday
        val monday = LocalDate.of(2026, 12, 21)
        val sunday = LocalDate.of(2026, 12, 20)
        val study = ScheduleRule(
            id = 1L,
            name = "Study",
            kind = ScheduleKind.STUDY,
            daysOfWeekMask = ScheduleEngine.WEEKDAYS_MASK,
            startMinutesOfDay = 9 * 60,
            endMinutesOfDay = 12 * 60,
            isPaused = false,
            packageNames = setOf("com.example.social"),
        )

        val insideMonday = ScheduleEngine.evaluateActiveSchedules(
            rules = listOf(study),
            nowEpochMs = epochAt(monday, 10, 30),
            zoneId = utc,
            policy = policy,
        )
        assertEquals(1, insideMonday.size)
        assertEquals(90 * 60_000L, insideMonday.first().millisUntilEnd)

        val beforeMonday = ScheduleEngine.evaluateActiveSchedules(
            rules = listOf(study),
            nowEpochMs = epochAt(monday, 8, 59),
            zoneId = utc,
            policy = policy,
        )
        assertTrue(beforeMonday.isEmpty())

        val atEndMonday = ScheduleEngine.evaluateActiveSchedules(
            rules = listOf(study),
            nowEpochMs = epochAt(monday, 12, 0),
            zoneId = utc,
            policy = policy,
        )
        assertTrue(atEndMonday.isEmpty())

        val sundayInsideHours = ScheduleEngine.evaluateActiveSchedules(
            rules = listOf(study),
            nowEpochMs = epochAt(sunday, 10, 30),
            zoneId = utc,
            policy = policy,
        )
        assertTrue(sundayInsideHours.isEmpty())
    }

    @Test
    fun overnightSchedule_crossesMidnightUsingYesterdayDayBit() {
        // Schedule only on Friday night -> Saturday 07:00 AM
        val friday = LocalDate.of(2026, 12, 25)
        val saturday = LocalDate.of(2026, 12, 26)
        val sunday = LocalDate.of(2026, 12, 27)
        val fridayMask = ScheduleEngine.dayBit(DayOfWeek.FRIDAY)

        val sleep = ScheduleRule(
            id = 2L,
            name = "Sleep",
            kind = ScheduleKind.SLEEP,
            daysOfWeekMask = fridayMask,
            startMinutesOfDay = 22 * 60 + 30,
            endMinutesOfDay = 7 * 60,
            isPaused = false,
            packageNames = setOf("com.example.video"),
        )

        // Friday 23:00 -> active, 8 hours remaining until Saturday 07:00
        val friNight = ScheduleEngine.evaluateActiveSchedules(
            rules = listOf(sleep),
            nowEpochMs = epochAt(friday, 23, 0),
            zoneId = utc,
            policy = policy,
        )
        assertEquals(1, friNight.size)
        assertEquals(8 * 60 * 60_000L, friNight.first().millisUntilEnd)

        // Saturday 02:30 -> carried over from Friday, 4.5 hours remaining
        val satEarly = ScheduleEngine.evaluateActiveSchedules(
            rules = listOf(sleep),
            nowEpochMs = epochAt(saturday, 2, 30),
            zoneId = utc,
            policy = policy,
        )
        assertEquals(1, satEarly.size)
        assertEquals((4 * 60 + 30) * 60_000L, satEarly.first().millisUntilEnd)

        // Saturday 07:00 -> ended
        val satEnd = ScheduleEngine.evaluateActiveSchedules(
            rules = listOf(sleep),
            nowEpochMs = epochAt(saturday, 7, 0),
            zoneId = utc,
            policy = policy,
        )
        assertTrue(satEnd.isEmpty())

        // Sunday 02:30 -> yesterday (Saturday) was NOT selected, must NOT be active
        val sunEarly = ScheduleEngine.evaluateActiveSchedules(
            rules = listOf(sleep),
            nowEpochMs = epochAt(sunday, 2, 30),
            zoneId = utc,
            policy = policy,
        )
        assertTrue(sunEarly.isEmpty())
    }

    @Test
    fun zeroLengthAndPausedSchedules_areNeverActive() {
        val monday = LocalDate.of(2026, 12, 21)
        val sameStartEnd = ScheduleRule(
            id = 3L,
            name = "Invalid",
            kind = ScheduleKind.CUSTOM,
            daysOfWeekMask = ScheduleEngine.ALL_DAYS_MASK,
            startMinutesOfDay = 600,
            endMinutesOfDay = 600,
            isPaused = false,
            packageNames = setOf("com.example.social"),
        )
        val paused = sameStartEnd.copy(id = 4L, endMinutesOfDay = 720, isPaused = true)

        assertFalse(ScheduleEngine.isValidWindow(600, 600))
        assertTrue(
            ScheduleEngine.evaluateActiveSchedules(
                rules = listOf(sameStartEnd, paused),
                nowEpochMs = epochAt(monday, 10, 30),
                zoneId = utc,
                policy = policy,
            ).isEmpty(),
        )
    }

    @Test
    fun timeZoneChange_reEvaluatesSameUtcInstantInLocalZone() {
        val ny = ZoneId.of("America/New_York") // UTC-5 in December
        val tokyo = ZoneId.of("Asia/Tokyo") // UTC+9
        val date = LocalDate.of(2026, 12, 21)
        // 15:00 UTC = 10:00 AM New York = 00:00 midnight Tokyo
        val instantMs = epochAt(date, 15, 0, utc)

        val study = ScheduleRule(
            id = 5L,
            name = "Study",
            kind = ScheduleKind.STUDY,
            daysOfWeekMask = ScheduleEngine.ALL_DAYS_MASK,
            startMinutesOfDay = 9 * 60,
            endMinutesOfDay = 12 * 60,
            isPaused = false,
            packageNames = setOf("com.example.social"),
        )

        val inNewYork = ScheduleEngine.evaluateActiveSchedules(listOf(study), instantMs, ny, policy)
        val inTokyo = ScheduleEngine.evaluateActiveSchedules(listOf(study), instantMs, tokyo, policy)

        assertEquals(1, inNewYork.size)
        assertTrue(inTokyo.isEmpty())
    }

    @Test
    fun dstSpringForward_calculatesActualElapsedMillisUntilEnd() {
        // US DST spring forward: 2026-03-08 clocks jump 02:00 -> 03:00 in America/New_York
        val ny = ZoneId.of("America/New_York")
        val sat = LocalDate.of(2026, 3, 7)
        val sleep = ScheduleRule(
            id = 6L,
            name = "Sleep",
            kind = ScheduleKind.SLEEP,
            daysOfWeekMask = ScheduleEngine.ALL_DAYS_MASK,
            startMinutesOfDay = 23 * 60,
            endMinutesOfDay = 7 * 60,
            isPaused = false,
            packageNames = setOf("com.example.social"),
        )
        // 23:00 EST to 07:00 EDT is 7 real hours, NOT 8
        val active = ScheduleEngine.evaluateActiveSchedules(
            rules = listOf(sleep),
            nowEpochMs = epochAt(sat, 23, 0, ny),
            zoneId = ny,
            policy = policy,
        )
        assertEquals(1, active.size)
        assertEquals(7 * 60 * 60_000L, active.first().millisUntilEnd)
    }

    @Test
    fun protectedApps_areExcludedFromSchedulesAndNeverBlocked() {
        val monday = LocalDate.of(2026, 12, 21)
        val ruleWithProtected = ScheduleRule(
            id = 7L,
            name = "Sleep",
            kind = ScheduleKind.SLEEP,
            daysOfWeekMask = ScheduleEngine.ALL_DAYS_MASK,
            startMinutesOfDay = 9 * 60,
            endMinutesOfDay = 12 * 60,
            isPaused = false,
            packageNames = setOf("com.google.android.dialer", "com.android.settings"),
        )

        val active = ScheduleEngine.evaluateActiveSchedules(
            rules = listOf(ruleWithProtected),
            nowEpochMs = epochAt(monday, 10, 0),
            zoneId = utc,
            policy = policy,
        )
        assertTrue(active.isEmpty())
    }

    @Test
    fun overlappingSchedulesAndLimits_reportsWhicheverBlocksLonger() {
        val monday = LocalDate.of(2026, 12, 21)
        val pkg = "com.example.video"
        val snapshot = UsageSnapshot(
            windowStartMs = 0L,
            windowEndMs = 60 * 60_000L,
            primaryForegroundPackage = pkg,
            activeForegroundPackages = setOf(pkg),
            usageByPackageMs = mapOf(pkg to 60 * 60_000L),
            eventCount = 10,
        )
        val reachedLimit = LimitProgress(
            rule = LimitRule(10L, "Video", true, 30 * 60_000L, false, setOf(pkg)),
            usedMs = 60 * 60_000L,
            remainingMs = 0L,
            fractionUsed = 1f,
            isReached = true,
        )

        val shortSchedule = ScheduleRule(
            id = 11L,
            name = "Study",
            kind = ScheduleKind.STUDY,
            daysOfWeekMask = ScheduleEngine.ALL_DAYS_MASK,
            startMinutesOfDay = 9 * 60,
            endMinutesOfDay = 11 * 60,
            isPaused = false,
            packageNames = setOf(pkg),
        )
        val longOvernightSchedule = ScheduleRule(
            id = 12L,
            name = "Sleep",
            kind = ScheduleKind.SLEEP,
            daysOfWeekMask = ScheduleEngine.ALL_DAYS_MASK,
            startMinutesOfDay = 22 * 60,
            endMinutesOfDay = 7 * 60,
            isPaused = false,
            packageNames = setOf(pkg),
        )

        // Case 1: Schedule ends in 1 hour, midnight reset in 14 hours -> report LIMIT
        val activeShort = ScheduleEngine.evaluateActiveSchedules(
            listOf(shortSchedule),
            epochAt(monday, 10, 0),
            utc,
            policy,
        )
        val decision1 = BlockDecisionEngine.evaluateAll(
            snapshot = snapshot,
            limitProgresses = listOf(reachedLimit),
            activeSchedules = activeShort,
            policy = policy,
            isScreenInteractive = true,
            hasUsageAccess = true,
            hasOverlayPermission = true,
            millisUntilMidnightReset = 14 * 60 * 60_000L,
        )
        assertTrue(decision1 is BlockDecision.Block)
        assertEquals(BlockSourceKind.LIMIT, (decision1 as BlockDecision.Block).sourceKind)
        assertEquals("Until midnight reset", decision1.endsLabel)

        // Case 2: Overnight schedule ends at 07:00 (8 hours), midnight in 1 hour -> report SCHEDULE
        val activeOvernight = ScheduleEngine.evaluateActiveSchedules(
            listOf(longOvernightSchedule),
            epochAt(monday, 23, 0),
            utc,
            policy,
        )
        val decision2 = BlockDecisionEngine.evaluateAll(
            snapshot = snapshot,
            limitProgresses = listOf(reachedLimit),
            activeSchedules = activeOvernight,
            policy = policy,
            isScreenInteractive = true,
            hasUsageAccess = true,
            hasOverlayPermission = true,
            millisUntilMidnightReset = 1 * 60 * 60_000L,
        )
        assertTrue(decision2 is BlockDecision.Block)
        assertEquals(BlockSourceKind.SCHEDULE, (decision2 as BlockDecision.Block).sourceKind)
        assertEquals("Sleep", decision2.triggeredRuleName)
        assertTrue(decision2.endsLabel.startsWith("Until "))
    }

    @Test
    fun overlappingSchedules_picksLongestEndTime() {
        val monday = LocalDate.of(2026, 12, 21)
        val shorter = ScheduleRule(
            id = 20L,
            name = "Morning Focus",
            kind = ScheduleKind.STUDY,
            daysOfWeekMask = ScheduleEngine.ALL_DAYS_MASK,
            startMinutesOfDay = 9 * 60,
            endMinutesOfDay = 11 * 60,
            isPaused = false,
            packageNames = setOf("com.example.social"),
        )
        val longer = ScheduleRule(
            id = 21L,
            name = "Deep Work",
            kind = ScheduleKind.CUSTOM,
            daysOfWeekMask = ScheduleEngine.ALL_DAYS_MASK,
            startMinutesOfDay = 9 * 60,
            endMinutesOfDay = 13 * 60,
            isPaused = false,
            packageNames = setOf("com.example.social"),
        )

        val active = ScheduleEngine.evaluateActiveSchedules(
            rules = listOf(shorter, longer),
            nowEpochMs = epochAt(monday, 10, 0),
            zoneId = utc,
            policy = policy,
        )
        assertEquals(2, active.size)
        assertEquals("Deep Work", active.first().rule.name)
    }

    @Test
    fun scheduleBlocking_failsSafelyWhenPermissionRevoked() {
        val monday = LocalDate.of(2026, 12, 21)
        val rule = ScheduleRule(
            id = 30L,
            name = "Sleep",
            kind = ScheduleKind.SLEEP,
            daysOfWeekMask = ScheduleEngine.ALL_DAYS_MASK,
            startMinutesOfDay = 9 * 60,
            endMinutesOfDay = 12 * 60,
            isPaused = false,
            packageNames = setOf("com.example.social"),
        )
        val active = ScheduleEngine.evaluateActiveSchedules(
            listOf(rule),
            epochAt(monday, 10, 0),
            utc,
            policy,
        )
        val decision = BlockDecisionEngine.evaluateAll(
            snapshot = UsageSnapshot(
                windowStartMs = 0L,
                windowEndMs = 60_000L,
                primaryForegroundPackage = "com.example.social",
                activeForegroundPackages = setOf("com.example.social"),
                usageByPackageMs = emptyMap(),
                eventCount = 1,
            ),
            limitProgresses = emptyList(),
            activeSchedules = active,
            policy = policy,
            isScreenInteractive = true,
            hasUsageAccess = true,
            hasOverlayPermission = false,
            millisUntilMidnightReset = 14 * 60 * 60_000L,
        )
        assertTrue(decision is BlockDecision.Allow)
        assertTrue((decision as BlockDecision.Allow).revokedPermissionMessage != null)
    }
}
