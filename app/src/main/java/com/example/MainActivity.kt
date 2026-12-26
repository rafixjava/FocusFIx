package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ThemeMode
import com.example.domain.InstalledAppInfo
import com.example.domain.LimitRule
import com.example.domain.ScheduleKind
import com.example.domain.ScheduleRule
import com.example.domain.StrictActionKind
import com.example.domain.StrictModeEngine
import com.example.ui.FocusUiState
import com.example.ui.FocusViewModel
import com.example.ui.components.StrictModeDialog
import com.example.ui.screens.DEBUG_TEST_LIMIT_MS
import com.example.ui.screens.DaylightHomeScreen
import com.example.ui.screens.DebugLimitTestScreen
import com.example.ui.screens.LimitEditorScreen
import com.example.ui.screens.LimitsScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.PermissionHealthScreen
import com.example.ui.screens.ScheduleEditorScreen
import com.example.ui.screens.SchedulesScreen
import com.example.ui.theme.FocusLockTheme

private enum class AppDestination {
    HOME,
    LIMITS,
    LIMIT_EDITOR,
    SCHEDULES,
    SCHEDULE_EDITOR,
    SETTINGS,
    DEBUG_OVERLAY_TEST,
}

private data class PendingStrictChallenge(
    val actionKind: StrictActionKind,
    val targetName: String,
    val onApproved: () -> Unit,
)

class MainActivity : ComponentActivity() {

    private val viewModel: FocusViewModel by viewModels {
        FocusViewModel.Factory((application as FocusLockApplication).container.focusRepository)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (uiState.preferences.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        viewModel.onAppResumed()
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            FocusLockTheme(darkTheme = darkTheme) {
                val context = LocalContext.current

                if (!uiState.preferencesLoaded) {
                    DaylightHomeScreen(
                        uiState = uiState,
                        onToggleMonitoring = {},
                        onRefresh = {},
                        onToggleShowProtected = {},
                        onCycleTheme = viewModel::cycleThemeMode,
                        onOpenSettings = {},
                        onDismissBanner = {},
                        isDarkModeActive = darkTheme,
                    )
                } else if (!uiState.preferences.onboardingCompleted || uiState.isReplayingOnboarding) {
                    OnboardingScreen(
                        permissionHealth = uiState.permissionHealth,
                        onRequestUsageAccess = viewModel::openUsageAccessSettings,
                        onRequestOverlayPermission = viewModel::openOverlaySettings,
                        onNotificationsResult = viewModel::onAppResumed,
                        onFinish = { viewModel.completeOnboarding(context) },
                    )
                } else {
                    FocusAppHost(
                        uiState = uiState,
                        installedApps = installedApps,
                        darkTheme = darkTheme,
                        onToggleMonitoring = { viewModel.toggleMonitoring(context) },
                        onRefresh = viewModel::refreshNow,
                        onToggleShowProtected = viewModel::toggleShowProtectedApps,
                        onCycleTheme = viewModel::cycleThemeMode,
                        onOpenUsageAccess = viewModel::openUsageAccessSettings,
                        onOpenOverlay = viewModel::openOverlaySettings,
                        onOpenNotificationSettings = viewModel::openNotificationSettings,
                        onOpenBatterySettings = viewModel::openBatterySettings,
                        onReplayOnboarding = viewModel::replayOnboarding,
                        onDismissBanner = viewModel::dismissBanner,
                        onLoadInstalledApps = viewModel::loadInstalledApps,
                        onSaveLimit = { id, name, isGroup, limitMs, isPaused, pkgs, created, done ->
                            viewModel.saveLimit(
                                context = context,
                                limitId = id,
                                name = name,
                                isGroup = isGroup,
                                dailyLimitMs = limitMs,
                                isPaused = isPaused,
                                packageNames = pkgs,
                                createdAtEpochMs = created,
                                onSaved = done,
                            )
                        },
                        onToggleLimitPaused = viewModel::setLimitPaused,
                        onDeleteLimit = viewModel::deleteLimit,
                        onSaveSchedule = { id, name, kind, daysMask, startMin, endMin, isPaused, pkgs, created, done ->
                            viewModel.saveSchedule(
                                context = context,
                                scheduleId = id,
                                name = name,
                                kind = kind,
                                daysOfWeekMask = daysMask,
                                startMinutesOfDay = startMin,
                                endMinutesOfDay = endMin,
                                isPaused = isPaused,
                                packageNames = pkgs,
                                createdAtEpochMs = created,
                                onSaved = done,
                            )
                        },
                        onToggleSchedulePaused = viewModel::setSchedulePaused,
                        onDeleteSchedule = viewModel::deleteSchedule,
                        onSetStrictModeEnabled = viewModel::setStrictModeEnabled,
                        onRecordStrictModeReason = viewModel::recordStrictModeReason,
                        onSelectDebugApp = { app ->
                            viewModel.setDebugTestApp(context, app.packageName, DEBUG_TEST_LIMIT_MS)
                        },
                        onClearDebugApp = viewModel::clearDebugTestApp,
                    )
                }
            }
        }
    }
}

