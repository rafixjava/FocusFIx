package com.example.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

enum class ClockChangeType {
    NONE,
    REBOOT_DETECTED,
    CLOCK_MOVED_FORWARD,
    CLOCK_MOVED_BACKWARD,
}

object DayWindowCalculator {
    private val dayKeyFormatter: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    const val CLOCK_DRIFT_TOLERANCE_MS: Long = 5_000L

    fun localDate(nowEpochMs: Long, zoneId: ZoneId): LocalDate =
        Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()

    fun localDayKey(nowEpochMs: Long, zoneId: ZoneId): String =
        localDate(nowEpochMs, zoneId).format(dayKeyFormatter)

    fun startOfLocalDayEpochMs(nowEpochMs: Long, zoneId: ZoneId): Long =
        localDate(nowEpochMs, zoneId).atStartOfDay(zoneId).toInstant().toEpochMilli()

    fun nextMidnightEpochMs(nowEpochMs: Long, zoneId: ZoneId): Long =
        localDate(nowEpochMs, zoneId).plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()

    fun millisUntilReset(nowEpochMs: Long, zoneId: ZoneId): Long =
        (nextMidnightEpochMs(nowEpochMs, zoneId) - nowEpochMs).coerceAtLeast(0L)

    fun hasDayChanged(
        previousDayKey: String?,
        nowEpochMs: Long,
        zoneId: ZoneId,
    ): Boolean {
        if (previousDayKey.isNullOrBlank()) return true
        return previousDayKey != localDayKey(nowEpochMs, zoneId)
    }

    /**
     * Compares wall-clock progress against monotonic elapsedRealtime progress
     * to distinguish normal passage of time from reboots and manual clock edits.
     */
    fun detectClockAnomaly(
        previousWallMs: Long,
        currentWallMs: Long,
        previousElapsedMs: Long,
        currentElapsedMs: Long,
        toleranceMs: Long = CLOCK_DRIFT_TOLERANCE_MS,
    ): ClockChangeType {
        if (previousWallMs <= 0L || previousElapsedMs <= 0L) return ClockChangeType.NONE
        if (currentElapsedMs < previousElapsedMs) return ClockChangeType.REBOOT_DETECTED

        val wallDelta = currentWallMs - previousWallMs
        val elapsedDelta = currentElapsedMs - previousElapsedMs
        val drift = wallDelta - elapsedDelta

        return when {
            wallDelta < -toleranceMs -> ClockChangeType.CLOCK_MOVED_BACKWARD
            drift > toleranceMs -> ClockChangeType.CLOCK_MOVED_FORWARD
            drift < -toleranceMs -> ClockChangeType.CLOCK_MOVED_BACKWARD
            else -> ClockChangeType.NONE
        }
    }

    /**
     * Safe delta between two samples that survives clock jumps and reboots
     * by falling back to monotonic elapsed delta when possible.
     */
    fun safeElapsedDeltaMs(
        previousWallMs: Long,
        currentWallMs: Long,
        previousElapsedMs: Long,
        currentElapsedMs: Long,
        maxSingleTickMs: Long = 10_000L,
    ): Long {
        if (previousElapsedMs > 0L && currentElapsedMs >= previousElapsedMs) {
            val monotonic = currentElapsedMs - previousElapsedMs
            return monotonic.coerceIn(0L, maxSingleTickMs)
        }
        val wall = currentWallMs - previousWallMs
        return if (wall > 0L && abs(wall) <= maxSingleTickMs) wall else 0L
    }

    fun formatDuration(millis: Long): String {
        val totalSeconds = (millis.coerceAtLeast(0L) / 1000L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L

        return when {
            hours > 0L -> "${hours}h ${minutes}m"
            minutes > 0L -> if (seconds > 0L && minutes < 10L) {
                "${minutes}m ${seconds.toString().padStart(2, '0')}s"
            } else {
                "${minutes}m"
            }
            else -> "${seconds}s"
        }
    }

    fun formatCountdown(millis: Long): String {
        val totalMinutes = (millis.coerceAtLeast(0L) + 59_999L) / 60_000L
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return when {
            hours > 0L -> "${hours}h ${minutes}m"
            millis >= 60_000L -> "${minutes}m"
            else -> "${(millis.coerceAtLeast(0L) / 1000L)}s"
        }
    }
}
