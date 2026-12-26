package com.example.data.repository

import android.os.SystemClock
import com.example.BuildConfig
import com.example.data.local.AppLimitWithMembers
import com.example.data.local.DailyUsageDao
import com.example.data.local.DailyUsageEntity
import com.example.data.local.FocusPreferences
import com.example.data.local.LimitDao
import com.example.data.local.ScheduleDao
import com.example.data.local.ScheduleWithMembers
import com.example.data.local.StoredPreferences
import com.example.data.local.StrictModeReasonDao
import com.example.data.local.StrictModeReasonEntity
import com.example.data.local.ThemeMode
import com.example.data.local.WarningEventDao
import com.example.data.local.WarningEventEntity
import com.example.data.system.InstalledAppsProvider
import com.example.data.system.PermissionHealthChecker
import com.example.data.system.UsageStatsCollector
import com.example.domain.AppUsageItem
import com.example.domain.BlockDecision
import com.example.domain.BlockDecisionEngine
import com.example.domain.ClockChangeType
import com.example.domain.DayWindowCalculator
import com.example.domain.LimitEvaluationEngine
import com.example.domain.LimitRule
import com.example.domain.MonitorEngineState
import com.example.domain.PermissionHealthState
import com.example.domain.ScheduleEngine
import com.example.domain.ScheduleKind
import com.example.domain.ScheduleRule
import com.example.domain.StrictActionKind
import com.example.domain.WarningTrigger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.time.ZoneId

