package com.example.ui.screens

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.DayWindowCalculator
import com.example.domain.InstalledAppInfo
import com.example.ui.FocusUiState
import com.example.ui.components.RealAppIcon
import com.example.ui.theme.DaylightCoral
import com.example.ui.theme.DaylightInk
import com.example.ui.theme.DaylightSun
import com.example.ui.theme.DaylightTimeLabel
import com.example.ui.theme.LocalFocusSemanticColors

const val DEBUG_TEST_LIMIT_MS: Long = 60_000L

/**
 * Debug-build-only screen for verifying the Phase 2 blocking overlay end-to-end
 * by applying a 1-minute daily limit to a single non-protected app.
 */
@Composable
fun DebugLimitTestScreen(
    uiState: FocusUiState,
    installedApps: List<InstalledAppInfo>,
    onSelectApp: (InstalledAppInfo) -> Unit,
    onClearRule: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = LocalFocusSemanticColors.current
    var query by rememberSaveable { mutableStateOf("") }

    val selectedPackage = uiState.preferences.debugTestPackage
    val selectedApp = remember(installedApps, selectedPackage) {
        installedApps.firstOrNull { it.packageName == selectedPackage }
    }
    val selectedUsedMs = remember(uiState.engineState.appUsages, selectedPackage) {
        uiState.engineState.appUsages.firstOrNull { it.packageName == selectedPackage }?.usageTodayMs ?: 0L
    }

    val selectableApps = remember(installedApps, query) {
        val trimmed = query.trim().lowercase()
        installedApps
            .filter { !it.isProtected }
            .filter {
                trimmed.isEmpty() ||
                    it.label.lowercase().contains(trimmed) ||
                    it.packageName.lowercase().contains(trimmed)
            }
    }

    val permissionsMissing = !uiState.permissionHealth.hasUsageAccess ||
        !uiState.permissionHealth.hasOverlayPermission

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
                item(key = "intro") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Overlay test",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "Debug builds only. Pick one app to enforce a 1-minute daily limit and verify the blocking overlay on your phone.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (permissionsMissing) {
                    item(key = "perm_notice") {
                        Surface(
                            color = DaylightCoral.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 8.dp),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = "Grant Usage Access and Display over other apps first so the overlay can trigger.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Button(
                                    onClick = onOpenSettings,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = DaylightCoral,
                                        contentColor = DaylightInk,
                                    ),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("debug_open_settings_button"),
                                ) {
                                    Text("Review permissions")
                                }
                            }
                        }
                    }
                }

                if (selectedPackage != null) {
                    item(key = "active_rule") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                RealAppIcon(
                                    packageName = selectedPackage,
                                    appLabel = selectedApp?.label ?: selectedPackage,
                                    size = 40.dp,
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = selectedApp?.label ?: selectedPackage,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val limitReached = selectedUsedMs >= DEBUG_TEST_LIMIT_MS
                                    Text(
                                        text = "${DayWindowCalculator.formatDuration(selectedUsedMs)} / 1m limit" +
                                            if (limitReached) " · Ready to block" else "",
                                        style = DaylightTimeLabel,
                                        color = if (limitReached) DaylightCoral else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                TextButton(
                                    onClick = onClearRule,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("debug_clear_rule_button"),
                                ) {
                                    Text("Clear")
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (uiState.engineState.isServiceRunning) semantic.healthy else DaylightSun,
                                        ),
                                )
                                Text(
                                    text = if (uiState.engineState.isServiceRunning) {
                                        "Monitoring is on. Open the app to test blocking."
                                    } else {
                                        "Start tracking on Home to enforce this rule."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        HorizontalDivider(
                            color = semantic.divider,
                            thickness = 0.75.dp,
                            modifier = Modifier.padding(horizontal = 24.dp),
                        )
                    }
                }

                item(key = "search_bar") {
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        placeholder = { Text("Search apps") },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp)
                            .testTag("debug_app_search"),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }

                itemsIndexed(
                    items = selectableApps,
                    key = { _, app -> app.packageName },
                ) { index, app ->
                    val isSelected = app.packageName == selectedPackage
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectApp(app) }
                            .padding(horizontal = 24.dp, vertical = 14.dp)
                            .testTag("debug_app_${app.packageName}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        RealAppIcon(
                            packageName = app.packageName,
                            appLabel = app.label,
                            size = 36.dp,
                        )
                        Text(
                            text = app.label,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (isSelected) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = DaylightSun,
                            ) {
                                Text(
                                    text = "1m limit",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = DaylightInk,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                    }
                    if (index < selectableApps.lastIndex) {
                        HorizontalDivider(
                            color = semantic.divider,
                            thickness = 0.75.dp,
                            modifier = Modifier.padding(start = 76.dp, end = 24.dp),
                        )
                    }
                }
            }
        }
    }
}
