package com.example.data.system

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.PowerManager
import com.example.domain.DayWindowCalculator
import com.example.domain.RawUsageEvent
import com.example.domain.UsageEventKind
import com.example.domain.UsageEventProcessor
import com.example.domain.UsageSnapshot
import java.time.ZoneId

/**
 * Reads foreground and lifecycle events from UsageStatsManager.queryEvents
 * and converts them into an accurate daily UsageSnapshot.
 */
class UsageStatsCollector(
    private val context: Context,
    private val permissionChecker: PermissionHealthChecker,
) {
    private val lookbackBeforeMidnightMs: Long = 6L * 60L * 60L * 1000L // 6h buffer for midnight crossings

    fun collectToday(
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): UsageSnapshot? {
        if (!permissionChecker.hasUsageAccess()) return null

        val usageStatsManager = context.getSystemService(UsageStatsManager::class.java) ?: return null
        val powerManager = context.getSystemService(PowerManager::class.java)
        val isInteractive = powerManager?.isInteractive ?: true

        val windowStartMs = DayWindowCalculator.startOfLocalDayEpochMs(nowEpochMs, zoneId)
        val queryStartMs = (windowStartMs - lookbackBeforeMidnightMs).coerceAtLeast(0L)

        val rawEvents = ArrayList<RawUsageEvent>(256)
        try {
            val events = usageStatsManager.queryEvents(queryStartMs, nowEpochMs) ?: return null
            val cursor = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(cursor)
                val kind = mapEventType(cursor.eventType)
                if (kind != UsageEventKind.OTHER) {
                    rawEvents.add(
                        RawUsageEvent(
                            packageName = cursor.packageName.orEmpty(),
                            kind = kind,
                            timestampMs = cursor.timeStamp,
                            className = cursor.className,
                        ),
                    )
                }
            }
        } catch (_: SecurityException) {
            return null
        } catch (_: RuntimeException) {
            return null
        }

        return UsageEventProcessor.processEvents(
            events = rawEvents,
            windowStartMs = windowStartMs,
            windowEndMs = nowEpochMs,
            screenCurrentlyInteractive = isInteractive,
        )
    }

    private fun mapEventType(eventType: Int): UsageEventKind = when (eventType) {
        UsageEvents.Event.ACTIVITY_RESUMED -> UsageEventKind.ACTIVITY_RESUMED
        UsageEvents.Event.ACTIVITY_PAUSED -> UsageEventKind.ACTIVITY_PAUSED
        UsageEvents.Event.ACTIVITY_STOPPED -> UsageEventKind.ACTIVITY_STOPPED
        UsageEvents.Event.SCREEN_INTERACTIVE -> UsageEventKind.SCREEN_INTERACTIVE
        UsageEvents.Event.SCREEN_NON_INTERACTIVE -> UsageEventKind.SCREEN_NON_INTERACTIVE
        UsageEvents.Event.KEYGUARD_SHOWN -> UsageEventKind.KEYGUARD_SHOWN
        UsageEvents.Event.KEYGUARD_HIDDEN -> UsageEventKind.KEYGUARD_HIDDEN
        UsageEvents.Event.DEVICE_SHUTDOWN -> UsageEventKind.DEVICE_SHUTDOWN
        UsageEvents.Event.DEVICE_STARTUP -> UsageEventKind.DEVICE_STARTUP
        else -> UsageEventKind.OTHER
    }
}