class FocusRepository(
    private val dailyUsageDao: DailyUsageDao,
    private val limitDao: LimitDao,
    private val warningEventDao: WarningEventDao,
    private val scheduleDao: ScheduleDao,
    private val strictModeReasonDao: StrictModeReasonDao,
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

    private val _pendingWarnings = MutableStateFlow<List<WarningTrigger>>(emptyList())
    val pendingWarnings: StateFlow<List<WarningTrigger>> = _pendingWarnings.asStateFlow()

    val preferencesFlow: Flow<StoredPreferences> = preferences.preferencesFlow

    val limitsFlow: Flow<List<LimitRule>> = limitDao.observeAllLimitsWithMembers()
        .map { rows -> rows.map { it.toDomainRule() } }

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
        if (!BuildConfig.DEBUG) return
        preferences.setDebugTestRule(packageName, limitMs)
        refreshUsageSnapshot(forcePersist = true)
    }

    suspend fun saveLimit(
        limitId: Long = 0L,
        name: String,
        isGroup: Boolean,
        dailyLimitMs: Long,
        isPaused: Boolean,
        packageNames: List<String>,
        createdAtEpochMs: Long = System.currentTimeMillis(),
    ): Long = withContext(Dispatchers.IO) {
        val policy = installedAppsProvider.getProtectedPolicy()
        val allowedPackages = packageNames
            .asSequence()
            .filter { it.isNotBlank() && !policy.isProtected(it) }
            .distinct()
            .toList()
        if (allowedPackages.isEmpty() || dailyLimitMs <= 0L) {
            return@withContext -1L
        }
        val cleanName = name.trim().ifBlank {
            if (isGroup) "App group" else installedAppsProvider.resolveLabel(allowedPackages.first())
        }
        val savedId = limitDao.saveLimitWithMembers(
            limitId = limitId,
            name = cleanName,
            isGroup = isGroup,
            dailyLimitMs = dailyLimitMs,
            isPaused = isPaused,
            packageNames = allowedPackages,
            createdAtEpochMs = createdAtEpochMs,
        )
        refreshUsageSnapshot(forcePersist = true)
        savedId
    }

    suspend fun setLimitPaused(limitId: Long, isPaused: Boolean) = withContext(Dispatchers.IO) {
        limitDao.setPaused(limitId, isPaused)
        refreshUsageSnapshot(forcePersist = true)
    }

    suspend fun deleteLimit(limitId: Long) = withContext(Dispatchers.IO) {
        limitDao.deleteLimitById(limitId)
        refreshUsageSnapshot(forcePersist = true)
    }

    suspend fun saveSchedule(
        scheduleId: Long = 0L,
        name: String,
        kind: ScheduleKind,
        daysOfWeekMask: Int,
        startMinutesOfDay: Int,
        endMinutesOfDay: Int,
        isPaused: Boolean,
        packageNames: List<String>,
        createdAtEpochMs: Long = System.currentTimeMillis(),
    ): Long = withContext(Dispatchers.IO) {
        val policy = installedAppsProvider.getProtectedPolicy()
        val allowedPackages = packageNames
            .asSequence()
            .filter { it.isNotBlank() && !policy.isProtected(it) }
            .distinct()
            .toList()
        if (allowedPackages.isEmpty() ||
            daysOfWeekMask == 0 ||
            !ScheduleEngine.isValidWindow(startMinutesOfDay, endMinutesOfDay)
        ) {
            return@withContext -1L
        }
        val cleanName = name.trim().ifBlank { kind.displayLabel }
        val savedId = scheduleDao.saveScheduleWithMembers(
            scheduleId = scheduleId,
            name = cleanName,
            kind = kind.storageValue,
            daysOfWeekMask = daysOfWeekMask,
            startMinutesOfDay = startMinutesOfDay,
            endMinutesOfDay = endMinutesOfDay,
            isPaused = isPaused,
            packageNames = allowedPackages,
            createdAtEpochMs = createdAtEpochMs,
        )
        refreshUsageSnapshot(forcePersist = true)
        savedId
    }

    suspend fun setSchedulePaused(scheduleId: Long, isPaused: Boolean) = withContext(Dispatchers.IO) {
        scheduleDao.setPaused(scheduleId, isPaused)
        refreshUsageSnapshot(forcePersist = true)
    }

    suspend fun deleteSchedule(scheduleId: Long) = withContext(Dispatchers.IO) {
        scheduleDao.deleteScheduleById(scheduleId)
        refreshUsageSnapshot(forcePersist = true)
    }

    suspend fun setStrictModeEnabled(enabled: Boolean) {
        preferences.setStrictModeEnabled(enabled)
    }

    suspend fun recordStrictModeReason(
        actionKind: StrictActionKind,
        targetName: String,
        reason: String,
    ) = withContext(Dispatchers.IO) {
        strictModeReasonDao.insert(
            StrictModeReasonEntity(
                actionKind = actionKind.storageValue,
                targetName = targetName,
                reason = reason.trim(),
                createdAtEpochMs = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun markWarningsSent(triggers: List<WarningTrigger>) = withContext(Dispatchers.IO) {
        if (triggers.isEmpty()) return@withContext
        val now = System.currentTimeMillis()
        warningEventDao.markSent(
            triggers.map { trigger ->
                WarningEventEntity(
                    dayKey = trigger.dayKey,
                    limitId = trigger.limitId,
                    threshold = trigger.kind.thresholdKey,
                    sentAtEpochMs = now,
                )
            },
        )
        val sentKeys = triggers.map { it.dedupeKey }.toSet()
        _pendingWarnings.update { current -> current.filterNot { it.dedupeKey in sentKeys } }
    }

    private fun buildActiveRules(
        storedRules: List<LimitRule>,
        prefs: StoredPreferences,
    ): List<LimitRule> {
        if (!BuildConfig.DEBUG) return storedRules
        val debugPkg = prefs.debugTestPackage
        val debugLimit = prefs.debugTestLimitMs
        if (debugPkg.isNullOrBlank() || debugLimit <= 0L) return storedRules
        val debugRule = LimitRule(
            id = DEBUG_RULE_ID,
            name = installedAppsProvider.resolveLabel(debugPkg),
            isGroup = false,
            dailyLimitMs = debugLimit,
            isPaused = false,
            packageNames = setOf(debugPkg),
        )
        return storedRules + debugRule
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

        // Evaluate all Room limits + overlapping group limits (and debug rule ONLY in debug builds).
        val storedRules = limitDao.getAllLimitsWithMembers().map { it.toDomainRule() }
        val allRules = buildActiveRules(storedRules, storedPrefs)
        val usageMap = snapshot?.usageByPackageMs ?: emptyMap()
        val limitProgresses = LimitEvaluationEngine.evaluateLimits(
            rules = allRules,
            usageByPackageMs = usageMap,
            policy = policy,
        )
        val budgetSummary = LimitEvaluationEngine.summarizeBudget(
            // Exclude debug-only rule from sky budget only when real limits exist; otherwise let it drive preview too.
            limitProgresses.filter { it.rule.id != DEBUG_RULE_ID || storedRules.isEmpty() },
        )

        // Evaluate 80% and 1m left warnings once per day per limit (persisted in Room).
        val sentTodayKeys = warningEventDao.getSentForDay(dayKey)
            .map { "${it.dayKey}:${it.limitId}:${it.threshold}" }
            .toSet()
        val warningsToSend = if (health.hasUsageAccess) {
            LimitEvaluationEngine.evaluateWarnings(
                progressList = limitProgresses.filter { it.rule.id != DEBUG_RULE_ID },
                dayKey = dayKey,
                alreadySentKeys = sentTodayKeys,
            )
        } else {
            emptyList()
        }
        _pendingWarnings.value = warningsToSend

        // Build 7-day history from Room, overlaying today's live non-protected total.
        val todayDate = DayWindowCalculator.localDate(nowWallMs, zoneId)
        val sevenDaysAgoKey = todayDate.minusDays(6).toString()
        val storedSevenDays = dailyUsageDao.observeUsageSince(sevenDaysAgoKey).first()
        val totalsByDay = HashMap<String, Long>()
        for (row in storedSevenDays) {
            if (!policy.isProtected(row.packageName) && row.dayKey != dayKey) {
                totalsByDay[row.dayKey] = (totalsByDay[row.dayKey] ?: 0L) + row.usedMs
            }
        }
        val liveTodayNonProtected = items.filter { !it.isProtected }.sumOf { it.usageTodayMs }
        totalsByDay[dayKey] = liveTodayNonProtected
        val sevenDayHistory = LimitEvaluationEngine.buildSevenDayHistory(
            totalsByDayKey = totalsByDay,
            todayEpochMs = nowWallMs,
            zoneId = zoneId,
        )

        val storedSchedules = scheduleDao.getAllSchedulesWithMembers().map { it.toDomainRule() }
        val activeSchedules = ScheduleEngine.evaluateActiveSchedules(
            rules = storedSchedules,
            nowEpochMs = nowWallMs,
            zoneId = zoneId,
            policy = policy,
        )
        val reasonCount = strictModeReasonDao.count()

        val primaryPkg = snapshot?.primaryForegroundPackage
        val primaryLabel = primaryPkg?.let { installedAppsProvider.resolveLabel(it) }
        val millisUntilReset = DayWindowCalculator.millisUntilReset(nowWallMs, zoneId)
        val decision = BlockDecisionEngine.evaluateAll(
            snapshot = snapshot,
            limitProgresses = limitProgresses,
            activeSchedules = activeSchedules,
            policy = policy,
            isScreenInteractive = screenInteractive,
            hasUsageAccess = health.hasUsageAccess,
            hasOverlayPermission = health.hasOverlayPermission,
            millisUntilMidnightReset = millisUntilReset,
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
            totalUsageTodayMs = liveTodayNonProtected,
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
            limitProgresses = limitProgresses.filter { it.rule.id != DEBUG_RULE_ID },
            budgetSummary = budgetSummary,
            sevenDayHistory = sevenDayHistory,
            schedules = storedSchedules,
            activeSchedules = activeSchedules,
            strictModeReasonCount = reasonCount,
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
            val oldestKeep = DayWindowCalculator.localDayKey(
                nowWallMs - (30L * 24L * 60L * 60L * 1000L),
                zoneId,
            )
            dailyUsageDao.pruneOlderThan(oldestKeep)
            warningEventDao.pruneOlderThan(sevenDaysAgoKey)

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
        scheduleDao.deleteAllSchedules()
        strictModeReasonDao.deleteAll()
        limitDao.deleteAllLimits()
        warningEventDao.deleteAll()
        dailyUsageDao.deleteAll()
        preferences.clearAll()
        _pendingWarnings.value = emptyList()
        _blockDecision.value = BlockDecision.Allow()
        _engineState.value = MonitorEngineState(
            isServiceRunning = _engineState.value.isServiceRunning,
            dayKey = DayWindowCalculator.localDayKey(System.currentTimeMillis(), ZoneId.systemDefault()),
            timeZoneId = ZoneId.systemDefault().id,
            millisUntilReset = DayWindowCalculator.millisUntilReset(System.currentTimeMillis(), ZoneId.systemDefault()),
        )
    }

    private fun ScheduleWithMembers.toDomainRule(): ScheduleRule = ScheduleRule(
        id = schedule.id,
        name = schedule.name,
        kind = ScheduleKind.fromStorage(schedule.kind),
        daysOfWeekMask = schedule.daysOfWeekMask,
        startMinutesOfDay = schedule.startMinutesOfDay,
        endMinutesOfDay = schedule.endMinutesOfDay,
        isPaused = schedule.isPaused,
        packageNames = members.map { it.packageName }.toSet(),
        createdAtEpochMs = schedule.createdAtEpochMs,
    )

    private fun AppLimitWithMembers.toDomainRule(): LimitRule = LimitRule(
        id = limit.id,
        name = limit.name,
        isGroup = limit.isGroup,
        dailyLimitMs = limit.dailyLimitMs,
        isPaused = limit.isPaused,
        packageNames = members.map { it.packageName }.toSet(),
        createdAtEpochMs = limit.createdAtEpochMs,
    )

    companion object {
        private const val PERSIST_INTERVAL_MS = 15_000L
        private const val DEBUG_RULE_ID = -999L
    }
}