@Composable
private fun FocusAppHost(
    uiState: FocusUiState,
    installedApps: List<InstalledAppInfo>,
    darkTheme: Boolean,
    onToggleMonitoring: () -> Unit,
    onRefresh: () -> Unit,
    onToggleShowProtected: () -> Unit,
    onCycleTheme: () -> Unit,
    onOpenUsageAccess: () -> Unit,
    onOpenOverlay: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onReplayOnboarding: () -> Unit,
    onDismissBanner: () -> Unit,
    onLoadInstalledApps: () -> Unit,
    onSaveLimit: (
        limitId: Long,
        name: String,
        isGroup: Boolean,
        dailyLimitMs: Long,
        isPaused: Boolean,
        packageNames: List<String>,
        createdAtEpochMs: Long,
        onDone: () -> Unit,
    ) -> Unit,
    onToggleLimitPaused: (Long, Boolean) -> Unit,
    onDeleteLimit: (Long, () -> Unit) -> Unit,
    onSaveSchedule: (
        scheduleId: Long,
        name: String,
        kind: ScheduleKind,
        daysOfWeekMask: Int,
        startMinutesOfDay: Int,
        endMinutesOfDay: Int,
        isPaused: Boolean,
        packageNames: List<String>,
        createdAtEpochMs: Long,
        onDone: () -> Unit,
    ) -> Unit,
    onToggleSchedulePaused: (Long, Boolean) -> Unit,
    onDeleteSchedule: (Long, () -> Unit) -> Unit,
    onSetStrictModeEnabled: (Boolean) -> Unit,
    onRecordStrictModeReason: (StrictActionKind, String, String) -> Unit,
    onSelectDebugApp: (InstalledAppInfo) -> Unit,
    onClearDebugApp: () -> Unit,
) {
    var destination by rememberSaveable { mutableStateOf(AppDestination.HOME) }
    var editingLimitId by rememberSaveable { mutableStateOf<Long?>(null) }
    var editorReturnTarget by rememberSaveable { mutableStateOf(AppDestination.LIMITS) }
    var editingScheduleId by rememberSaveable { mutableStateOf<Long?>(null) }
    var newScheduleKindName by rememberSaveable { mutableStateOf(ScheduleKind.SLEEP.storageValue) }
    var pendingChallenge by remember { mutableStateOf<PendingStrictChallenge?>(null) }

    val strictModeEnabled = uiState.preferences.strictModeEnabled

    val editingRule: LimitRule? = remember(editingLimitId, uiState.engineState.limitProgresses) {
        val id = editingLimitId ?: return@remember null
        uiState.engineState.limitProgresses.firstOrNull { it.rule.id == id }?.rule
    }
    val editingSchedule: ScheduleRule? = remember(editingScheduleId, uiState.engineState.schedules) {
        val id = editingScheduleId ?: return@remember null
        uiState.engineState.schedules.firstOrNull { it.id == id }
    }
    val availableGroups: List<LimitRule> = remember(uiState.engineState.limitProgresses) {
        uiState.engineState.limitProgresses.map { it.rule }.filter { it.isGroup && it.packageNames.isNotEmpty() }
    }

    pendingChallenge?.let { challenge ->
        StrictModeDialog(
            actionKind = challenge.actionKind,
            targetName = challenge.targetName,
            onConfirm = { reason ->
                onRecordStrictModeReason(challenge.actionKind, challenge.targetName, reason)
                pendingChallenge = null
                challenge.onApproved()
            },
            onDismiss = { pendingChallenge = null },
        )
    }

    when (destination) {
        AppDestination.HOME -> {
            DaylightHomeScreen(
                uiState = uiState,
                onToggleMonitoring = onToggleMonitoring,
                onRefresh = onRefresh,
                onToggleShowProtected = onToggleShowProtected,
                onCycleTheme = onCycleTheme,
                onOpenSettings = { destination = AppDestination.SETTINGS },
                onDismissBanner = onDismissBanner,
                onOpenLimits = { destination = AppDestination.LIMITS },
                onEditLimit = { progress ->
                    editingLimitId = progress.rule.id
                    editorReturnTarget = AppDestination.HOME
                    destination = AppDestination.LIMIT_EDITOR
                },
                onOpenSchedules = { destination = AppDestination.SCHEDULES },
                isDarkModeActive = darkTheme,
            )
        }

        AppDestination.LIMITS -> {
            BackHandler { destination = AppDestination.HOME }
            SecondaryScreenScaffold(
                title = "Limits",
                backContentDescription = "Back to Home",
                onBack = { destination = AppDestination.HOME },
            ) {
                LimitsScreen(
                    limitProgresses = uiState.engineState.limitProgresses,
                    onAddLimit = {
                        editingLimitId = null
                        editorReturnTarget = AppDestination.LIMITS
                        destination = AppDestination.LIMIT_EDITOR
                    },
                    onEditLimit = { progress ->
                        editingLimitId = progress.rule.id
                        editorReturnTarget = AppDestination.LIMITS
                        destination = AppDestination.LIMIT_EDITOR
                    },
                    onTogglePaused = { limitId, pauseNow ->
                        val rule = uiState.engineState.limitProgresses.firstOrNull { it.rule.id == limitId }?.rule
                        if (strictModeEnabled && pauseNow && rule != null && !rule.isPaused) {
                            pendingChallenge = PendingStrictChallenge(
                                actionKind = StrictActionKind.PAUSE_LIMIT,
                                targetName = rule.name,
                                onApproved = { onToggleLimitPaused(limitId, true) },
                            )
                        } else {
                            onToggleLimitPaused(limitId, pauseNow)
                        }
                    },
                )
            }
        }

        AppDestination.LIMIT_EDITOR -> {
            BackHandler { destination = editorReturnTarget }
            LaunchedEffect(Unit) { onLoadInstalledApps() }
            SecondaryScreenScaffold(
                title = if (editingRule == null) "New limit" else "Edit limit",
                backContentDescription = "Cancel editing limit",
                onBack = { destination = editorReturnTarget },
            ) {
                LimitEditorScreen(
                    existingRule = editingRule,
                    installedApps = installedApps,
                    onSave = { id, name, isGroup, limitMs, isPaused, pkgs, created ->
                        val existing = editingRule
                        val challengeKind = if (existing != null) {
                            StrictModeEngine.requiresStrictChallengeForLimitEdit(
                                strictModeEnabled = strictModeEnabled,
                                existing = existing,
                                newDailyLimitMs = limitMs,
                                newIsPaused = isPaused,
                                newPackageNames = pkgs.toSet(),
                            )
                        } else {
                            null
                        }
                        val commitSave = {
                            onSaveLimit(id, name, isGroup, limitMs, isPaused, pkgs, created) {
                                destination = editorReturnTarget
                            }
                        }
                        if (challengeKind != null && existing != null) {
                            pendingChallenge = PendingStrictChallenge(
                                actionKind = challengeKind,
                                targetName = existing.name,
                                onApproved = commitSave,
                            )
                        } else {
                            commitSave()
                        }
                    },
                    onDelete = if (editingRule != null) {
                        { id ->
                            val commitDelete = {
                                onDeleteLimit(id) {
                                    destination = editorReturnTarget
                                }
                            }
                            if (strictModeEnabled) {
                                pendingChallenge = PendingStrictChallenge(
                                    actionKind = StrictActionKind.DELETE_LIMIT,
                                    targetName = editingRule.name,
                                    onApproved = commitDelete,
                                )
                            } else {
                                commitDelete()
                            }
                        }
                    } else {
                        null
                    },
                )
            }
        }

        AppDestination.SCHEDULES -> {
            BackHandler { destination = AppDestination.HOME }
            SecondaryScreenScaffold(
                title = "Schedules",
                backContentDescription = "Back to Home",
                onBack = { destination = AppDestination.HOME },
            ) {
                SchedulesScreen(
                    schedules = uiState.engineState.schedules,
                    activeSchedules = uiState.engineState.activeSchedules,
                    onAddSchedule = { kind ->
                        editingScheduleId = null
                        newScheduleKindName = kind.storageValue
                        destination = AppDestination.SCHEDULE_EDITOR
                    },
                    onEditSchedule = { rule ->
                        editingScheduleId = rule.id
                        newScheduleKindName = rule.kind.storageValue
                        destination = AppDestination.SCHEDULE_EDITOR
                    },
                    onTogglePaused = { rule, pauseNow ->
                        if (strictModeEnabled && pauseNow && !rule.isPaused) {
                            pendingChallenge = PendingStrictChallenge(
                                actionKind = StrictActionKind.PAUSE_SCHEDULE,
                                targetName = rule.name,
                                onApproved = { onToggleSchedulePaused(rule.id, true) },
                            )
                        } else {
                            onToggleSchedulePaused(rule.id, pauseNow)
                        }
                    },
                )
            }
        }

        AppDestination.SCHEDULE_EDITOR -> {
            BackHandler { destination = AppDestination.SCHEDULES }
            LaunchedEffect(Unit) { onLoadInstalledApps() }
            SecondaryScreenScaffold(
                title = if (editingSchedule == null) "New schedule" else "Edit schedule",
                backContentDescription = "Cancel editing schedule",
                onBack = { destination = AppDestination.SCHEDULES },
            ) {
                ScheduleEditorScreen(
                    existingRule = editingSchedule,
                    initialKind = ScheduleKind.fromStorage(newScheduleKindName),
                    installedApps = installedApps,
                    availableGroups = availableGroups,
                    onSave = { id, name, kind, daysMask, startMin, endMin, isPaused, pkgs, created ->
                        val existing = editingSchedule
                        val candidate = ScheduleRule(
                            id = id,
                            name = name,
                            kind = kind,
                            daysOfWeekMask = daysMask,
                            startMinutesOfDay = startMin,
                            endMinutesOfDay = endMin,
                            isPaused = isPaused,
                            packageNames = pkgs.toSet(),
                            createdAtEpochMs = created,
                        )
                        val challengeKind = if (existing != null) {
                            StrictModeEngine.requiresStrictChallengeForScheduleEdit(
                                strictModeEnabled = strictModeEnabled,
                                existing = existing,
                                updated = candidate,
                            )
                        } else {
                            null
                        }
                        val commitSave = {
                            onSaveSchedule(id, name, kind, daysMask, startMin, endMin, isPaused, pkgs, created) {
                                destination = AppDestination.SCHEDULES
                            }
                        }
                        if (challengeKind != null && existing != null) {
                            pendingChallenge = PendingStrictChallenge(
                                actionKind = challengeKind,
                                targetName = existing.name,
                                onApproved = commitSave,
                            )
                        } else {
                            commitSave()
                        }
                    },
                    onDelete = if (editingSchedule != null) {
                        { rule ->
                            val commitDelete = {
                                onDeleteSchedule(rule.id) {
                                    destination = AppDestination.SCHEDULES
                                }
                            }
                            if (strictModeEnabled) {
                                pendingChallenge = PendingStrictChallenge(
                                    actionKind = StrictActionKind.DELETE_SCHEDULE,
                                    targetName = rule.name,
                                    onApproved = commitDelete,
                                )
                            } else {
                                commitDelete()
                            }
                        }
                    } else {
                        null
                    },
                )
            }
        }

        AppDestination.SETTINGS -> {
            BackHandler { destination = AppDestination.HOME }
            SecondaryScreenScaffold(
                title = "Settings",
                backContentDescription = "Back to Home",
                onBack = { destination = AppDestination.HOME },
            ) {
                PermissionHealthScreen(
                    uiState = uiState,
                    onOpenUsageAccess = onOpenUsageAccess,
                    onOpenOverlay = onOpenOverlay,
                    onOpenNotificationSettings = onOpenNotificationSettings,
                    onOpenBatterySettings = onOpenBatterySettings,
                    onRecheck = onRefresh,
                    onReplayOnboarding = onReplayOnboarding,
                    onCycleTheme = onCycleTheme,
                    onToggleStrictMode = { enable ->
                        if (!enable && strictModeEnabled) {
                            pendingChallenge = PendingStrictChallenge(
                                actionKind = StrictActionKind.DISABLE_STRICT_MODE,
                                targetName = "Strict mode",
                                onApproved = { onSetStrictModeEnabled(false) },
                            )
                        } else {
                            onSetStrictModeEnabled(enable)
                        }
                    },
                    onOpenDebugTest = if (BuildConfig.DEBUG) {
                        { destination = AppDestination.DEBUG_OVERLAY_TEST }
                    } else {
                        null
                    },
                )
            }
        }

        AppDestination.DEBUG_OVERLAY_TEST -> {
            BackHandler { destination = AppDestination.SETTINGS }
            LaunchedEffect(Unit) { onLoadInstalledApps() }
            SecondaryScreenScaffold(
                title = "Overlay test",
                backContentDescription = "Back to Settings",
                onBack = { destination = AppDestination.SETTINGS },
            ) {
                DebugLimitTestScreen(
                    uiState = uiState,
                    installedApps = installedApps,
                    onSelectApp = onSelectDebugApp,
                    onClearRule = onClearDebugApp,
                    onOpenSettings = { destination = AppDestination.SETTINGS },
                )
            }
        }
    }
}

@Composable
private fun SecondaryScreenScaffold(
    title: String,
    backContentDescription: String,
    onBack: () -> Unit,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("secondary_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = backContentDescription,
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            Box(modifier = Modifier.weight(1f)) {
                content()
            }
        }
    }
}
