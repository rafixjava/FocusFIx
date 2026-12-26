package com.example.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.StoredPreferences
import com.example.data.local.ThemeMode
import com.example.data.repository.FocusRepository
import com.example.domain.InstalledAppInfo
import com.example.domain.MonitorEngineState
import com.example.domain.PermissionHealthState
import com.example.service.FocusMonitorService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class FocusUiState(
    val preferences: StoredPreferences = StoredPreferences(),
    val preferencesLoaded: Boolean = false,
    val permissionHealth: PermissionHealthState = PermissionHealthState(),
    val engineState: MonitorEngineState = MonitorEngineState(),
    val showProtectedApps: Boolean = false,
    val isReplayingOnboarding: Boolean = false,
    val statusBannerMessage: String? = null,
)

class FocusViewModel(
    private val repository: FocusRepository,
) : ViewModel() {

    private val showProtectedApps = MutableStateFlow(false)
    private val isReplayingOnboarding = MutableStateFlow(false)
    private val preferencesLoaded = MutableStateFlow(false)
    private val statusBannerMessage = MutableStateFlow<String?>(null)
    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    private val preferencesState: StateFlow<StoredPreferences> = repository.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = StoredPreferences(),
        )

    init {
        viewModelScope.launch {
            repository.preferencesFlow.collect {
                preferencesLoaded.value = true
            }
        }
        viewModelScope.launch {
            repository.refreshUsageSnapshot(forcePersist = false)
        }
    }

    val uiState: StateFlow<FocusUiState> = combine(
        combine(preferencesState, preferencesLoaded, isReplayingOnboarding) { prefs, loaded, replaying ->
            Triple(prefs, loaded, replaying)
        },
        combine(
            repository.permissionHealth,
            repository.engineState,
            showProtectedApps,
            statusBannerMessage,
        ) { health, engine, showProtected, banner ->
            ExtraUiBundle(health, engine, showProtected, banner)
        },
    ) { (prefs, loaded, replaying), extra ->
        FocusUiState(
            preferences = prefs,
            preferencesLoaded = loaded,
            permissionHealth = extra.health,
            engineState = extra.engine,
            showProtectedApps = extra.showProtected,
            isReplayingOnboarding = replaying,
            statusBannerMessage = extra.banner,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = FocusUiState(
            permissionHealth = repository.permissionHealth.value,
            engineState = repository.engineState.value,
        ),
    )

    fun onAppResumed() {
        val health = repository.refreshPermissionHealth()
        viewModelScope.launch {
            repository.refreshUsageSnapshot(forcePersist = false)
            val prefs = repository.currentPreferences()
            if (prefs.monitoringEnabled && health.hasUsageAccess && !repository.engineState.value.isServiceRunning) {
                // Keep monitoring state consistent when returning to the app after re-granting access.
                repository.setServiceRunning(false)
            }
        }
    }

    fun refreshNow() {
        repository.refreshPermissionHealth()
        viewModelScope.launch {
            repository.refreshUsageSnapshot(forcePersist = true)
        }
    }

    fun toggleShowProtectedApps() {
        showProtectedApps.value = !showProtectedApps.value
    }

    fun cycleThemeMode() {
        viewModelScope.launch {
            val next = when (preferencesState.value.themeMode) {
                ThemeMode.SYSTEM -> ThemeMode.LIGHT
                ThemeMode.LIGHT -> ThemeMode.DARK
                ThemeMode.DARK -> ThemeMode.SYSTEM
            }
            repository.setThemeMode(next)
        }
    }

    fun toggleMonitoring(context: Context) {
        val running = repository.engineState.value.isServiceRunning
        if (running) {
            FocusMonitorService.stop(context.applicationContext)
            viewModelScope.launch {
                repository.setMonitoringEnabled(false)
            }
            statusBannerMessage.value = null
            return
        }

        val health = repository.refreshPermissionHealth()
        if (!health.hasUsageAccess) {
            statusBannerMessage.value = "Grant Usage Access first so FocusLock can detect foreground apps."
            return
        }

        val started = FocusMonitorService.start(context.applicationContext)
        viewModelScope.launch {
            repository.setMonitoringEnabled(started)
            repository.refreshUsageSnapshot(forcePersist = true)
        }
        statusBannerMessage.value = if (started) {
            null
        } else {
            "Android paused background start. Tap Start again while FocusLock is open."
        }
    }

    fun dismissBanner() {
        statusBannerMessage.value = null
    }

    fun completeOnboarding(context: Context, startMonitorIfReady: Boolean = true) {
        viewModelScope.launch {
            repository.setOnboardingCompleted(true)
            isReplayingOnboarding.value = false
            val health = repository.refreshPermissionHealth()
            if (startMonitorIfReady && health.hasUsageAccess) {
                val started = FocusMonitorService.start(context.applicationContext)
                repository.setMonitoringEnabled(started)
            }
            repository.refreshUsageSnapshot(forcePersist = true)
        }
    }

    fun replayOnboarding() {
        isReplayingOnboarding.value = true
    }

    fun openUsageAccessSettings() {
        repository.permissionChecker.openUsageAccessSettings()
    }

    fun openOverlaySettings() {
        repository.permissionChecker.openOverlaySettings()
    }

    fun openNotificationSettings() {
        repository.permissionChecker.openNotificationSettings()
    }

    fun openBatterySettings() {
        repository.permissionChecker.openBatteryOptimizationSettings()
    }

    fun loadInstalledApps() {
        viewModelScope.launch {
            val apps = withContext(Dispatchers.IO) {
                repository.installedAppsProvider.getLaunchableApps()
            }
            _installedApps.value = apps
        }
    }

    fun setDebugTestApp(context: Context, packageName: String, limitMs: Long) {
        viewModelScope.launch {
            repository.setDebugTestRule(packageName, limitMs)
            val health = repository.refreshPermissionHealth()
            if (health.hasUsageAccess && !repository.engineState.value.isServiceRunning) {
                val started = FocusMonitorService.start(context.applicationContext)
                repository.setMonitoringEnabled(started)
            }
        }
    }

    fun clearDebugTestApp() {
        viewModelScope.launch {
            repository.setDebugTestRule(null, 0L)
        }
    }

    fun saveLimit(
        context: Context,
        limitId: Long,
        name: String,
        isGroup: Boolean,
        dailyLimitMs: Long,
        isPaused: Boolean,
        packageNames: List<String>,
        createdAtEpochMs: Long,
        onSaved: () -> Unit,
    ) {
        viewModelScope.launch {
            val id = repository.saveLimit(
                limitId = limitId,
                name = name,
                isGroup = isGroup,
                dailyLimitMs = dailyLimitMs,
                isPaused = isPaused,
                packageNames = packageNames,
                createdAtEpochMs = createdAtEpochMs,
            )
            if (id > 0L && !isPaused) {
                val health = repository.refreshPermissionHealth()
                if (health.hasUsageAccess && !repository.engineState.value.isServiceRunning) {
                    val started = FocusMonitorService.start(context.applicationContext)
                    repository.setMonitoringEnabled(started)
                }
            }
            onSaved()
        }
    }

    fun setLimitPaused(limitId: Long, isPaused: Boolean) {
        viewModelScope.launch {
            repository.setLimitPaused(limitId, isPaused)
        }
    }

    fun deleteLimit(limitId: Long, onDeleted: () -> Unit) {
        viewModelScope.launch {
            repository.deleteLimit(limitId)
            onDeleted()
        }
    }

    fun saveSchedule(
        context: Context,
        scheduleId: Long,
        name: String,
        kind: com.example.domain.ScheduleKind,
        daysOfWeekMask: Int,
        startMinutesOfDay: Int,
        endMinutesOfDay: Int,
        isPaused: Boolean,
        packageNames: List<String>,
        createdAtEpochMs: Long,
        onSaved: () -> Unit,
    ) {
        viewModelScope.launch {
            val id = repository.saveSchedule(
                scheduleId = scheduleId,
                name = name,
                kind = kind,
                daysOfWeekMask = daysOfWeekMask,
                startMinutesOfDay = startMinutesOfDay,
                endMinutesOfDay = endMinutesOfDay,
                isPaused = isPaused,
                packageNames = packageNames,
                createdAtEpochMs = createdAtEpochMs,
            )
            if (id > 0L && !isPaused) {
                val health = repository.refreshPermissionHealth()
                if (health.hasUsageAccess && !repository.engineState.value.isServiceRunning) {
                    val started = FocusMonitorService.start(context.applicationContext)
                    repository.setMonitoringEnabled(started)
                }
            }
            onSaved()
        }
    }

    fun setSchedulePaused(scheduleId: Long, isPaused: Boolean) {
        viewModelScope.launch {
            repository.setSchedulePaused(scheduleId, isPaused)
        }
    }

    fun deleteSchedule(scheduleId: Long, onDeleted: () -> Unit) {
        viewModelScope.launch {
            repository.deleteSchedule(scheduleId)
            onDeleted()
        }
    }

    fun setStrictModeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setStrictModeEnabled(enabled)
        }
    }

    fun recordStrictModeReason(
        actionKind: com.example.domain.StrictActionKind,
        targetName: String,
        reason: String,
    ) {
        viewModelScope.launch {
            repository.recordStrictModeReason(actionKind, targetName, reason)
        }
    }

    private data class ExtraUiBundle(
        val health: PermissionHealthState,
        val engine: MonitorEngineState,
        val showProtected: Boolean,
        val banner: String?,
    )

    class Factory(private val repository: FocusRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(FocusViewModel::class.java)) {
                return FocusViewModel(repository) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
