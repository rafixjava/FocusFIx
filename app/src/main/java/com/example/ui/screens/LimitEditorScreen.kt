package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.DayWindowCalculator
import com.example.domain.InstalledAppInfo
import com.example.domain.LimitRule
import com.example.ui.components.RealAppIcon
import com.example.ui.theme.DaylightCoral
import com.example.ui.theme.DaylightHeroNumber
import com.example.ui.theme.DaylightInk
import com.example.ui.theme.DaylightSun
import com.example.ui.theme.LocalFocusSemanticColors

private val PresetMinutes = listOf(5L, 15L, 30L, 45L, 60L, 120L)

@Composable
fun LimitEditorScreen(
    existingRule: LimitRule?,
    installedApps: List<InstalledAppInfo>,
    onSave: (
        limitId: Long,
        name: String,
        isGroup: Boolean,
        dailyLimitMs: Long,
        isPaused: Boolean,
        packageNames: List<String>,
        createdAtEpochMs: Long,
    ) -> Unit,
    onDelete: ((Long) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val semantic = LocalFocusSemanticColors.current
    var isGroup by rememberSaveable(existingRule?.id) {
        mutableStateOf(existingRule?.isGroup ?: false)
    }
    var groupName by rememberSaveable(existingRule?.id) {
        mutableStateOf(if (existingRule?.isGroup == true) existingRule.name else "")
    }
    var dailyLimitMs by rememberSaveable(existingRule?.id) {
        mutableLongStateOf(existingRule?.dailyLimitMs ?: 30L * 60_000L)
    }
    var isPaused by rememberSaveable(existingRule?.id) {
        mutableStateOf(existingRule?.isPaused ?: false)
    }
    var selectedPackages by remember(existingRule?.id) {
        mutableStateOf(existingRule?.packageNames ?: emptySet())
    }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val selectableApps = remember(installedApps, searchQuery) {
        val trimmed = searchQuery.trim().lowercase()
        installedApps
            .filter { !it.isProtected }
            .filter {
                trimmed.isEmpty() ||
                    it.label.lowercase().contains(trimmed) ||
                    it.packageName.lowercase().contains(trimmed)
            }
    }

    val canSave = selectedPackages.isNotEmpty() &&
        dailyLimitMs >= 60_000L &&
        (!isGroup || groupName.trim().isNotBlank())

    if (showDeleteConfirm && existingRule != null && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete limit?") },
            text = { Text("FocusLock will stop limiting ${existingRule.name}. Past usage history stays untouched.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(existingRule.id)
                    },
                    modifier = Modifier.testTag("editor_confirm_delete"),
                ) {
                    Text("Delete", color = DaylightCoral)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp),
            ) {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    // Mode selector: Single app vs Group
                    item(key = "mode_toggle") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ModeOptionButton(
                                label = "Single app",
                                selected = !isGroup,
                                testTag = "editor_mode_single",
                                onClick = {
                                    isGroup = false
                                    if (selectedPackages.size > 1) {
                                        selectedPackages = setOf(selectedPackages.first())
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                            ModeOptionButton(
                                label = "App group",
                                selected = isGroup,
                                testTag = "editor_mode_group",
                                onClick = { isGroup = true },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    // Group name field when in group mode
                    if (isGroup) {
                        item(key = "group_name") {
                            OutlinedTextField(
                                value = groupName,
                                onValueChange = { groupName = it },
                                singleLine = true,
                                label = { Text("Group name") },
                                placeholder = { Text("e.g., Social or Video") },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 8.dp)
                                    .testTag("editor_group_name_input"),
                            )
                        }
                    }

                    // Duration stepper + presets (single large number on screen)
                    item(key = "duration_picker") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Text(
                                text = "Daily limit",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(24.dp),
                            ) {
                                IconButton(
                                    onClick = {
                                        val step = if (dailyLimitMs <= 5L * 60_000L) 60_000L else 5L * 60_000L
                                        dailyLimitMs = (dailyLimitMs - step).coerceAtLeast(60_000L)
                                    },
                                    modifier = Modifier.testTag("editor_minus_time"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Remove,
                                        contentDescription = "Decrease limit",
                                    )
                                }

                                Text(
                                    text = DayWindowCalculator.formatDuration(dailyLimitMs),
                                    style = DaylightHeroNumber,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )

                                IconButton(
                                    onClick = {
                                        val step = if (dailyLimitMs < 5L * 60_000L) 60_000L else 5L * 60_000L
                                        dailyLimitMs = (dailyLimitMs + step).coerceAtMost(12L * 60L * 60_000L)
                                    },
                                    modifier = Modifier.testTag("editor_plus_time"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = "Increase limit",
                                    )
                                }
                            }

                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(PresetMinutes) { minutes ->
                                    val presetMs = minutes * 60_000L
                                    val selected = dailyLimitMs == presetMs
                                    val label = if (minutes >= 60L) "${minutes / 60L}h" else "${minutes}m"
                                    Surface(
                                        onClick = { dailyLimitMs = presetMs },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (selected) {
                                            DaylightSun
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainer
                                        },
                                        modifier = Modifier.height(48.dp),
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 16.dp),
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (selected) {
                                                    DaylightInk
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        HorizontalDivider(
                            color = semantic.divider,
                            thickness = 0.75.dp,
                            modifier = Modifier.padding(horizontal = 24.dp),
                        )
                    }

                    // Existing rule pause & delete controls
                    if (existingRule != null) {
                        item(key = "edit_controls") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = if (isPaused) "Paused" else "Active",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Switch(
                                    checked = !isPaused,
                                    onCheckedChange = { enabled -> isPaused = !enabled },
                                    modifier = Modifier.testTag("editor_active_switch"),
                                )
                            }
                            HorizontalDivider(
                                color = semantic.divider,
                                thickness = 0.75.dp,
                                modifier = Modifier.padding(horizontal = 24.dp),
                            )
                        }
                    }

                    // Searchable app picker
                    item(key = "app_search") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = if (isGroup) "Choose apps (${selectedPackages.size})" else "Choose app",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                if (existingRule != null && onDelete != null) {
                                    TextButton(
                                        onClick = { showDeleteConfirm = true },
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("editor_delete_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = null,
                                            tint = DaylightCoral,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Delete", color = DaylightCoral)
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                singleLine = true,
                                placeholder = { Text("Search apps") },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("editor_app_search"),
                            )
                            Text(
                                text = "Phone, Messages, Settings, launcher, and emergency apps are protected and never listed.",
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.mutedInk,
                            )
                        }
                    }

                    itemsIndexed(
                        items = selectableApps,
                        key = { _, app -> app.packageName },
                    ) { index, app ->
                        val checked = app.packageName in selectedPackages
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedPackages = if (isGroup) {
                                        if (checked) selectedPackages - app.packageName
                                        else selectedPackages + app.packageName
                                    } else {
                                        setOf(app.packageName)
                                    }
                                }
                                .padding(horizontal = 24.dp, vertical = 12.dp)
                                .testTag("editor_app_${app.packageName}"),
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
                            if (isGroup) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = null,
                                )
                            } else if (checked) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected",
                                    tint = semantic.twilight,
                                )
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

                // Bottom Save action
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    tonalElevation = 0.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        HorizontalDivider(color = semantic.divider, thickness = 0.75.dp)
                        Button(
                            onClick = {
                                val resolvedName = if (isGroup) {
                                    groupName.trim()
                                } else {
                                    val pkg = selectedPackages.first()
                                    installedApps.firstOrNull { it.packageName == pkg }?.label ?: pkg
                                }
                                onSave(
                                    existingRule?.id ?: 0L,
                                    resolvedName,
                                    isGroup,
                                    dailyLimitMs,
                                    isPaused,
                                    selectedPackages.toList(),
                                    existingRule?.createdAtEpochMs ?: System.currentTimeMillis(),
                                )
                            },
                            enabled = canSave,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = DaylightSun,
                                contentColor = DaylightInk,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 16.dp)
                                .height(52.dp)
                                .testTag("editor_save_button"),
                        ) {
                            Text(
                                text = if (existingRule == null) "Save limit" else "Update limit",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeOptionButton(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (selected) {
        Button(
            onClick = onClick,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = DaylightSun,
                contentColor = DaylightInk,
            ),
            modifier = modifier
                .height(48.dp)
                .testTag(testTag),
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    } else {
        OutlinedButton(
            onClick = onClick,
            shape = RoundedCornerShape(12.dp),
            modifier = modifier
                .height(48.dp)
                .testTag(testTag),
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}
