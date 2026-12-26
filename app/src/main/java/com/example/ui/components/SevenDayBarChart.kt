package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.domain.DailyBarPoint
import com.example.domain.DayWindowCalculator
import com.example.ui.theme.DaylightCoral
import com.example.ui.theme.DaylightSun
import com.example.ui.theme.DaylightTimeCaption
import com.example.ui.theme.DaylightTimeLabel
import com.example.ui.theme.LocalFocusSemanticColors

/**
 * Quiet flat 7-day bar chart in the Daylight style.
 * Tapping any day highlights it and displays that day's exact date and total.
 */
@Composable
fun SevenDayBarChart(
    points: List<DailyBarPoint>,
    anyLimitReachedToday: Boolean,
    modifier: Modifier = Modifier,
) {
    if (points.isEmpty()) return

    val semantic = LocalFocusSemanticColors.current
    var selectedDayKey by remember { mutableStateOf<String?>(null) }

    val selectedPoint = remember(points, selectedDayKey) {
        points.firstOrNull { it.dayKey == selectedDayKey }
    }
    val averageMs = remember(points) {
        val nonZeroDays = points.filter { it.totalUsageMs > 0L }
        if (nonZeroDays.isEmpty()) 0L else nonZeroDays.sumOf { it.totalUsageMs } / nonZeroDays.size
    }
    val maxMs = remember(points) {
        points.maxOfOrNull { it.totalUsageMs }?.coerceAtLeast(1L) ?: 1L
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Last 7 days",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )

            Text(
                text = if (selectedPoint != null) {
                    "${selectedPoint.shortDateLabel} · ${DayWindowCalculator.formatDuration(selectedPoint.totalUsageMs)}"
                } else if (averageMs > 0L) {
                    "Avg ${DayWindowCalculator.formatDuration(averageMs)}"
                } else {
                    "No history yet"
                },
                style = DaylightTimeLabel,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Bars anchored cleanly to a hairline baseline
        val maxBarHeight = 84.dp
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(maxBarHeight + 8.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                for (point in points) {
                    val isSelected = point.dayKey == selectedDayKey
                    val barColor = when {
                        point.isToday && anyLimitReachedToday -> DaylightCoral
                        point.isToday -> DaylightSun
                        isSelected -> semantic.twilight
                        point.totalUsageMs <= 0L -> semantic.divider
                        else -> semantic.twilight.copy(alpha = 0.45f)
                    }
                    val fraction = (point.totalUsageMs.toFloat() / maxMs.toFloat())
                    val targetHeight = if (point.totalUsageMs <= 0L) {
                        3.dp
                    } else {
                        (maxBarHeight * fraction).coerceAtLeast(6.dp)
                    }
                    val desc = "${point.shortDateLabel}: ${DayWindowCalculator.formatDuration(point.totalUsageMs)}"

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(maxBarHeight + 8.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                selectedDayKey = if (isSelected) null else point.dayKey
                            }
                            .semantics { contentDescription = desc },
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(18.dp)
                                .height(targetHeight)
                                .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                .background(barColor),
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(semantic.divider),
            )

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                for (point in points) {
                    val isHighlighted = point.isToday || point.dayKey == selectedDayKey
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = point.weekdayLetter,
                            style = DaylightTimeCaption,
                            color = if (isHighlighted) {
                                MaterialTheme.colorScheme.onBackground
                            } else {
                                semantic.mutedInk
                            },
                            modifier = Modifier.padding(vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
}
