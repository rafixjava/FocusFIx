package com.example.domain

enum class StrictActionKind(val storageValue: String, val title: String) {
    RAISE_LIMIT("raise_limit", "Raise daily limit"),
    PAUSE_LIMIT("pause_limit", "Pause limit"),
    DELETE_LIMIT("delete_limit", "Delete limit"),
    WEAKEN_SCHEDULE("weaken_schedule", "Change schedule"),
    PAUSE_SCHEDULE("pause_schedule", "Pause schedule"),
    DELETE_SCHEDULE("delete_schedule", "Delete schedule"),
    DISABLE_STRICT_MODE("disable_strict_mode", "Turn off strict mode"),
}

/**
 * Pure Kotlin strict-mode cooldown & reason validator.
 *
 * Uses strictly monotonic elapsedRealtime milliseconds — wall-clock edits
 * (jumping forward/backward) can NEVER skip the 60-second wait.
 * The challenge state is intentionally ephemeral so leaving the screen or
 * restarting the app always restarts the 60-second countdown.
 */
object StrictModeEngine {

    const val WAIT_DURATION_MS: Long = 60_000L
    const val MIN_REASON_LENGTH: Int = 8

    fun remainingWaitMs(
        startedAtElapsedMs: Long,
        nowElapsedMs: Long,
        waitDurationMs: Long = WAIT_DURATION_MS,
    ): Long {
        if (startedAtElapsedMs <= 0L || nowElapsedMs < startedAtElapsedMs) {
            return waitDurationMs
        }
        val elapsed = nowElapsedMs - startedAtElapsedMs
        return (waitDurationMs - elapsed).coerceIn(0L, waitDurationMs)
    }

    fun isReasonValid(reason: String): Boolean =
        reason.trim().length >= MIN_REASON_LENGTH

    fun canConfirm(
        startedAtElapsedMs: Long,
        nowElapsedMs: Long,
        reason: String,
    ): Boolean = remainingWaitMs(startedAtElapsedMs, nowElapsedMs) == 0L && isReasonValid(reason)

    fun requiresStrictChallengeForLimitEdit(
        strictModeEnabled: Boolean,
        existing: LimitRule,
        newDailyLimitMs: Long,
        newIsPaused: Boolean,
        newPackageNames: Set<String>,
    ): StrictActionKind? {
        if (!strictModeEnabled) return null
        if (!existing.isPaused && newIsPaused) return StrictActionKind.PAUSE_LIMIT
        if (newDailyLimitMs > existing.dailyLimitMs) return StrictActionKind.RAISE_LIMIT
        if (existing.packageNames.any { it !in newPackageNames }) return StrictActionKind.RAISE_LIMIT
        return null
    }

    fun requiresStrictChallengeForScheduleEdit(
        strictModeEnabled: Boolean,
        existing: ScheduleRule,
        updated: ScheduleRule,
    ): StrictActionKind? {
        if (!strictModeEnabled) return null
        if (!existing.isPaused && updated.isPaused) return StrictActionKind.PAUSE_SCHEDULE
        if (ScheduleEngine.doesEditWeakenSchedule(existing, updated)) return StrictActionKind.WEAKEN_SCHEDULE
        return null
    }
}
