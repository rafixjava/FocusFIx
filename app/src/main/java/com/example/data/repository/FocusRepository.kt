package com.example.data.repository

import android.os.SystemClock
import com.example.BuildConfig
import com.example.data.local.DailyUsageDao
import com.example.data.local.DailyUsageEntity
import com.example.data.local.FocusPreferences
import com.example.data.local.StoredPreferences
import com.example.data.local.ThemeMode
import com.example.data.system.InstalledAppsProvider
import com.example.data.system.PermissionHealthChecker
import com.example.data.system.UsageStatsCollector
import com.example.domain.AppUsageItem
import com.example.domain.BlockDecision
import com.example.domain.BlockDecisionEngine
import com.example.domain.ClockChangeType
import com.example.domain.DayWindowCalculator
import com.example.domain.MonitorEngineState
import com.example.domain.PermissionHealthState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.time.ZoneId

class FocusRepository(
    private val dailyUsageDao: DailyUsageDao,
    private val preferences: FocusPreferences,
    val permissionChecker: PermissionHealthChecker,
    val installedAppsProvider: InstalledAppsProvider,
    private val usageStatsCollector: UsageStatsCollector,
) {
    private val _engineState = MutableStateFlow(
        MonitorEngineState(
            dayKey = DayWindowCalculator.localDayKey(System.currentTimeMillis(), ZoneId.systemDefault()),
            timeZoneId = ZoneId.systemDefault().id,
            millisUntilReset = DayWindowCalculator.millisUntilReset(System.currentTimeMillis(), ZoneId.systemDefault()),
        ),
    )
    val engineState: StateFlow<MonitorEngineState> = _engineState.asStateFlow()

    private val _permissionHealth = MutableStateFlow(permissionChecker.checkHealth())
    val permissionHealth: StateFlow<PermissionHealthState> = _permissionHealth.asStateFlow()

    private val _blockDecision = MutableStateFlow<BlockDecision>(BlockDecision.Allow())
    val blockDecision: StateFlow<BlockDecision> = _blockDecision.asStateFlow()

    val preferencesFlow: Flow<StoredPreferences> = preferences.preferencesFlow

    @Volatile
    private var lastPersistElapsedMs: Long = 0L

    fun refreshPermissionHealth(): PermissionHealthState {
        val state = permissionChecker.checkHealth()
        _permissionHealth.value = state
        return state
    }

    fun setServiceRunning(running: Boolean) {
        _engineState.update { it.copy(isServiceRunning = running) }
    }

    fun setScreenInteractive(interactive: Boolean) {
        _engineState.update { it.copy(isScreenInteractive = interactive) }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        preferences.setOnboardingCompleted(completed)
    }

    suspend fun setMonitoringEnabled(enabled: Boolean) {
        preferences.setMonitoringEnabled(enabled)
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        preferences.setThemeMode(mode)
    }

    suspend fun setDebugTestRule(packageName: String?, limitMs: Long) {
        preferences.setDebugTestRule(packageName, limitMs)
        refreshUsageSnapshot(forcePersist = true)
    }

    private fun activeLimitsMs(prefs: StoredPreferences): Map<String, Long> {
        return if (BuildConfig.DEBUG && !prefs.debugTestPackage.isNullOrBlank() && prefs.debugTestLimitMs > 0L) {
            mapOf(prefs.debugTestPackage to prefs.debugTestLimitMs)
        } else {
            emptyMap()
        }
    }

    suspend fun refreshUsageSnapshot(
        forcePersist: Boolean = false,
        screenInteractive: Boolean = true,
    ): MonitorEngineState = withContext(Dispatchers.IO) {
        val nowWallMs = System.currentTimeMillis()
        val nowElapsedMs = SystemClock.elapsedRealtime()
        val zoneId = ZoneId.systemDefault()
        val dayKey = DayWindowCalculator.localDayKey(nowWallMs, zoneId)
        val storedPrefs = preferences.preferencesFlow.first()

        val anomaly = DayWindowCalculator.detectClockAnomaly(
            previousWallMs = storedPrefs.lastWallClockMs,
            currentWallMs = nowWallMs,
            previousElapsedMs = storedPrefs.lastElapsedMs,
            currentElapsedMs = nowElapsedMs,
        )

        val dayChanged = DayWindowCalculator.hasDayChanged(storedPrefs.lastDayKey, nowWallMs, zoneId)
        val timeZoneChanged = storedPrefs.lastTimeZoneId.isNotBlank() && storedPrefs.lastTimeZoneId != zoneId.id

        val health = refreshPermissionHealth()
        val policy = installedAppsProvider.getProtectedPolicy(forceRefresh = timeZoneChanged || dayChanged)
        val snapshot = if (health.hasUsageAccess) {
            usageStatsCollector.collectToday(nowEpochMs = nowWallMs, zoneId = zoneId)
        } else {
            null
        }

        val items = snapshot?.usageByPackageMs
            ?.entries
            ?.sortedWith(
                compareByDescending<Map.Entry<String, Long>> { it.key in snapshot.activeForegroundPackages }
                    .thenByDescending { it.value },
            )
            ?.map { (pkg, ms) ->
                AppUsageItem(
                    packageName = pkg,
                    label = installedAppsProvider.resolveLabel(pkg),
                    usageTodayMs = ms,
                    isForegroundNow = pkg in snapshot.activeForegroundPackages,
                    isProtected = policy.isProtected(pkg),
                    protectedReason = policy.categoryLabelFor(pkg),
                )
            }
            ?: emptyList()

        val primaryPkg = snapshot?.primaryForegroundPackage
        val primaryLabel = primaryPkg?.let { installedAppsProvider.resolveLabel(it) }
        val millisUntilReset = DayWindowCalculator.millisUntilReset(nowWallMs, zoneId)
        val decision = BlockDecisionEngine.evaluate(
            snapshot = snapshot,
            limitsByPackageMs = activeLimitsMs(storedPrefs),
            policy = policy,
            isScreenInteractive = screenInteractive,
            hasUsageAccess = health.hasUsageAccess,
            hasOverlayPermission = health.hasOverlayPermission,
            millisUntilReset = millisUntilReset,
        )
        _blockDecision.value = decision

        val activeBlockedPkg = (decision as? BlockDecision.Block)?.packageName
        val revokedWarning = (decision as? BlockDecision.Allow)?.revokedPermissionMessage

        val updated = MonitorEngineState(
            isServiceRunning = _engineState.value.isServiceRunning,
            isScreenInteractive = screenInteractive,
            dayKey = dayKey,
            timeZoneId = zoneId.id,
            primaryForegroundPackage = primaryPkg,
            primaryForegroundLabel = primaryLabel,
            activeForegroundPackages = snapshot?.activeForegroundPackages ?: emptySet(),
            totalUsageTodayMs = snapshot?.totalUsageMs ?: 0L,
            millisUntilReset = millisUntilReset,
            eventCount = snapshot?.eventCount ?: 0,
            lastUpdatedEpochMs = nowWallMs,
            appUsages = items,
            protectedCount = policy.protectedCount(),
            lastClockAnomaly = if (anomaly != ClockChangeType.NONE) {
                anomaly
            } else {
                _engineState.value.lastClockAnomaly
            },
            activeBlockedPackage = activeBlockedPkg,
            revokedBlockingWarning = revokedWarning,
        )
        _engineState.value = updated

        val shouldPersist = forcePersist ||
            dayChanged ||
            timeZoneChanged ||
            anomaly != ClockChangeType.NONE ||
            (nowElapsedMs - lastPersistElapsedMs) >= PERSIST_INTERVAL_MS

        if (shouldPersist) {
            if (snapshot != null && items.isNotEmpty()) {
                val entities = items.map { item ->
                    DailyUsageEntity(
                        dayKey = dayKey,
                        packageName = item.packageName,
                        usedMs = item.usageTodayMs,
                        updatedAtEpochMs = nowWallMs,
                    )
                }
                dailyUsageDao.upsertAll(entities)
            }
            // Keep 30 days of local history for Phase 3 charts while staying lean on disk.
            val oldestKeep = DayWindowCalculator.localDayKey(
                nowWallMs - (30L * 24L * 60L * 60L * 1000L),
                zoneId,
            )
            dailyUsageDao.pruneOlderThan(oldestKeep)

            preferences.updateEngineClockCheckpoint(
                dayKey = dayKey,
                wallClockMs = nowWallMs,
                elapsedMs = nowElapsedMs,
                timeZoneId = zoneId.id,
            )
            lastPersistElapsedMs = nowElapsedMs
        }

        updated
    }

    suspend fun currentPreferences(): StoredPreferences = preferences.preferencesFlow.first()

    suspend fun clearAllLocalData() = withContext(Dispatchers.IO) {
        dailyUsageDao.deleteAll()
        preferences.clearAll()
        _engineState.value = MonitorEngineState(
            isServiceRunning = _engineState.value.isServiceRunning,
            dayKey = DayWindowCalculator.localDayKey(System.currentTimeMillis(), ZoneId.systemDefault()),
            timeZoneId = ZoneId.systemDefault().id,
            millisUntilReset = DayWindowCalculator.millisUntilReset(System.currentTimeMillis(), ZoneId.systemDefault()),
        )
    }

    companion object {
        private const val PERSIST_INTERVAL_MS = 15_000L
    }
}
