package com.example.domain

data class PermissionHealthState(
    val hasUsageAccess: Boolean = false,
    val hasOverlayPermission: Boolean = false,
    val hasNotificationPermission: Boolean = true,
    val isBatteryOptimizationIgnored: Boolean = false,
    val requiresNotificationRuntimePermission: Boolean = false,
) {
    val missingCoreCount: Int
        get() = listOf(
            hasUsageAccess,
            hasOverlayPermission,
            hasNotificationPermission || !requiresNotificationRuntimePermission,
        ).count { !it }

    val allRequiredReady: Boolean
        get() = hasUsageAccess &&
            hasOverlayPermission &&
            (hasNotificationPermission || !requiresNotificationRuntimePermission)
}

data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val isProtected: Boolean,
    val protectedReason: String? = null,
)

data class AppUsageItem(
    val packageName: String,
    val label: String,
    val usageTodayMs: Long,
    val isForegroundNow: Boolean,
    val isProtected: Boolean,
    val protectedReason: String? = null,
)

data class MonitorEngineState(
    val isServiceRunning: Boolean = false,
    val isScreenInteractive: Boolean = true,
    val dayKey: String = "",
    val timeZoneId: String = "",
    val primaryForegroundPackage: String? = null,
    val primaryForegroundLabel: String? = null,
    val activeForegroundPackages: Set<String> = emptySet(),
    val totalUsageTodayMs: Long = 0L,
    val millisUntilReset: Long = 0L,
    val eventCount: Int = 0,
    val lastUpdatedEpochMs: Long = 0L,
    val appUsages: List<AppUsageItem> = emptyList(),
    val protectedCount: Int = 0,
    val lastClockAnomaly: ClockChangeType = ClockChangeType.NONE,
    val activeBlockedPackage: String? = null,
    val revokedBlockingWarning: String? = null,
    val limitProgresses: List<LimitProgress> = emptyList(),
    val budgetSummary: BudgetSummary = BudgetSummary(
        hasActiveLimits = false,
        budgetProgress = null,
        remainingMs = null,
        tightestLimitName = null,
        anyLimitReached = false,
    ),
    val sevenDayHistory: List<DailyBarPoint> = emptyList(),
    val schedules: List<ScheduleRule> = emptyList(),
    val activeSchedules: List<ActiveScheduleStatus> = emptyList(),
    val strictModeReasonCount: Int = 0,
)
