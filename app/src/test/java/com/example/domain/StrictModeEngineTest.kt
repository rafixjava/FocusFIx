package com.example.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StrictModeEngineTest {

    @Test
    fun monotonicWait_countsDownAndIgnoresUnstartedOrNegativeJump() {
        val start = 500_000L
        assertEquals(60_000L, StrictModeEngine.remainingWaitMs(start, start))
        assertEquals(30_000L, StrictModeEngine.remainingWaitMs(start, start + 30_000L))
        assertEquals(0L, StrictModeEngine.remainingWaitMs(start, start + 60_000L))
        assertEquals(0L, StrictModeEngine.remainingWaitMs(start, start + 90_000L))

        // Leaving/resetting (started == 0) or clock jumping backwards must NEVER skip wait.
        assertEquals(60_000L, StrictModeEngine.remainingWaitMs(0L, start + 120_000L))
        assertEquals(60_000L, StrictModeEngine.remainingWaitMs(start, start - 5_000L))
    }

    @Test
    fun reasonAndConfirmValidation_requiresWaitAndMinimumTrimmedReason() {
        val start = 10_000L
        assertFalse(StrictModeEngine.isReasonValid("       "))
        assertFalse(StrictModeEngine.isReasonValid("short"))
        assertTrue(StrictModeEngine.isReasonValid("Need to call mom"))

        // Reason valid, wait NOT finished -> blocked
        assertFalse(StrictModeEngine.canConfirm(start, start + 59_999L, "Need to call mom"))
        // Wait finished, reason too short -> blocked
        assertFalse(StrictModeEngine.canConfirm(start, start + 60_000L, "ok"))
        // Both satisfied -> allowed
        assertTrue(StrictModeEngine.canConfirm(start, start + 60_000L, "Need to call mom"))
    }

    @Test
    fun limitEditChallenge_triggersOnlyWhenWeakeningAndStrictModeOn() {
        val rule = LimitRule(
            id = 1L,
            name = "Social",
            isGroup = true,
            dailyLimitMs = 30 * 60_000L,
            isPaused = false,
            packageNames = setOf("com.a", "com.b"),
        )

        // Strict mode OFF -> never challenges
        assertNull(
            StrictModeEngine.requiresStrictChallengeForLimitEdit(
                strictModeEnabled = false,
                existing = rule,
                newDailyLimitMs = 120 * 60_000L,
                newIsPaused = true,
                newPackageNames = setOf("com.a"),
            ),
        )

        // Tightening (lower limit, add app) -> instant
        assertNull(
            StrictModeEngine.requiresStrictChallengeForLimitEdit(
                strictModeEnabled = true,
                existing = rule,
                newDailyLimitMs = 20 * 60_000L,
                newIsPaused = false,
                newPackageNames = setOf("com.a", "com.b", "com.c"),
            ),
        )

        // Raising duration -> RAISE_LIMIT
        assertEquals(
            StrictActionKind.RAISE_LIMIT,
            StrictModeEngine.requiresStrictChallengeForLimitEdit(
                strictModeEnabled = true,
                existing = rule,
                newDailyLimitMs = 45 * 60_000L,
                newIsPaused = false,
                newPackageNames = setOf("com.a", "com.b"),
            ),
        )

        // Removing app from group -> RAISE_LIMIT
        assertEquals(
            StrictActionKind.RAISE_LIMIT,
            StrictModeEngine.requiresStrictChallengeForLimitEdit(
                strictModeEnabled = true,
                existing = rule,
                newDailyLimitMs = 30 * 60_000L,
                newIsPaused = false,
                newPackageNames = setOf("com.a"),
            ),
        )

        // Pausing -> PAUSE_LIMIT
        assertEquals(
            StrictActionKind.PAUSE_LIMIT,
            StrictModeEngine.requiresStrictChallengeForLimitEdit(
                strictModeEnabled = true,
                existing = rule,
                newDailyLimitMs = 30 * 60_000L,
                newIsPaused = true,
                newPackageNames = setOf("com.a", "com.b"),
            ),
        )

        // Resuming a paused limit -> instant
        val pausedRule = rule.copy(isPaused = true)
        assertNull(
            StrictModeEngine.requiresStrictChallengeForLimitEdit(
                strictModeEnabled = true,
                existing = pausedRule,
                newDailyLimitMs = 30 * 60_000L,
                newIsPaused = false,
                newPackageNames = setOf("com.a", "com.b"),
            ),
        )
    }

    @Test
    fun scheduleEditChallenge_triggersWhenPausingRemovingOrShifting() {
        val schedule = ScheduleRule(
            id = 2L,
            name = "Sleep",
            kind = ScheduleKind.SLEEP,
            daysOfWeekMask = ScheduleEngine.WEEKDAYS_MASK,
            startMinutesOfDay = 22 * 60 + 30,
            endMinutesOfDay = 7 * 60,
            isPaused = false,
            packageNames = setOf("com.a", "com.b"),
        )

        // Tightening (adding weekend days + adding app) -> instant
        assertNull(
            StrictModeEngine.requiresStrictChallengeForScheduleEdit(
                strictModeEnabled = true,
                existing = schedule,
                updated = schedule.copy(
                    daysOfWeekMask = ScheduleEngine.ALL_DAYS_MASK,
                    packageNames = setOf("com.a", "com.b", "com.c"),
                ),
            ),
        )

        // Pausing -> PAUSE_SCHEDULE
        assertEquals(
            StrictActionKind.PAUSE_SCHEDULE,
            StrictModeEngine.requiresStrictChallengeForScheduleEdit(
                strictModeEnabled = true,
                existing = schedule,
                updated = schedule.copy(isPaused = true),
            ),
        )

        // Removing a day -> WEAKEN_SCHEDULE
        assertEquals(
            StrictActionKind.WEAKEN_SCHEDULE,
            StrictModeEngine.requiresStrictChallengeForScheduleEdit(
                strictModeEnabled = true,
                existing = schedule,
                updated = schedule.copy(daysOfWeekMask = 0b0001111),
            ),
        )

        // Removing an app -> WEAKEN_SCHEDULE
        assertEquals(
            StrictActionKind.WEAKEN_SCHEDULE,
            StrictModeEngine.requiresStrictChallengeForScheduleEdit(
                strictModeEnabled = true,
                existing = schedule,
                updated = schedule.copy(packageNames = setOf("com.a")),
            ),
        )

        // Shifting window -> WEAKEN_SCHEDULE
        assertEquals(
            StrictActionKind.WEAKEN_SCHEDULE,
            StrictModeEngine.requiresStrictChallengeForScheduleEdit(
                strictModeEnabled = true,
                existing = schedule,
                updated = schedule.copy(startMinutesOfDay = 23 * 60, endMinutesOfDay = 7 * 60 + 30),
            ),
        )
    }
}
