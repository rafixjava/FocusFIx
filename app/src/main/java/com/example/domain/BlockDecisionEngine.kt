package com.example.domain

sealed interface BlockDecision {
    /**
     * Foreground is allowed (either not limited, under limit, protected, on Home,
     * screen off, midnight reached, or missing required permissions).
     */
    data class Allow(
        val revokedPermissionMessage: String? = null,
    ) : BlockDecision

    /**
     * The given non-protected app has reached or exceeded an active daily limit while
     * the screen is interactive. The overlay should be shown for [packageName].
     */
    data class Block(
        val packageName: String,
        val usedMs: Long,
        val limitMs: Long,
        val millisUntilReset: Long,
        val triggeredRuleName: String? = null,
    ) : BlockDecision
}

/**
 * Pure Kotlin decision engine determining whether the blocking overlay must be shown.
 *
 * Design guarantees:
 * - Never blocks when the screen is off, at/past midnight reset, or if required
 *   permissions are missing (fails safely instead of crashing or trapping the user).
 * - Never blocks protected apps (launcher, Phone, Settings, SMS, emergency, FocusLock).
 * - Evaluates ALL active foreground packages so split-screen cannot bypass a limit.
 * - An app belonging to multiple limits is blocked when ANY one active limit is reached.
 * - Stateless across ticks so reopening a blocked app always triggers Block again,
 *   and switching to Home or an allowed app always returns Allow immediately.
 */
object BlockDecisionEngine {

    /**
     * Evaluates single-app limit maps (used by Phase 2 tests and debug rule fallback).
     */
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
        return evaluateLimits(
            snapshot = snapshot,
            limitProgresses = syntheticProgress,
            policy = policy,
            isScreenInteractive = isScreenInteractive,
            hasUsageAccess = hasUsageAccess,
            hasOverlayPermission = hasOverlayPermission,
            millisUntilReset = millisUntilReset,
        )
    }

    /**
     * Evaluates full app and group [LimitProgress] rules, blocking an app when ANY
     * active limit containing it has reached 100%.
     */
    fun evaluateLimits(
        snapshot: UsageSnapshot?,
        limitProgresses: List<LimitProgress>,
        policy: ProtectedPackagePolicy,
        isScreenInteractive: Boolean,
        hasUsageAccess: Boolean,
        hasOverlayPermission: Boolean,
        millisUntilReset: Long,
    ): BlockDecision {
        val activeRules = limitProgresses.filter { !it.rule.isPaused && it.rule.dailyLimitMs > 0L && it.rule.packageNames.isNotEmpty() }
        if (activeRules.isEmpty()) {
            return BlockDecision.Allow()
        }

        // Fail safely if permissions are revoked while limits are configured.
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

        // Do not hold an overlay while screen is off or right at/after midnight reset.
        if (!isScreenInteractive || millisUntilReset <= 0L || snapshot == null) {
            return BlockDecision.Allow()
        }

        // Inspect all currently resumed packages (supports split-screen).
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
            // If an app belongs to multiple active limits, block when ANY one is reached.
            val triggered = activeRules
                .filter { pkg in it.rule.packageNames && it.isReached }
                .minByOrNull { if (it.rule.isGroup) 1 else 0 }

            if (triggered != null) {
                return BlockDecision.Block(
                    packageName = pkg,
                    usedMs = triggered.usedMs,
                    limitMs = triggered.rule.dailyLimitMs,
                    millisUntilReset = millisUntilReset,
                    triggeredRuleName = if (triggered.rule.isGroup) triggered.rule.name else null,
                )
            }
        }

        return BlockDecision.Allow()
    }
}
