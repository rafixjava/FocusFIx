package com.example

import android.content.Context
import com.example.data.local.FocusLockDatabase
import com.example.data.local.FocusPreferences
import com.example.data.repository.FocusRepository
import com.example.data.system.InstalledAppsProvider
import com.example.data.system.PermissionHealthChecker
import com.example.data.system.UsageStatsCollector

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    private val database: FocusLockDatabase by lazy {
        FocusLockDatabase.create(appContext)
    }

    private val preferences: FocusPreferences by lazy {
        FocusPreferences(appContext)
    }

    private val permissionChecker: PermissionHealthChecker by lazy {
        PermissionHealthChecker(appContext)
    }

    private val installedAppsProvider: InstalledAppsProvider by lazy {
        InstalledAppsProvider(appContext)
    }

    private val usageStatsCollector: UsageStatsCollector by lazy {
        UsageStatsCollector(appContext, permissionChecker)
    }

    val focusRepository: FocusRepository by lazy {
        FocusRepository(
            dailyUsageDao = database.dailyUsageDao(),
            limitDao = database.limitDao(),
            warningEventDao = database.warningEventDao(),
            scheduleDao = database.scheduleDao(),
            strictModeReasonDao = database.strictModeReasonDao(),
            preferences = preferences,
            permissionChecker = permissionChecker,
            installedAppsProvider = installedAppsProvider,
            usageStatsCollector = usageStatsCollector,
        )
    }
}
