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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.DayWindowCalculator
import com.example.domain.LimitProgress
import com.example.ui.components.RealAppIcon
import com.example.ui.theme.DaylightCoral
import com.example.ui.theme.DaylightInk
import com.example.ui.theme.DaylightSun
import com.example.ui.theme.DaylightTimeLabel
import com.example.ui.theme.LocalFocusSemanticColors

@Composable
fun LimitsScreen(
    limitProgresses: List<LimitProgress>,
    onAddLimit: () -> Unit,
    onEditLimit: (LimitProgress) -> Unit,
    onTogglePaused: (limitId: Long, isPaused: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = LocalFocusSemanticColors.current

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
                            text = "Daily limits",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            text = "Set a daily cap for one app or group several together. If an app is in multiple limits, it pauses when any one runs out.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = onAddLimit,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = DaylightSun,
                                contentColor = DaylightInk,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("limits_add_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "New limit",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }

                if (limitProgresses.isEmpty()) {
                    item(key = "empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 32.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "No limits yet",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = "Tap New limit to cap an app or a group like Social or Video. Phone, Messages, Settings, and emergency apps are always protected.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    itemsIndexed(
                        items = limitProgresses,
                        key = { _, progress -> progress.rule.id },
                    ) { index, progress ->
                        LimitListRow(
                            progress = progress,
                            onClick = { onEditLimit(progress) },
                            onTogglePaused = { paused -> onTogglePaused(progress.rule.id, paused) },
                        )
                        if (index < limitProgresses.lastIndex) {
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
private fun LimitListRow(
    progress: LimitProgress,
    onClick: () -> Unit,
    onTogglePaused: (Boolean) -> Unit,
) {
    val semantic = LocalFocusSemanticColors.current
    val rule = progress.rule

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 24.dp, end = 16.dp, top = 14.dp, bottom = 14.dp)
            .testTag("limit_row_${rule.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (rule.isGroup) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Layers,
                    contentDescription = "App group",
                    tint = if (rule.isPaused) semantic.mutedInk else semantic.twilight,
                    modifier = Modifier.size(20.dp),
                )
            }
        } else {
            val singlePkg = rule.packageNames.firstOrNull().orEmpty()
            RealAppIcon(
                packageName = singlePkg,
                appLabel = rule.name,
                size = 36.dp,
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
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
                    modifier = Modifier.weight(1f),
                )
            }

            val metaText = buildString {
                if (rule.isPaused) {
                    append("Paused · ")
                }
                append(DayWindowCalculator.formatDuration(progress.usedMs))
                append(" / ")
                append(DayWindowCalculator.formatDuration(rule.dailyLimitMs))
                if (rule.isGroup) {
                    append(" · ${rule.packageNames.size} apps")
                }
            }
            Text(
                text = metaText,
                style = DaylightTimeLabel,
                color = when {
                    rule.isPaused -> semantic.mutedInk
                    progress.isReached -> DaylightCoral
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(100.dp))
                    .background(semantic.divider),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress.fractionUsed.coerceIn(0f, 1f))
                        .height(3.dp)
                        .clip(RoundedCornerShape(100.dp))
                        .background(
                            when {
                                rule.isPaused -> semantic.mutedInk.copy(alpha = 0.4f)
                                progress.isReached -> DaylightCoral
                                progress.fractionUsed >= 0.8f -> DaylightSun
                                else -> semantic.twilight
                            },
                        ),
                )
            }
        }

        Switch(
            checked = !rule.isPaused,
            onCheckedChange = { enabled -> onTogglePaused(!enabled) },
            modifier = Modifier.testTag("limit_toggle_${rule.id}"),
        )
    }
}
