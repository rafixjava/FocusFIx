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
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.InstalledAppInfo
import com.example.domain.LimitRule
import com.example.domain.ScheduleEngine
import com.example.domain.ScheduleKind
import com.example.domain.ScheduleRule
import com.example.ui.components.RealAppIcon
import com.example.ui.theme.DaylightCoral
import com.example.ui.theme.DaylightInk
import com.example.ui.theme.DaylightSun
import com.example.ui.theme.DaylightTimeLabel
import com.example.ui.theme.LocalFocusSemanticColors
import java.time.DayOfWeek

private data class DayToggle(val day: DayOfWeek, val shortLabel: String, val fullLabel: String)

private val OrderedDays = listOf(
    DayToggle(DayOfWeek.MONDAY, "M", "Monday"),
    DayToggle(DayOfWeek.TUESDAY, "T", "Tuesday"),
    DayToggle(DayOfWeek.WEDNESDAY, "W", "Wednesday"),
    DayToggle(DayOfWeek.THURSDAY, "T", "Thursday"),
    DayToggle(DayOfWeek.FRIDAY, "F", "Friday"),
    DayToggle(DayOfWeek.SATURDAY, "S", "Saturday"),
    DayToggle(DayOfWeek.SUNDAY, "S", "Sunday"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduleEditorScreen(
    existingRule: ScheduleRule?,
    initialKind: ScheduleKind,
    installedApps: List<InstalledAppInfo>,
    availableGroups: List<LimitRule>,
    onSave: (
        scheduleId: Long,
        name: String,
        kind: ScheduleKind,
        daysOfWeekMask: Int,
        startMinutesOfDay: Int,
        endMinutesOfDay: Int,
        isPaused: Boolean,
        packageNames: List<String>,
        createdAtEpochMs: Long,
    ) -> Unit,
    onDelete: ((ScheduleRule) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val semantic = LocalFocusSemanticColors.current

    val defaultStart = when (existingRule?.kind ?: initialKind) {
        ScheduleKind.SLEEP -> 22 * 60 + 30
        ScheduleKind.STUDY -> 9 * 60
        ScheduleKind.CUSTOM -> 20 * 60
    }
    val defaultEnd = when (existingRule?.kind ?: initialKind) {
        ScheduleKind.SLEEP -> 7 * 60
        ScheduleKind.STUDY -> 12 * 60
        ScheduleKind.CUSTOM -> 22 * 60
    }
    val defaultDays = when (existingRule?.kind ?: initialKind) {
        ScheduleKind.STUDY -> ScheduleEngine.WEEKDAYS_MASK
        else -> ScheduleEngine.ALL_DAYS_MASK
    }

    var kind by rememberSaveable(existingRule?.id, initialKind) {
        mutableStateOf(existingRule?.kind ?: initialKind)
    }
    var name by rememberSaveable(existingRule?.id, initialKind) {
        mutableStateOf(existingRule?.name ?: initialKind.displayLabel)
    }
    var daysMask by rememberSaveable(existingRule?.id, initialKind) {
        mutableIntStateOf(existingRule?.daysOfWeekMask ?: defaultDays)
    }
    var startMinutes by rememberSaveable(existingRule?.id, initialKind) {
        mutableIntStateOf(existingRule?.startMinutesOfDay ?: defaultStart)
    }
    var endMinutes by rememberSaveable(existingRule?.id, initialKind) {
        mutableIntStateOf(existingRule?.endMinutesOfDay ?: defaultEnd)
    }
    var isPaused by rememberSaveable(existingRule?.id) {
        mutableStateOf(existingRule?.isPaused ?: false)
    }
    var selectedPackages by remember(existingRule?.id) {
        mutableStateOf(existingRule?.packageNames ?: emptySet())
    }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var editingTimeFor by remember { mutableStateOf<String?>(null) }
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

    val isWindowValid = ScheduleEngine.isValidWindow(startMinutes, endMinutes)
    val isOvernight = startMinutes > endMinutes
    val canSave = selectedPackages.isNotEmpty() && daysMask != 0 && isWindowValid

    if (editingTimeFor != null) {
        val isStart = editingTimeFor == "start"
        val current = if (isStart) startMinutes else endMinutes
        val pickerState = rememberTimePickerState(
            initialHour = current / 60,
            initialMinute = current % 60,
            is24Hour = false,
        )
        AlertDialog(
            onDismissRequest = { editingTimeFor = null },
            title = { Text(if (isStart) "Start time" else "End time") },
            text = {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    TimePicker(state = pickerState)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val picked = pickerState.hour * 60 + pickerState.minute
                        if (isStart) startMinutes = picked else endMinutes = picked
                        editingTimeFor = null
                    },
                    modifier = Modifier.height(48.dp),
                ) {
                    Text("Set")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { editingTimeFor = null },
                    modifier = Modifier.height(48.dp),
                ) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showDeleteConfirm && existingRule != null && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete schedule?") },
            text = { Text("FocusLock will stop blocking apps during ${existingRule.name}.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(existingRule)
                    },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("schedule_editor_confirm_delete"),
                ) {
                    Text("Delete", color = DaylightCoral)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirm = false },
                    modifier = Modifier.height(48.dp),
                ) {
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
                    // Schedule kind selector
                    item(key = "kind_selector") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ScheduleKind.entries.forEach { option ->
                                val selected = kind == option
                                if (selected) {
                                    Button(
                                        onClick = {
                                            kind = option
                                            if (existingRule == null && name in ScheduleKind.entries.map { it.displayLabel }) {
                                                name = option.displayLabel
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = DaylightSun,
                                            contentColor = DaylightInk,
                                        ),
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp),
                                    ) {
                                        Text(option.displayLabel, style = MaterialTheme.typography.labelLarge)
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = {
                                            kind = option
                                            if (existingRule == null && name in ScheduleKind.entries.map { it.displayLabel }) {
                                                name = option.displayLabel
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp),
                                    ) {
                                        Text(option.displayLabel, style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }
                        }
                    }

                    // Name input
                    item(key = "name_input") {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            singleLine = true,
                            label = { Text("Schedule name") },
                            placeholder = { Text(kind.displayLabel) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 8.dp)
                                .testTag("schedule_editor_name_input"),
                        )
                    }

                    // Start & End times
                    item(key = "time_window") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Surface(
                                    onClick = { editingTimeFor = "start" },
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("schedule_editor_start_time"),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = "Starts",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            text = ScheduleEngine.formatMinutesOfDay(startMinutes),
                                            style = DaylightTimeLabel,
                                            color = MaterialTheme.colorScheme.onBackground,
                                        )
                                    }
                                }
                                Surface(
                                    onClick = { editingTimeFor = "end" },
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("schedule_editor_end_time"),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = "Ends",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            text = ScheduleEngine.formatMinutesOfDay(endMinutes),
                                            style = DaylightTimeLabel,
                                            color = MaterialTheme.colorScheme.onBackground,
                                        )
                                    }
                                }
                            }
                            Text(
                                text = when {
                                    !isWindowValid -> "Choose different start and end times."
                                    isOvernight -> "Crosses midnight into the next morning."
                                    else -> "Runs during the same day."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (!isWindowValid) DaylightCoral else semantic.mutedInk,
                            )
                        }
                        HorizontalDivider(
                            color = semantic.divider,
                            thickness = 0.75.dp,
                            modifier = Modifier.padding(horizontal = 24.dp),
                        )
                    }

                    // Days of week selector
                    item(key = "days_selector") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Days",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Text(
                                    text = ScheduleEngine.formatDaysSummary(daysMask),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                OrderedDays.forEach { toggle ->
                                    val selected = ScheduleEngine.isDaySelected(daysMask, toggle.day)
                                    Surface(
                                        onClick = { daysMask = ScheduleEngine.toggleDay(daysMask, toggle.day) },
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (selected) {
                                            DaylightSun
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainer
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .semantics {
                                                contentDescription = "${toggle.fullLabel}, ${if (selected) "selected" else "not selected"}"
                                            }
                                            .testTag("schedule_day_${toggle.day.name.lowercase()}"),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = toggle.shortLabel,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (selected) DaylightInk else MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(
                                    onClick = { daysMask = ScheduleEngine.ALL_DAYS_MASK },
                                    modifier = Modifier.height(48.dp),
                                ) { Text("Every day") }
                                TextButton(
                                    onClick = { daysMask = ScheduleEngine.WEEKDAYS_MASK },
                                    modifier = Modifier.height(48.dp),
                                ) { Text("Weekdays") }
                                TextButton(
                                    onClick = { daysMask = ScheduleEngine.WEEKENDS_MASK },
                                    modifier = Modifier.height(48.dp),
                                ) { Text("Weekends") }
                            }
                        }
                        HorizontalDivider(
                            color = semantic.divider,
                            thickness = 0.75.dp,
                            modifier = Modifier.padding(horizontal = 24.dp),
                        )
                    }

                    // Existing schedule active toggle
                    if (existingRule != null) {
                        item(key = "active_toggle") {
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
                                    modifier = Modifier.testTag("schedule_editor_active_switch"),
                                )
                            }
                            HorizontalDivider(
                                color = semantic.divider,
                                thickness = 0.75.dp,
                                modifier = Modifier.padding(horizontal = 24.dp),
                            )
                        }
                    }

                    // Quick fill from existing groups
                    if (availableGroups.isNotEmpty()) {
                        item(key = "groups_quick_add") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "Add apps from a group",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(availableGroups, key = { it.id }) { group ->
                                        OutlinedButton(
                                            onClick = { selectedPackages = selectedPackages + group.packageNames },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.height(48.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Layers,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(group.name, style = MaterialTheme.typography.labelMedium)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Searchable app picker
                    item(key = "app_search") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Choose apps (${selectedPackages.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                if (existingRule != null && onDelete != null) {
                                    TextButton(
                                        onClick = { showDeleteConfirm = true },
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("schedule_editor_delete_button"),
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
                                    .testTag("schedule_editor_app_search"),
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
                                    selectedPackages = if (checked) {
                                        selectedPackages - app.packageName
                                    } else {
                                        selectedPackages + app.packageName
                                    }
                                }
                                .padding(horizontal = 24.dp, vertical = 12.dp)
                                .testTag("schedule_editor_app_${app.packageName}"),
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
                            Checkbox(
                                checked = checked,
                                onCheckedChange = null,
                            )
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
                                onSave(
                                    existingRule?.id ?: 0L,
                                    name.trim().ifBlank { kind.displayLabel },
                                    kind,
                                    daysMask,
                                    startMinutes,
                                    endMinutes,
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
                                .testTag("schedule_editor_save_button"),
                        ) {
                            Text(
                                text = if (existingRule == null) "Save schedule" else "Update schedule",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
        }
    }
}
