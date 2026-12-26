package com.example.domain

enum class UsageEventKind {
    ACTIVITY_RESUMED,
    ACTIVITY_PAUSED,
    ACTIVITY_STOPPED,
    SCREEN_INTERACTIVE,
    SCREEN_NON_INTERACTIVE,
    KEYGUARD_SHOWN,
    KEYGUARD_HIDDEN,
    DEVICE_SHUTDOWN,
    DEVICE_STARTUP,
    OTHER,
}

data class RawUsageEvent(
    val packageName: String,
    val kind: UsageEventKind,
    val timestampMs: Long,
    val className: String? = null,
)

data class UsageSnapshot(
    val windowStartMs: Long,
    val windowEndMs: Long,
    val primaryForegroundPackage: String?,
    val activeForegroundPackages: Set<String>,
    val usageByPackageMs: Map<String, Long>,
    val eventCount: Int,
) {
    val totalUsageMs: Long
        get() = usageByPackageMs.values.sum()
}

/**
 * Pure Kotlin processor for UsageStatsManager.queryEvents data.
 *
 * Design notes:
 * - Tracks ALL simultaneously resumed packages so split-screen apps are both
 *   measured accurately without starving either app.
 * - Clips intervals strictly to [windowStartMs, windowEndMs] so sessions that
 *   cross local midnight only count toward the current local day.
 * - Closes open sessions on SCREEN_NON_INTERACTIVE, KEYGUARD_SHOWN,
 *   DEVICE_SHUTDOWN, and DEVICE_STARTUP so time spent locked or powered off is
 *   never misattributed as foreground usage.
 * - Caps single-session jumps against abnormal backward/forward clock shifts.
 */
object UsageEventProcessor {

    private const val MAX_OPEN_SESSION_GAP_MS = 12L * 60L * 60L * 1000L // 12 hours safety cap

    private data class OpenSession(
        val startedAtMs: Long,
        val activeClasses: MutableSet<String>,
    )

    fun processEvents(
        events: List<RawUsageEvent>,
        windowStartMs: Long,
        windowEndMs: Long,
        screenCurrentlyInteractive: Boolean = true,
    ): UsageSnapshot {
        val safeEndMs = maxOf(windowStartMs, windowEndMs)
        val sorted = events
            .asSequence()
            .filter { it.timestampMs in 0L..safeEndMs }
            .sortedBy { it.timestampMs }
            .toList()

        val totals = LinkedHashMap<String, Long>()
        val openSessions = LinkedHashMap<String, OpenSession>()
        val lastResumeOrder = ArrayList<String>()
        var isLockedOrScreenOff = false

        fun closeSession(packageName: String, atTimestampMs: Long) {
            val session = openSessions.remove(packageName) ?: return
            lastResumeOrder.remove(packageName)
            val clampedStart = maxOf(session.startedAtMs, windowStartMs)
            val clampedEnd = minOf(atTimestampMs, safeEndMs)
            val duration = clampedEnd - clampedStart
            if (duration in 1L..MAX_OPEN_SESSION_GAP_MS) {
                totals[packageName] = (totals[packageName] ?: 0L) + duration
            }
        }

        fun closeAllSessions(atTimestampMs: Long) {
            val openPackages = openSessions.keys.toList()
            for (pkg in openPackages) {
                closeSession(pkg, atTimestampMs)
            }
        }

        fun markResumed(event: RawUsageEvent) {
            if (event.packageName.isBlank()) return
            isLockedOrScreenOff = false
            val existing = openSessions[event.packageName]
            if (existing == null) {
                val classes = mutableSetOf<String>()
                if (!event.className.isNullOrBlank()) classes.add(event.className)
                openSessions[event.packageName] = OpenSession(
                    startedAtMs = event.timestampMs,
                    activeClasses = classes,
                )
            } else if (!event.className.isNullOrBlank()) {
                existing.activeClasses.add(event.className)
            }
            lastResumeOrder.remove(event.packageName)
            lastResumeOrder.add(event.packageName)
        }

        fun markPausedOrStopped(event: RawUsageEvent) {
            val existing = openSessions[event.packageName] ?: return
            val cls = event.className
            if (!cls.isNullOrBlank() && existing.activeClasses.isNotEmpty()) {
                existing.activeClasses.remove(cls)
                if (existing.activeClasses.isEmpty()) {
                    closeSession(event.packageName, event.timestampMs)
                }
            } else {
                closeSession(event.packageName, event.timestampMs)
            }
        }

        for (event in sorted) {
            when (event.kind) {
                UsageEventKind.ACTIVITY_RESUMED -> markResumed(event)
                UsageEventKind.ACTIVITY_PAUSED,
                UsageEventKind.ACTIVITY_STOPPED,
                -> markPausedOrStopped(event)

                UsageEventKind.SCREEN_NON_INTERACTIVE,
                UsageEventKind.KEYGUARD_SHOWN,
                UsageEventKind.DEVICE_SHUTDOWN,
                UsageEventKind.DEVICE_STARTUP,
                -> {
                    closeAllSessions(event.timestampMs)
                    isLockedOrScreenOff = event.kind != UsageEventKind.DEVICE_STARTUP
                }

                UsageEventKind.SCREEN_INTERACTIVE,
                UsageEventKind.KEYGUARD_HIDDEN,
                -> {
                    isLockedOrScreenOff = false
                }

                UsageEventKind.OTHER -> Unit
            }
        }

        val activePackages: Set<String>
        val primaryForeground: String?
        if (screenCurrentlyInteractive && !isLockedOrScreenOff && openSessions.isNotEmpty()) {
            activePackages = openSessions.keys.toSet()
            primaryForeground = lastResumeOrder.lastOrNull()
            // Account for ongoing foreground time up to safeEndMs without losing open state.
            for ((pkg, session) in openSessions) {
                val clampedStart = maxOf(session.startedAtMs, windowStartMs)
                val duration = safeEndMs - clampedStart
                if (duration in 1L..MAX_OPEN_SESSION_GAP_MS) {
                    totals[pkg] = (totals[pkg] ?: 0L) + duration
                }
            }
        } else {
            activePackages = emptySet()
            primaryForeground = null
        }

        return UsageSnapshot(
            windowStartMs = windowStartMs,
            windowEndMs = safeEndMs,
            primaryForegroundPackage = primaryForeground,
            activeForegroundPackages = activePackages,
            usageByPackageMs = totals,
            eventCount = sorted.size,
        )
    }
}
