package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.local.ThemeMode
import com.example.domain.MonitorEngineState
import com.example.domain.PermissionHealthState
import com.example.ui.FocusUiState
import com.example.ui.theme.DaylightCoral
import com.example.ui.theme.DaylightInk
import com.example.ui.theme.DaylightSun
import com.example.ui.theme.FocusLockTheme
import com.example.ui.theme.LocalFocusSemanticColors

/**
 * Daylight Settings & Permissions screen:
 * Quiet flat rows separated by hairlines (matching Home), no cards around rows,
 * clear permission statuses, battery guidance, appearance toggle, and privacy note.
 */
@Composable
fun PermissionHealthScreen(
    uiState: FocusUiState,
    onOpenUsageAccess: () -> Unit,
    onOpenOverlay: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onRecheck: () -> Unit,
    onReplayOnboarding: () -> Unit,
    modifier: Modifier = Modifier,
    onCycleTheme: (() -> Unit)? = null,
    onToggleStrictMode: ((Boolean) -> Unit)? = null,
    onOpenDebugTest: (() -> Unit)? = null,
) {
    val health = uiState.permissionHealth
    val engine = uiState.engineState
    val semantic = LocalFocusSemanticColors.current

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        onRecheck()
    }

    val isRuntimeNotifRequired = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp),
                contentPadding = PaddingValues(bottom = 40.dp),
            ) {
                // Quiet overall status header
                item(key = "summary_header") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val allReady = health.allRequiredReady
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(if (allReady) semantic.healthy else DaylightCoral),
                            )
                            Text(
                                text = when {
                                    allReady -> "All permissions ready"
                                    health.missingCoreCount == 1 -> "1 permission needs attention"
                                    else -> "${health.missingCoreCount} permissions need attention"
                                },
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.semantics { heading() },
                            )
                        }
                        Text(
                            text = "Every check runs locally on this phone. No account, no cloud, no internet access.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                // Permissions section
                item(key = "section_permissions") {
                    SectionLabel("Permissions")
                }

                item(key = "row_usage") {
                    FlatPermissionRow(
                        title = "Usage Access",
                        description = "Reads which app is open and counts today's screen time.",
                        statusText = if (health.hasUsageAccess) "Allowed" else "Off",
                        isHealthy = health.hasUsageAccess,
                        actionLabel = if (health.hasUsageAccess) "Manage" else "Allow",
                        testTag = "health_fix_usage_button",
                        onAction = onOpenUsageAccess,
                    )
                    Hairline()
                }

                item(key = "row_overlay") {
                    FlatPermissionRow(
                        title = "Display over other apps",
                        description = "Shows the pause screen when a daily limit is reached.",
                        statusText = if (health.hasOverlayPermission) "Allowed" else "Off",
                        isHealthy = health.hasOverlayPermission,
                        actionLabel = if (health.hasOverlayPermission) "Manage" else "Allow",
                        testTag = "health_fix_overlay_button",
                        onAction = onOpenOverlay,
                    )
                    Hairline()
                }

                item(key = "row_notifications") {
                    FlatPermissionRow(
                        title = "Notifications",
                        description = if (isRuntimeNotifRequired) {
                            "Shows a quiet tracking note and gentle limit reminders."
                        } else {
                            "Enabled automatically on this Android version."
                        },
                        statusText = if (health.hasNotificationPermission) "Allowed" else "Off",
                        isHealthy = health.hasNotificationPermission,
                        actionLabel = if (health.hasNotificationPermission) "Manage" else "Allow",
                        testTag = "health_fix_notifications_button",
                        onAction = {
                            if (isRuntimeNotifRequired && !health.hasNotificationPermission) {
                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                onOpenNotificationSettings()
                            }
                        },
                    )
                    Hairline()
                }

                item(key = "row_battery") {
                    FlatPermissionRow(
                        title = "Battery optimization",
                        description = if (health.isBatteryOptimizationIgnored) {
                            "Unrestricted so tracking stays steady while the screen is on."
                        } else {
                            "Optimized. Some phones pause tracking early unless set to Unrestricted."
                        },
                        statusText = if (health.isBatteryOptimizationIgnored) "Unrestricted" else "Optimized",
                        isHealthy = health.isBatteryOptimizationIgnored,
                        actionLabel = "Open",
                        testTag = "health_fix_battery_button",
                        isWarningTone = !health.isBatteryOptimizationIgnored,
                        onAction = onOpenBatterySettings,
                    )
                }

                // Preferences section
                item(key = "section_preferences") {
                    Spacer(modifier = Modifier.height(24.dp))
                    SectionLabel("Preferences")
                }

                if (onToggleStrictMode != null) {
                    item(key = "row_strict_mode") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 24.dp, end = 16.dp, top = 14.dp, bottom = 14.dp)
                                .testTag("settings_strict_mode_row"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = "Strict mode",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                val detail = buildString {
                                    append("60-second wait and a short reason before raising, pausing, or deleting limits or schedules.")
                                    if (engine.strictModeReasonCount > 0) {
                                        append(" ${engine.strictModeReasonCount} saved on this phone.")
                                    }
                                }
                                Text(
                                    text = detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = uiState.preferences.strictModeEnabled,
                                onCheckedChange = onToggleStrictMode,
                                modifier = Modifier.testTag("settings_strict_mode_switch"),
                            )
                        }
                        Hairline()
                    }
                }

                if (onCycleTheme != null) {
                    item(key = "row_theme") {
                        val themeLabel = when (uiState.preferences.themeMode) {
                            ThemeMode.SYSTEM -> "System"
                            ThemeMode.LIGHT -> "Dawn (Light)"
                            ThemeMode.DARK -> "Night (Dark)"
                        }
                        FlatNavigationRow(
                            title = "Appearance",
                            subtitle = themeLabel,
                            testTag = "settings_theme_row",
                            onClick = onCycleTheme,
                        )
                        Hairline()
                    }
                }

                item(key = "row_recheck") {
                    FlatNavigationRow(
                        title = "Re-check permissions",
                        subtitle = "Refresh statuses now",
                        testTag = "health_recheck_button",
                        onClick = onRecheck,
                    )
                    Hairline()
                }

                item(key = "row_onboarding") {
                    FlatNavigationRow(
                        title = "Review permission guide",
                        subtitle = "Step through Usage Access, overlay, and notifications",
                        testTag = "health_replay_onboarding_button",
                        onClick = onReplayOnboarding,
                    )
                }

                if (BuildConfig.DEBUG && onOpenDebugTest != null) {
                    item(key = "row_debug_test") {
                        Hairline()
                        val activePkg = uiState.preferences.debugTestPackage
                        FlatNavigationRow(
                            title = "Overlay test (debug)",
                            subtitle = if (activePkg != null) {
                                "1m limit active · $activePkg"
                            } else {
                                "Pick one app to test the blocking overlay"
                            },
                            testTag = "settings_debug_test_row",
                            onClick = onOpenDebugTest,
                        )
                    }
                }

                // Quiet local status summary (plain language, no developer wording)
                item(key = "about_footer") {
                    Spacer(modifier = Modifier.height(32.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "On this phone",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        val trackingLine = if (engine.isServiceRunning) "Tracking is on" else "Tracking is paused"
                        Text(
                            text = "$trackingLine · Time zone: ${engine.timeZoneId.ifBlank { "Local" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "${engine.protectedCount} essential apps protected (Phone, Messages, Settings, launcher, emergency, FocusLock).",
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.mutedInk,
                        )
                        Text(
                            text = "You can always revoke permissions in Android Settings or uninstall FocusLock.",
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.mutedInk,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .padding(horizontal = 24.dp, vertical = 8.dp)
            .semantics { heading() },
    )
}

@Composable
private fun Hairline() {
    HorizontalDivider(
        color = LocalFocusSemanticColors.current.divider,
        thickness = 0.75.dp,
        modifier = Modifier.padding(horizontal = 24.dp),
    )
}

@Composable
private fun FlatPermissionRow(
    title: String,
    description: String,
    statusText: String,
    isHealthy: Boolean,
    actionLabel: String,
    testTag: String,
    onAction: () -> Unit,
    isWarningTone: Boolean = !isHealthy,
) {
    val semantic = LocalFocusSemanticColors.current
    val indicatorColor = when {
        isHealthy -> semantic.healthy
        isWarningTone -> DaylightCoral
        else -> DaylightSun
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(indicatorColor)
                        .semantics { contentDescription = statusText },
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = statusText,
                style = MaterialTheme.typography.labelMedium,
                color = if (isHealthy) semantic.healthy else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (isHealthy) {
            TextButton(
                onClick = onAction,
                modifier = Modifier
                    .height(48.dp)
                    .testTag(testTag),
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            Button(
                onClick = onAction,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isWarningTone) DaylightCoral else DaylightSun,
                    contentColor = DaylightInk,
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag(testTag),
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun FlatNavigationRow(
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 16.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = LocalFocusSemanticColors.current.mutedInk,
        )
    }
}

// ---------- Compose Previews ----------

@Preview(name = "Settings · Light (Attention)", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun SettingsLightPreview() {
    FocusLockTheme(darkTheme = false) {
        PermissionHealthScreen(
            uiState = FocusUiState(
                preferencesLoaded = true,
                permissionHealth = PermissionHealthState(
                    hasUsageAccess = true,
                    hasOverlayPermission = false,
                    hasNotificationPermission = true,
                    isBatteryOptimizationIgnored = false,
                    requiresNotificationRuntimePermission = true,
                ),
                engineState = MonitorEngineState(
                    isServiceRunning = true,
                    timeZoneId = "America/New_York",
                    protectedCount = 21,
                ),
            ),
            onOpenUsageAccess = {},
            onOpenOverlay = {},
            onOpenNotificationSettings = {},
            onOpenBatterySettings = {},
            onRecheck = {},
            onReplayOnboarding = {},
            onCycleTheme = {},
        )
    }
}

@Preview(name = "Settings · Dark (Ready)", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun SettingsDarkReadyPreview() {
    FocusLockTheme(darkTheme = true) {
        PermissionHealthScreen(
            uiState = FocusUiState(
                preferencesLoaded = true,
                permissionHealth = PermissionHealthState(
                    hasUsageAccess = true,
                    hasOverlayPermission = true,
                    hasNotificationPermission = true,
                    isBatteryOptimizationIgnored = true,
                    requiresNotificationRuntimePermission = true,
                ),
                engineState = MonitorEngineState(
                    isServiceRunning = true,
                    timeZoneId = "UTC",
                    protectedCount = 19,
                ),
            ),
            onOpenUsageAccess = {},
            onOpenOverlay = {},
            onOpenNotificationSettings = {},
            onOpenBatterySettings = {},
            onRecheck = {},
            onReplayOnboarding = {},
            onCycleTheme = {},
        )
    }
}
