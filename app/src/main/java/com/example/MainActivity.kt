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
import com.example.ui.FocusUiState
import com.example.ui.FocusViewModel
import com.example.ui.screens.DEBUG_TEST_LIMIT_MS
import com.example.ui.screens.DaylightHomeScreen
import com.example.ui.screens.DebugLimitTestScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.PermissionHealthScreen
import com.example.ui.theme.FocusLockTheme

private enum class AppDestination {
    HOME,
    SETTINGS,
    DEBUG_OVERLAY_TEST,
}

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
    onSelectDebugApp: (InstalledAppInfo) -> Unit,
    onClearDebugApp: () -> Unit,
) {
    var destination by rememberSaveable { mutableStateOf(AppDestination.HOME) }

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
                isDarkModeActive = darkTheme,
            )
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
