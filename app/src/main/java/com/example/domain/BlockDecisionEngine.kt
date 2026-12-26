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
     * The given non-protected app has reached or exceeded its daily limit while
     * the screen is interactive. The overlay should be shown for [packageName].
     */
    data class Block(
        val packageName: String,
        val usedMs: Long,
        val limitMs: Long,
        val millisUntilReset: Long,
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
 * - Stateless across ticks so reopening a blocked app always triggers Block again,
 *   and switching to Home or an allowed app always returns Allow immediately.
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
        // If there are no active limits configured, never show an overlay or nag.
        if (limitsByPackageMs.isEmpty()) {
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
        // Prefer the primary (most recently resumed) package when multiple are blocked.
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
            val limitMs = limitsByPackageMs[pkg] ?: continue
            if (limitMs <= 0L) continue
            val usedMs = snapshot.usageByPackageMs[pkg] ?: 0L
            if (usedMs >= limitMs) {
                return BlockDecision.Block(
                    packageName = pkg,
                    usedMs = usedMs,
                    limitMs = limitMs,
                    millisUntilReset = millisUntilReset,
                )
            }
        }

        return BlockDecision.Allow()
    }
}
