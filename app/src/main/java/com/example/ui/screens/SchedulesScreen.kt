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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.ActiveScheduleStatus
import com.example.domain.ScheduleEngine
import com.example.domain.ScheduleKind
import com.example.domain.ScheduleRule
import com.example.ui.theme.DaylightInk
import com.example.ui.theme.DaylightSun
import com.example.ui.theme.DaylightTimeCaption
import com.example.ui.theme.DaylightTimeLabel
import com.example.ui.theme.LocalFocusSemanticColors

@Composable
fun SchedulesScreen(
    schedules: List<ScheduleRule>,
    activeSchedules: List<ActiveScheduleStatus>,
    onAddSchedule: (ScheduleKind) -> Unit,
    onEditSchedule: (ScheduleRule) -> Unit,
    onTogglePaused: (ScheduleRule, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = LocalFocusSemanticColors.current
    val activeById = remember(activeSchedules) {
        activeSchedules.associateBy { it.rule.id }
    }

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
                item(key = "header") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Schedules",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            text = "Pause chosen apps during sleep, study, or custom hours — including windows that cross midnight.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = { onAddSchedule(ScheduleKind.SLEEP) },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = DaylightSun,
                                    contentColor = DaylightInk,
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("schedules_add_sleep"),
                            ) {
                                Text("Sleep", style = MaterialTheme.typography.labelLarge)
                            }
                            OutlinedButton(
                                onClick = { onAddSchedule(ScheduleKind.STUDY) },
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("schedules_add_study"),
                            ) {
                                Text("Study", style = MaterialTheme.typography.labelLarge)
                            }
                            OutlinedButton(
                                onClick = { onAddSchedule(ScheduleKind.CUSTOM) },
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("schedules_add_custom"),
                            ) {
                                Text("Custom", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }

                if (schedules.isEmpty()) {
                    item(key = "empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 32.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "No schedules yet",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = "Start with Sleep, Study, or Custom above. A schedule and a daily limit can both protect the same app.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    itemsIndexed(
                        items = schedules,
                        key = { _, rule -> rule.id },
                    ) { index, rule ->
                        ScheduleListRow(
                            rule = rule,
                            activeStatus = activeById[rule.id],
                            onClick = { onEditSchedule(rule) },
                            onTogglePaused = { paused -> onTogglePaused(rule, paused) },
                        )
                        if (index < schedules.lastIndex) {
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
}

@Composable
private fun ScheduleListRow(
    rule: ScheduleRule,
    activeStatus: ActiveScheduleStatus?,
    onClick: () -> Unit,
    onTogglePaused: (Boolean) -> Unit,
) {
    val semantic = LocalFocusSemanticColors.current
    val isActiveNow = activeStatus != null && !rule.isPaused
    val icon = when (rule.kind) {
        ScheduleKind.SLEEP -> Icons.Outlined.Bedtime
        ScheduleKind.STUDY -> Icons.Outlined.MenuBook
        ScheduleKind.CUSTOM -> Icons.Outlined.Schedule
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 24.dp, end = 16.dp, top = 14.dp, bottom = 14.dp)
            .testTag("schedule_row_${rule.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    if (isActiveNow) semantic.twilight.copy(alpha = 0.16f)
                    else MaterialTheme.colorScheme.surfaceContainer,
                ),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = rule.kind.displayLabel,
                tint = when {
                    rule.isPaused -> semantic.mutedInk
                    isActiveNow -> semantic.twilight
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(20.dp),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (isActiveNow) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(semantic.twilight),
                    )
                }
                Text(
                    text = rule.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (rule.isPaused) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onBackground
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Text(
                text = ScheduleEngine.formatWindow(rule.startMinutesOfDay, rule.endMinutesOfDay) +
                    if (rule.isOvernight) " · Overnight" else "",
                style = DaylightTimeLabel,
                color = when {
                    rule.isPaused -> semantic.mutedInk
                    isActiveNow -> semantic.twilight
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
            )

            val metaLine = buildString {
                if (isActiveNow && activeStatus != null) {
                    append("Active now · Until ${activeStatus.endTimeLabel} · ")
                } else if (rule.isPaused) {
                    append("Paused · ")
                }
                append(ScheduleEngine.formatDaysSummary(rule.daysOfWeekMask))
                append(" · ${rule.packageNames.size} ${if (rule.packageNames.size == 1) "app" else "apps"}")
            }
            Text(
                text = metaLine,
                style = DaylightTimeCaption,
                color = semantic.mutedInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(modifier = Modifier.width(4.dp))

        Switch(
            checked = !rule.isPaused,
            onCheckedChange = { enabled -> onTogglePaused(!enabled) },
            modifier = Modifier.testTag("schedule_toggle_${rule.id}"),
        )
    }
}
