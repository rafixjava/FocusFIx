package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.FocusUiState
import com.example.ui.theme.LocalFocusSemanticColors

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
) {
    val health = uiState.permissionHealth
    val engine = uiState.engineState
    val semantic = LocalFocusSemanticColors.current

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        onRecheck()
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "health_header") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.health_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = stringResource(R.string.health_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Summary card
            item(key = "health_summary") {
                val allGood = health.allRequiredReady
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (allGood) {
                            semantic.healthy.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.tertiaryContainer
                        },
                    ),
                    shape = RoundedCornerShape(22.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = if (allGood) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = if (allGood) semantic.healthy else MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(28.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = when {
                                    allGood -> stringResource(R.string.health_all_good_title)
                                    health.missingCoreCount == 1 -> stringResource(R.string.health_attention_title, 1)
                                    else -> stringResource(R.string.health_attention_title_plural, health.missingCoreCount)
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (allGood) {
                                    stringResource(R.string.health_all_good_body)
                                } else {
                                    stringResource(R.string.health_attention_body)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Permission cards
            item(key = "perm_usage") {
                PermissionStatusCard(
                    icon = Icons.Rounded.DataUsage,
                    title = stringResource(R.string.perm_usage_title),
                    description = stringResource(R.string.perm_usage_summary),
                    isHealthy = health.hasUsageAccess,
                    statusLabel = if (health.hasUsageAccess) {
                        stringResource(R.string.health_status_granted)
                    } else {
                        stringResource(R.string.health_status_missing)
                    },
                    actionLabel = stringResource(R.string.perm_usage_action),
                    testTag = "health_fix_usage_button",
                    onAction = onOpenUsageAccess,
                )
            }

            item(key = "perm_overlay") {
                PermissionStatusCard(
                    icon = Icons.Rounded.Layers,
                    title = stringResource(R.string.perm_overlay_title),
                    description = stringResource(R.string.perm_overlay_summary),
                    isHealthy = health.hasOverlayPermission,
                    statusLabel = if (health.hasOverlayPermission) {
                        stringResource(R.string.health_status_granted)
                    } else {
                        stringResource(R.string.health_status_missing)
                    },
                    actionLabel = stringResource(R.string.perm_overlay_action),
                    testTag = "health_fix_overlay_button",
                    onAction = onOpenOverlay,
                )
            }

            item(key = "perm_notif") {
                val isRuntimeRequired = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                PermissionStatusCard(
                    icon = Icons.Rounded.NotificationsActive,
                    title = stringResource(R.string.perm_notif_title),
                    description = if (isRuntimeRequired) {
                        stringResource(R.string.perm_notif_summary)
                    } else {
                        stringResource(R.string.health_notif_not_needed)
                    },
                    isHealthy = health.hasNotificationPermission,
                    statusLabel = if (health.hasNotificationPermission) {
                        stringResource(R.string.health_status_granted)
                    } else {
                        stringResource(R.string.health_status_missing)
                    },
                    actionLabel = stringResource(R.string.perm_notif_action),
                    testTag = "health_fix_notifications_button",
                    onAction = {
                        if (isRuntimeRequired && !health.hasNotificationPermission) {
                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            onOpenNotificationSettings()
                        }
                    },
                )
            }

            item(key = "perm_battery") {
                PermissionStatusCard(
                    icon = Icons.Rounded.BatteryChargingFull,
                    title = stringResource(R.string.perm_battery_title),
                    description = if (health.isBatteryOptimizationIgnored) {
                        stringResource(R.string.perm_battery_tip_unrestricted)
                    } else {
                        stringResource(R.string.perm_battery_tip_optimized)
                    },
                    isHealthy = health.isBatteryOptimizationIgnored,
                    statusLabel = if (health.isBatteryOptimizationIgnored) {
                        stringResource(R.string.health_status_unrestricted)
                    } else {
                        stringResource(R.string.health_status_optimized)
                    },
                    actionLabel = stringResource(R.string.perm_battery_action),
                    testTag = "health_fix_battery_button",
                    onAction = onOpenBatterySettings,
                )
            }

            // Engine diagnostics card
            item(key = "engine_diagnostics") {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = stringResource(R.string.health_diagnostics_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }

                        Text(
                            text = stringResource(
                                R.string.health_service_state,
                                if (engine.isServiceRunning) {
                                    stringResource(R.string.health_state_running)
                                } else {
                                    stringResource(R.string.health_state_stopped)
                                },
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(R.string.health_last_boot_reset, engine.dayKey),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(R.string.health_timezone_label, engine.timeZoneId),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = stringResource(R.string.health_protected_count, engine.protectedCount),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        Surface(
                            shape = RoundedCornerShape(100.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WifiOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = stringResource(R.string.health_privacy_note),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                        }
                    }
                }
            }

            item(key = "health_actions") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalButton(
                        onClick = onRecheck,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("health_recheck_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.health_recheck_action))
                    }

                    OutlinedButton(
                        onClick = onReplayOnboarding,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("health_replay_onboarding_button"),
                    ) {
                        Text(stringResource(R.string.health_rerun_onboarding))
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionStatusCard(
    icon: ImageVector,
    title: String,
    description: String,
    isHealthy: Boolean,
    statusLabel: String,
    actionLabel: String,
    testTag: String,
    onAction: () -> Unit,
) {
    val semantic = LocalFocusSemanticColors.current

    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isHealthy) {
                        semantic.healthy.copy(alpha = 0.14f)
                    } else {
                        MaterialTheme.colorScheme.tertiaryContainer
                    },
                    modifier = Modifier.size(42.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (isHealthy) semantic.healthy else MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isHealthy) semantic.healthy else semantic.warning,
                    )
                }

                Icon(
                    imageVector = if (isHealthy) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                    contentDescription = statusLabel,
                    tint = if (isHealthy) semantic.healthy else semantic.warning,
                    modifier = Modifier.size(22.dp),
                )
            }

            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (isHealthy) {
                OutlinedButton(
                    onClick = onAction,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag(testTag),
                ) {
                    Text(actionLabel)
                }
            } else {
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag(testTag),
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}
