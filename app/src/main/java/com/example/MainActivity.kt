package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.QueryStats
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ThemeMode
import com.example.ui.FocusViewModel
import com.example.ui.screens.MonitorScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.PermissionHealthScreen
import com.example.ui.theme.FocusLockTheme

private enum class FocusTab {
    MONITOR,
    HEALTH,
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
                    // Brief initial frame while DataStore emits the persisted onboarding flag.
                    Box(modifier = Modifier.fillMaxSize())
                } else if (!uiState.preferences.onboardingCompleted || uiState.isReplayingOnboarding) {
                    OnboardingScreen(
                        permissionHealth = uiState.permissionHealth,
                        onRequestUsageAccess = viewModel::openUsageAccessSettings,
                        onRequestOverlayPermission = viewModel::openOverlaySettings,
                        onNotificationsResult = viewModel::onAppResumed,
                        onFinish = { viewModel.completeOnboarding(context) },
                    )
                } else {
                    FocusMainShell(
                        uiState = uiState,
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
                    )
                }
            }
        }
    }
}

@Composable
private fun FocusMainShell(
    uiState: com.example.ui.FocusUiState,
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
) {
    var selectedTab by rememberSaveable { mutableStateOf(FocusTab.MONITOR) }
    val missingCount = uiState.permissionHealth.missingCoreCount

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        NavigationBarItem(
                            selected = selectedTab == FocusTab.MONITOR,
                            onClick = { selectedTab = FocusTab.MONITOR },
                            icon = {
                                Icon(
                                    imageVector = if (selectedTab == FocusTab.MONITOR) {
                                        Icons.Rounded.QueryStats
                                    } else {
                                        Icons.Outlined.QueryStats
                                    },
                                    contentDescription = stringResource(R.string.nav_monitor),
                                )
                            },
                            label = { Text(stringResource(R.string.nav_monitor)) },
                            modifier = Modifier.testTag("nav_monitor"),
                        )
                        NavigationBarItem(
                            selected = selectedTab == FocusTab.HEALTH,
                            onClick = { selectedTab = FocusTab.HEALTH },
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (missingCount > 0) {
                                            Badge { Text(missingCount.toString()) }
                                        }
                                    },
                                ) {
                                    Icon(
                                        imageVector = if (selectedTab == FocusTab.HEALTH) {
                                            Icons.Rounded.HealthAndSafety
                                        } else {
                                            Icons.Outlined.HealthAndSafety
                                        },
                                        contentDescription = stringResource(R.string.nav_health),
                                    )
                                }
                            },
                            label = { Text(stringResource(R.string.nav_health)) },
                            modifier = Modifier.testTag("nav_health"),
                        )
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail {
                        NavigationRailItem(
                            selected = selectedTab == FocusTab.MONITOR,
                            onClick = { selectedTab = FocusTab.MONITOR },
                            icon = {
                                Icon(
                                    imageVector = if (selectedTab == FocusTab.MONITOR) {
                                        Icons.Rounded.QueryStats
                                    } else {
                                        Icons.Outlined.QueryStats
                                    },
                                    contentDescription = stringResource(R.string.nav_monitor),
                                )
                            },
                            label = { Text(stringResource(R.string.nav_monitor)) },
                            modifier = Modifier.testTag("rail_monitor"),
                        )
                        NavigationRailItem(
                            selected = selectedTab == FocusTab.HEALTH,
                            onClick = { selectedTab = FocusTab.HEALTH },
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (missingCount > 0) {
                                            Badge { Text(missingCount.toString()) }
                                        }
                                    },
                                ) {
                                    Icon(
                                        imageVector = if (selectedTab == FocusTab.HEALTH) {
                                            Icons.Rounded.HealthAndSafety
                                        } else {
                                            Icons.Outlined.HealthAndSafety
                                        },
                                        contentDescription = stringResource(R.string.nav_health),
                                    )
                                }
                            },
                            label = { Text(stringResource(R.string.nav_health)) },
                            modifier = Modifier.testTag("rail_health"),
                        )
                    }
                }

                when (selectedTab) {
                    FocusTab.MONITOR -> MonitorScreen(
                        uiState = uiState,
                        onToggleMonitoring = onToggleMonitoring,
                        onRefresh = onRefresh,
                        onToggleShowProtected = onToggleShowProtected,
                        onCycleTheme = onCycleTheme,
                        onOpenPermissions = { selectedTab = FocusTab.HEALTH },
                        onDismissBanner = onDismissBanner,
                    )

                    FocusTab.HEALTH -> PermissionHealthScreen(
                        uiState = uiState,
                        onOpenUsageAccess = onOpenUsageAccess,
                        onOpenOverlay = onOpenOverlay,
                        onOpenNotificationSettings = onOpenNotificationSettings,
                        onOpenBatterySettings = onOpenBatterySettings,
                        onRecheck = onRefresh,
                        onReplayOnboarding = onReplayOnboarding,
                    )
                }
            }
        }
    }
}
