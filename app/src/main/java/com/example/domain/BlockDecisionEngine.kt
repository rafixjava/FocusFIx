package com.example.domain

enum class BlockSourceKind {
    LIMIT,
    SCHEDULE,
}

sealed interface BlockDecision {
    /**
     * Foreground is allowed (not limited/scheduled, under limit, protected, on Home,
     * screen off, reset reached, or missing required permissions).
     */
    data class Allow(
        val revokedPermissionMessage: String? = null,
    ) : BlockDecision

    /**
     * The given non-protected app is blocked by an active schedule or used-up daily limit.
     * [millisUntilReset] holds the countdown until the active block ends (midnight for limits,
     * schedule end time for schedules, or whichever keeps the app blocked longer on overlap).
     */
    data class Block(
        val packageName: String,
        val usedMs: Long,
        val limitMs: Long,
        val millisUntilReset: Long,
        val triggeredRuleName: String? = null,
        val sourceKind: BlockSourceKind = BlockSourceKind.LIMIT,
        val endsLabel: String = "Until midnight reset",
    ) : BlockDecision
}

/**
 * Pure Kotlin decision engine combining daily limits and active schedules.
 */
object BlockDecisionEngine {

    fun evaluate(
        snapshot: UsageSnapshot?,
        limitsByPackageMs: Map<String, Long>,
        policy: ProtectedPackagePolicy,
        isScreenInteractive: Boolean,
        hasUsageAccess: Boolean,
        hasOverlayPermission: Boolean,
        millisUntilReset: Long,
    ): BlockDecision {
        val syntheticProgress = limitsByPackageMs.entries.mapIndexed { index, (pkg, limitMs) ->
            val usedMs = snapshot?.usageByPackageMs?.get(pkg) ?: 0L
            LimitProgress(
                rule = LimitRule(
                    id = (index + 1).toLong(),
                    name = pkg,
                    isGroup = false,
                    dailyLimitMs = limitMs,
                    isPaused = false,
                    packageNames = setOf(pkg),
                ),
                usedMs = usedMs,
                remainingMs = (limitMs - usedMs).coerceAtLeast(0L),
                fractionUsed = if (limitMs > 0L) (usedMs.toFloat() / limitMs.toFloat()).coerceIn(0f, 1f) else 0f,
                isReached = !policy.isProtected(pkg) && limitMs > 0L && usedMs >= limitMs,
            )
        }
        return evaluateAll(
            snapshot = snapshot,
            limitProgresses = syntheticProgress,
            activeSchedules = emptyList(),
            policy = policy,
            isScreenInteractive = isScreenInteractive,
            hasUsageAccess = hasUsageAccess,
            hasOverlayPermission = hasOverlayPermission,
            millisUntilMidnightReset = millisUntilReset,
        )
    }

    fun evaluateLimits(
        snapshot: UsageSnapshot?,
        limitProgresses: List<LimitProgress>,
        policy: ProtectedPackagePolicy,
        isScreenInteractive: Boolean,
        hasUsageAccess: Boolean,
        hasOverlayPermission: Boolean,
        millisUntilReset: Long,
    ): BlockDecision = evaluateAll(
        snapshot = snapshot,
        limitProgresses = limitProgresses,
        activeSchedules = emptyList(),
        policy = policy,
        isScreenInteractive = isScreenInteractive,
        hasUsageAccess = hasUsageAccess,
        hasOverlayPermission = hasOverlayPermission,
        millisUntilMidnightReset = millisUntilReset,
    )

    fun evaluateAll(
        snapshot: UsageSnapshot?,
        limitProgresses: List<LimitProgress>,
        activeSchedules: List<ActiveScheduleStatus>,
        policy: ProtectedPackagePolicy,
        isScreenInteractive: Boolean,
        hasUsageAccess: Boolean,
        hasOverlayPermission: Boolean,
        millisUntilMidnightReset: Long,
    ): BlockDecision {
        val activeLimits = limitProgresses.filter {
            !it.rule.isPaused && it.rule.dailyLimitMs > 0L && it.rule.packageNames.isNotEmpty()
        }
        if (activeLimits.isEmpty() && activeSchedules.isEmpty()) {
            return BlockDecision.Allow()
        }

        // Fail safely if permissions are revoked while rules are configured.
        if (!hasUsageAccess) {
            return BlockDecision.Allow(
                revokedPermissionMessage = "Usage Access was turned off. App blocking is paused.",
            )
        }
        if (!hasOverlayPermission) {
            return BlockDecision.Allow(
                revokedPermissionMessage = "Display over other apps was turned off. App blocking is paused.",
            )
        }

        if (!isScreenInteractive || snapshot == null) {
            return BlockDecision.Allow()
        }

        val orderedActive = buildList {
            val primary = snapshot.primaryForegroundPackage
            if (!primary.isNullOrBlank() && primary in snapshot.activeForegroundPackages) {
                add(primary)
            }
            for (pkg in snapshot.activeForegroundPackages) {
                if (pkg != primary) add(pkg)
            }
        }

        for (pkg in orderedActive) {
            if (policy.isProtected(pkg)) continue

            val scheduleMatch = activeSchedules
                .filter { pkg in it.rule.packageNames && it.millisUntilEnd > 0L }
                .maxByOrNull { it.millisUntilEnd }

            val limitMatch = if (millisUntilMidnightReset > 0L) {
                activeLimits
                    .filter { pkg in it.rule.packageNames && it.isReached }
                    .minByOrNull { if (it.rule.isGroup) 1 else 0 }
            } else {
                null
            }

            if (scheduleMatch != null && limitMatch != null) {
                // Report whichever restriction keeps the app blocked longer so the end time is accurate.
                return if (scheduleMatch.millisUntilEnd >= millisUntilMidnightReset) {
                    BlockDecision.Block(
                        packageName = pkg,
                        usedMs = limitMatch.usedMs,
                        limitMs = limitMatch.rule.dailyLimitMs,
                        millisUntilReset = scheduleMatch.millisUntilEnd,
                        triggeredRuleName = scheduleMatch.rule.name,
                        sourceKind = BlockSourceKind.SCHEDULE,
                        endsLabel = "Until ${scheduleMatch.endTimeLabel}",
                    )
                } else {
                    BlockDecision.Block(
                        packageName = pkg,
                        usedMs = limitMatch.usedMs,
                        limitMs = limitMatch.rule.dailyLimitMs,
                        millisUntilReset = millisUntilMidnightReset,
                        triggeredRuleName = if (limitMatch.rule.isGroup) limitMatch.rule.name else null,
                        sourceKind = BlockSourceKind.LIMIT,
                        endsLabel = "Until midnight reset",
                    )
                }
            }

            if (scheduleMatch != null) {
                return BlockDecision.Block(
                    packageName = pkg,
                    usedMs = 0L,
                    limitMs = 0L,
                    millisUntilReset = scheduleMatch.millisUntilEnd,
                    triggeredRuleName = scheduleMatch.rule.name,
                    sourceKind = BlockSourceKind.SCHEDULE,
                    endsLabel = "Until ${scheduleMatch.endTimeLabel}",
                )
            }

            if (limitMatch != null) {
                return BlockDecision.Block(
                    packageName = pkg,
                    usedMs = limitMatch.usedMs,
                    limitMs = limitMatch.rule.dailyLimitMs,
                    millisUntilReset = millisUntilMidnightReset,
                    triggeredRuleName = if (limitMatch.rule.isGroup) limitMatch.rule.name else null,
                    sourceKind = BlockSourceKind.LIMIT,
                    endsLabel = "Until midnight reset",
                )
            }
        }

        return BlockDecision.Allow()
    }
}
