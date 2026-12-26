package com.example.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class DayWindowCalculatorTest {

    private val nyZone = ZoneId.of("America/New_York")
    private val utcZone = ZoneId.of("UTC")

    @Test
    fun `local midnight day change detected accurately`() {
        val beforeMidnight = LocalDateTime.of(2026, 6, 15, 23, 59, 59)
            .atZone(utcZone).toInstant().toEpochMilli()
        val afterMidnight = LocalDateTime.of(2026, 6, 16, 0, 0, 1)
            .atZone(utcZone).toInstant().toEpochMilli()

        val keyBefore = DayWindowCalculator.localDayKey(beforeMidnight, utcZone)
        val keyAfter = DayWindowCalculator.localDayKey(afterMidnight, utcZone)

        assertEquals("2026-06-15", keyBefore)
        assertEquals("2026-06-16", keyAfter)
        assertFalse(DayWindowCalculator.hasDayChanged(keyBefore, beforeMidnight, utcZone))
        assertTrue(DayWindowCalculator.hasDayChanged(keyBefore, afterMidnight, utcZone))
    }

    @Test
    fun `timezone change alters day key at same instant`() {
        val instantMs = LocalDateTime.of(2026, 6, 16, 2, 0, 0)
            .atZone(utcZone).toInstant().toEpochMilli()

        val utcKey = DayWindowCalculator.localDayKey(instantMs, utcZone)
        val nyKey = DayWindowCalculator.localDayKey(instantMs, nyZone)

        assertEquals("2026-06-16", utcKey)
        assertEquals("2026-06-15", nyKey)
    }

    @Test
    fun `spring forward DST day length is 23 hours`() {
        val dstDay = LocalDateTime.of(2026, 3, 8, 12, 0, 0)
            .atZone(nyZone).toInstant().toEpochMilli()
        val start = DayWindowCalculator.startOfLocalDayEpochMs(dstDay, nyZone)
        val next = DayWindowCalculator.nextMidnightEpochMs(dstDay, nyZone)
        val hours = (next - start) / (60L * 60L * 1000L)
        assertEquals(23L, hours)
    }

    @Test
    fun `fall back DST day length is 25 hours`() {
        val dstDay = LocalDateTime.of(2026, 11, 1, 12, 0, 0)
            .atZone(nyZone).toInstant().toEpochMilli()
        val start = DayWindowCalculator.startOfLocalDayEpochMs(dstDay, nyZone)
        val next = DayWindowCalculator.nextMidnightEpochMs(dstDay, nyZone)
        val hours = (next - start) / (60L * 60L * 1000L)
        assertEquals(25L, hours)
    }

    @Test
    fun `detectClockAnomaly identifies reboot forward and backward shifts`() {
        assertEquals(
            ClockChangeType.REBOOT_DETECTED,
            DayWindowCalculator.detectClockAnomaly(
                previousWallMs = 1_000_000L,
                currentWallMs = 1_060_000L,
                previousElapsedMs = 500_000L,
                currentElapsedMs = 10_000L,
            ),
        )
        assertEquals(
            ClockChangeType.CLOCK_MOVED_FORWARD,
            DayWindowCalculator.detectClockAnomaly(
                previousWallMs = 1_000_000L,
                currentWallMs = 1_100_000L,
                previousElapsedMs = 500_000L,
                currentElapsedMs = 501_000L,
            ),
        )
        assertEquals(
            ClockChangeType.CLOCK_MOVED_BACKWARD,
            DayWindowCalculator.detectClockAnomaly(
                previousWallMs = 1_000_000L,
                currentWallMs = 950_000L,
                previousElapsedMs = 500_000L,
                currentElapsedMs = 501_000L,
            ),
        )
        assertEquals(
            ClockChangeType.NONE,
            DayWindowCalculator.detectClockAnomaly(
                previousWallMs = 1_000_000L,
                currentWallMs = 1_001_000L,
                previousElapsedMs = 500_000L,
                currentElapsedMs = 501_000L,
            ),
        )
    }

    @Test
    fun `formatDuration and formatCountdown produce clean readable labels`() {
        assertEquals("0s", DayWindowCalculator.formatDuration(0L))
        assertEquals("45s", DayWindowCalculator.formatDuration(45_000L))
        assertEquals("3m 05s", DayWindowCalculator.formatDuration(185_000L))
        assertEquals("14m", DayWindowCalculator.formatDuration(14 * 60_000L + 22_000L))
        assertEquals("2h 15m", DayWindowCalculator.formatDuration((2 * 60 + 15) * 60_000L))
        assertEquals("1h 0m", DayWindowCalculator.formatCountdown(60 * 60_000L))
    }
}
