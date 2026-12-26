package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.domain.AppUsageItem
import com.example.domain.BudgetSummary
import com.example.domain.DailyBarPoint
import com.example.domain.DayWindowCalculator
import com.example.domain.LimitProgress
import com.example.domain.LimitRule
import com.example.domain.MonitorEngineState
import com.example.domain.PermissionHealthState
import com.example.ui.FocusUiState
import com.example.ui.components.DaylightSkyCanvas
import com.example.ui.components.RealAppIcon
import com.example.ui.components.SevenDayBarChart
import com.example.ui.components.isSkyBrightForDarkInk
import com.example.ui.theme.DaylightCoral
import com.example.ui.theme.DaylightHeroNumber
import com.example.ui.theme.DaylightInk
import com.example.ui.theme.DaylightSun
import com.example.ui.theme.DaylightTimeCaption
import com.example.ui.theme.DaylightTimeLabel
import com.example.ui.theme.FocusLockTheme
import com.example.ui.theme.LocalFocusSemanticColors

private const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L

enum class HomeScreenStatus {
    LOADING,
    PERMISSION_MISSING,
    EMPTY,
    CONTENT,
}

/**
 * Daylight Home dashboard:
 * - Signature Canvas sky driven by real daily budget used (sun sinks toward horizon,
 *   night falls when a limit runs out). Falls back to time elapsed in the day when no
 *   active limits exist so it never implies a fake budget.
 * - One very large hero number (today's total screen time), plus time remaining.
 * - Quiet 7-day bar chart and active limits snapshot.
 * - Flat cardless app list with real icons and thin usage bars.
 */
@Composable
fun DaylightHomeScreen(
    uiState: FocusUiState,
    onToggleMonitoring: () -> Unit,
    onRefresh: () -> Unit,
    onToggleShowProtected: () -> Unit,
    onCycleTheme: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismissBanner: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenLimits: (() -> Unit)? = null,
    onEditLimit: ((LimitProgress) -> Unit)? = null,
    onOpenSchedules: (() -> Unit)? = null,
    isDarkModeActive: Boolean = false,
    forceStatusOverride: HomeScreenStatus? = null,
    skyProgressOverride: Float? = null,
) {
    val engine = uiState.engineState
    val health = uiState.permissionHealth
    val budget = engine.budgetSummary
    val semantic = LocalFocusSemanticColors.current

    val displayedApps = remember(engine.appUsages, uiState.showProtectedApps) {
        if (uiState.showProtectedApps) {
            engine.appUsages
        } else {
            engine.appUsages.filter { !it.isProtected }
        }
    }

    val status = forceStatusOverride ?: when {
        !uiState.preferencesLoaded -> HomeScreenStatus.LOADING
        !health.hasUsageAccess -> HomeScreenStatus.PERMISSION_MISSING
        displayedApps.isEmpty() -> HomeScreenStatus.EMPTY
        else -> HomeScreenStatus.CONTENT
    }

    // When active limits exist, map 0%..100% budget used across dawn (0.24) -> night (0.96).
    // When no active limits exist, fall back strictly to time elapsed today.
    val skyProgress = remember(engine.millisUntilReset, budget, skyProgressOverride) {
        skyProgressOverride ?: if (budget.hasActiveLimits && budget.budgetProgress != null) {
            (0.24f + budget.budgetProgress * 0.72f).coerceIn(0.24f, 0.96f)
        } else {
            val elapsed = (MILLIS_PER_DAY - engine.millisUntilReset.coerceIn(0L, MILLIS_PER_DAY))
            (elapsed.toFloat() / MILLIS_PER_DAY.toFloat()).coerceIn(0f, 1f)
        }
    }

    val maxUsageMs = remember(displayedApps) {
        displayedApps.maxOfOrNull { it.usageTodayMs }?.coerceAtLeast(1L) ?: 1L
    }

    val topBarInk = if (isSkyBrightForDarkInk(skyProgress)) DaylightInk else Color(0xFFF2F3FA)
    val statusBarTopPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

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
                // 1. Signature Daylight Sky
                item(key = "sky_header") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(216.dp + statusBarTopPadding),
                    ) {
                        DaylightSkyCanvas(
                            progress = skyProgress,
                            horizonFadeColor = MaterialTheme.colorScheme.background,
                            modifier = Modifier.fillMaxSize(),
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = 24.dp,
                                    end = 8.dp,
                                    top = statusBarTopPadding + 8.dp,
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "FocusLock",
                                style = MaterialTheme.typography.titleMedium,
                                color = topBarInk,
                                modifier = Modifier.semantics { heading() },
                            )

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (onOpenLimits != null) {
                                    IconButton(
                                        onClick = onOpenLimits,
                                        modifier = Modifier.testTag("home_limits_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.HourglassEmpty,
                                            contentDescription = "Open daily limits",
                                            tint = topBarInk,
                                        )
                                    }
                                }
                                if (onOpenSchedules != null) {
                                    IconButton(
                                        onClick = onOpenSchedules,
                                        modifier = Modifier.testTag("home_schedules_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Schedule,
                                            contentDescription = "Open schedules",
                                            tint = topBarInk,
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = onCycleTheme,
                                    modifier = Modifier.testTag("home_theme_toggle"),
                                ) {
                                    Icon(
                                        imageVector = if (isDarkModeActive) {
                                            Icons.Outlined.LightMode
                                        } else {
                                            Icons.Outlined.DarkMode
                                        },
                                        contentDescription = "Switch appearance",
                                        tint = topBarInk,
                                    )
                                }
                                IconButton(
                                    onClick = onOpenSettings,
                                    modifier = Modifier.testTag("home_settings_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Settings,
                                        contentDescription = "Open settings and permissions",
                                        tint = topBarInk,
                                    )
                                }
                            }
                        }

                        // Quiet horizon caption driven by budget if limits exist, else time of day.
                        val captionLeft = if (budget.hasActiveLimits && budget.budgetProgress != null) {
                            val pct = (budget.budgetProgress * 100f).toInt().coerceIn(0, 100)
                            if (budget.anyLimitReached) "Limit reached" else "$pct% of budget"
                        } else {
                            val pct = (skyProgress * 100f).toInt().coerceIn(0, 100)
                            "Day $pct%"
                        }
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(horizontal = 24.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = captionLeft,
                                style = DaylightTimeCaption,
                                color = if (budget.anyLimitReached) {
                                    if (isDarkModeActive) DaylightCoral else DaylightInk
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                            Text(
                                text = "·",
                                style = DaylightTimeCaption,
                                color = semantic.mutedInk,
                            )
                            Text(
                                text = "Midnight in ${DayWindowCalculator.formatCountdown(engine.millisUntilReset)}",
                                style = DaylightTimeCaption,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                // 2. Hero today's total (ONE very large number on screen) + remaining time
                item(key = "hero_total") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                    ) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Today",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        val heroText = when (status) {
                            HomeScreenStatus.LOADING -> "—"
                            HomeScreenStatus.PERMISSION_MISSING -> "—"
                            HomeScreenStatus.EMPTY -> "0m"
                            HomeScreenStatus.CONTENT -> DayWindowCalculator.formatDuration(engine.totalUsageTodayMs)
                        }
                        Text(
                            text = heroText,
                            style = DaylightHeroNumber,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.semantics {
                                contentDescription = "Today's screen time: $heroText"
                            },
                        )

                        if (budget.hasActiveLimits && budget.remainingMs != null) {
                            Spacer(modifier = Modifier.height(4.dp))
                            val ruleName = budget.tightestLimitName ?: "limit"
                            val remainingText = if (budget.remainingMs <= 0L) {
                                "0m left · $ruleName"
                            } else {
                                "${DayWindowCalculator.formatCountdown(budget.remainingMs)} left · $ruleName"
                            }
                            Text(
                                text = remainingText,
                                style = DaylightTimeLabel,
                                color = if (budget.anyLimitReached) {
                                    DaylightCoral
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }

                        engine.activeSchedules.firstOrNull()?.let { active ->
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${active.rule.name} schedule active · Until ${active.endTimeLabel}",
                                style = DaylightTimeCaption,
                                color = semantic.twilight,
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable(onClick = onRefresh),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (engine.isServiceRunning) semantic.healthy else semantic.mutedInk,
                                        ),
                                )
                                val trackingLabel = when {
                                    engine.isServiceRunning && !engine.primaryForegroundLabel.isNullOrBlank() ->
                                        "Tracking · ${engine.primaryForegroundLabel}"
                                    engine.isServiceRunning -> "Tracking active"
                                    else -> "Tracking paused"
                                }
                                Text(
                                    text = trackingLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            if (engine.isServiceRunning) {
                                OutlinedButton(
                                    onClick = onToggleMonitoring,
                                    shape = RoundedCornerShape(24.dp),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("home_toggle_tracking_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Pause,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Pause", style = MaterialTheme.typography.labelLarge)
                                }
                            } else {
                                Button(
                                    onClick = onToggleMonitoring,
                                    shape = RoundedCornerShape(24.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = DaylightSun,
                                        contentColor = DaylightInk,
                                    ),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("home_toggle_tracking_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Start", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }

                        uiState.statusBannerMessage?.let { message ->
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onDismissBanner() }
                                    .padding(vertical = 8.dp),
                            )
                        }
                    }
                }

                // 3. Single prompt ONLY if a permission is missing
                if (status != HomeScreenStatus.LOADING && (!health.hasUsageAccess || health.missingCoreCount > 0)) {
                    item(key = "single_permission_prompt") {
                        Spacer(modifier = Modifier.height(24.dp))
                        val isMissingUsage = !health.hasUsageAccess
                        Surface(
                            color = if (isMissingUsage) {
                                DaylightCoral.copy(alpha = 0.22f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp),
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = if (isMissingUsage) {
                                        "Allow Usage Access to track screen time"
                                    } else {
                                        "Finish permission setup"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Text(
                                    text = engine.revokedBlockingWarning ?: if (isMissingUsage) {
                                        "Everything stays on this phone. Turn on Usage Access in Settings so FocusLock can show today's apps."
                                    } else {
                                        "Some optional permissions are off. Review them in Settings when you're ready."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Button(
                                    onClick = onOpenSettings,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isMissingUsage) DaylightCoral else DaylightSun,
                                        contentColor = DaylightInk,
                                    ),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("home_permission_prompt_button"),
                                ) {
                                    Text("Open Settings", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }

                // 4. 7-day chart
                if (status != HomeScreenStatus.LOADING && status != HomeScreenStatus.PERMISSION_MISSING && engine.sevenDayHistory.isNotEmpty()) {
                    item(key = "seven_day_chart") {
                        Spacer(modifier = Modifier.height(32.dp))
                        SevenDayBarChart(
                            points = engine.sevenDayHistory,
                            anyLimitReachedToday = budget.anyLimitReached,
                            modifier = Modifier.padding(horizontal = 24.dp),
                        )
                    }
                }

                // 5. Limits snapshot
                if (status != HomeScreenStatus.LOADING && onOpenLimits != null) {
                    val activeLimits = engine.limitProgresses.filter { !it.rule.isPaused }
                    item(key = "limits_header") {
                        Spacer(modifier = Modifier.height(24.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 24.dp, end = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Limits",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.semantics { heading() },
                            )
                            TextButton(
                                onClick = onOpenLimits,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("home_manage_limits_button"),
                            ) {
                                Text(
                                    text = if (engine.limitProgresses.isEmpty()) "Add limit" else "Manage",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = semantic.twilight,
                                )
                            }
                        }
                    }

                    if (activeLimits.isNotEmpty()) {
                        itemsIndexed(
                            items = activeLimits.take(4),
                            key = { _, p -> "home_limit_${p.rule.id}" },
                        ) { index, progress ->
                            CompactHomeLimitRow(
                                progress = progress,
                                onClick = {
                                    if (onEditLimit != null) onEditLimit(progress) else onOpenLimits()
                                },
                            )
                            if (index < activeLimits.take(4).lastIndex) {
                                HorizontalDivider(
                                    color = semantic.divider,
                                    thickness = 0.75.dp,
                                    modifier = Modifier.padding(start = 76.dp, end = 24.dp),
                                )
                            }
                        }
                    }
                }

                // 5b. Schedules quick link
                if (status != HomeScreenStatus.LOADING && onOpenSchedules != null) {
                    item(key = "schedules_entry") {
                        Spacer(modifier = Modifier.height(16.dp))
                        val activeSchedule = engine.activeSchedules.firstOrNull()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenSchedules)
                                .padding(horizontal = 24.dp, vertical = 14.dp)
                                .testTag("home_manage_schedules_row"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = "Schedules",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.semantics { heading() },
                                )
                                Text(
                                    text = when {
                                        activeSchedule != null ->
                                            "${activeSchedule.rule.name} active · Until ${activeSchedule.endTimeLabel}"
                                        engine.schedules.isEmpty() ->
                                            "Sleep, study, or custom quiet hours"
                                        else ->
                                            "${engine.schedules.count { !it.isPaused }} active"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (activeSchedule != null) semantic.twilight else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = if (engine.schedules.isEmpty()) "Set up" else "Manage",
                                style = MaterialTheme.typography.labelMedium,
                                color = semantic.twilight,
                            )
                        }
                    }
                }

                // 6. Apps list (flat rows, real icons, thin usage bars)
                when (status) {
                    HomeScreenStatus.LOADING -> {
                        item(key = "loading_state") {
                            Spacer(modifier = Modifier.height(32.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp),
                                verticalArrangement = Arrangement.spacedBy(24.dp),
                            ) {
                                Text(
                                    text = "Apps",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                repeat(4) { LoadingAppRowPlaceholder() }
                            }
                        }
                    }

                    HomeScreenStatus.PERMISSION_MISSING -> Unit

                    HomeScreenStatus.EMPTY -> {
                        item(key = "empty_state") {
                            Spacer(modifier = Modifier.height(32.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 24.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "Quiet day so far",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                                Text(
                                    text = "As you use apps today, they'll appear here with their time and a quiet bar.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    HomeScreenStatus.CONTENT -> {
                        item(key = "apps_header") {
                            Spacer(modifier = Modifier.height(24.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 24.dp, end = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Apps",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.semantics { heading() },
                                )
                                TextButton(
                                    onClick = onToggleShowProtected,
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("home_toggle_system_apps"),
                                ) {
                                    Text(
                                        text = if (uiState.showProtectedApps) "Hide system" else "Show system",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                        }

                        itemsIndexed(
                            items = displayedApps,
                            key = { _, item -> item.packageName },
                        ) { index, item ->
                            FlatAppUsageRow(
                                item = item,
                                fraction = (item.usageTodayMs.toFloat() / maxUsageMs.toFloat())
                                    .coerceIn(0.02f, 1f),
                            )
                            if (index < displayedApps.lastIndex) {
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
}

@Composable
private fun CompactHomeLimitRow(
    progress: LimitProgress,
    onClick: () -> Unit,
) {
    val semantic = LocalFocusSemanticColors.current
    val rule = progress.rule

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 14.dp),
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
                    tint = semantic.twilight,
                    modifier = Modifier.size(18.dp),
                )
            }
        } else {
            RealAppIcon(
                packageName = rule.packageNames.firstOrNull().orEmpty(),
                appLabel = rule.name,
                size = 36.dp,
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = rule.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = if (progress.isReached) {
                        "Limit reached"
                    } else {
                        "${DayWindowCalculator.formatCountdown(progress.remainingMs)} left"
                    },
                    style = DaylightTimeLabel,
                    color = if (progress.isReached) DaylightCoral else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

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
                                progress.isReached -> DaylightCoral
                                progress.fractionUsed >= 0.8f -> DaylightSun
                                else -> semantic.twilight
                            },
                        ),
                )
            }
        }
    }
}

@Composable
private fun FlatAppUsageRow(
    item: AppUsageItem,
    fraction: Float,
) {
    val semantic = LocalFocusSemanticColors.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 14.dp)
            .testTag("home_app_row_${item.packageName}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        RealAppIcon(
            packageName = item.packageName,
            appLabel = item.label,
            size = 36.dp,
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (item.isProtected && item.protectedReason != null) {
                        Text(
                            text = item.protectedReason,
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.mutedInk,
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Text(
                    text = DayWindowCalculator.formatDuration(item.usageTodayMs),
                    style = DaylightTimeLabel,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(100.dp))
                    .background(semantic.divider),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .height(3.dp)
                        .clip(RoundedCornerShape(100.dp))
                        .background(
                            when {
                                item.isForegroundNow -> DaylightSun
                                item.isProtected -> semantic.mutedInk.copy(alpha = 0.5f)
                                else -> semantic.twilight
                            },
                        ),
                )
            }
        }
    }
}

@Composable
private fun LoadingAppRowPlaceholder() {
    val barColor = LocalFocusSemanticColors.current.divider
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(barColor),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier = Modifier
                        .width(120.dp)
                        .height(14.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(barColor),
                )
                Box(
                    modifier = Modifier
                        .width(44.dp)
                        .height(14.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(barColor),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.68f)
                    .height(3.dp)
                    .clip(RoundedCornerShape(100.dp))
                    .background(barColor),
            )
        }
    }
}

// ---------- Compose Previews ----------

private val SamplePreviewApps = listOf(
    AppUsageItem("com.example.video", "YouTube", 68 * 60_000L, isForegroundNow = true, isProtected = false),
    AppUsageItem("com.example.social", "Instagram", 42 * 60_000L, isForegroundNow = false, isProtected = false),
    AppUsageItem("com.example.browser", "Chrome", 19 * 60_000L, isForegroundNow = false, isProtected = false),
    AppUsageItem("com.example.notes", "Notes", 8 * 60_000L, isForegroundNow = false, isProtected = false),
)

private val SamplePreviewHistory = listOf(
    DailyBarPoint("2026-12-20", "S", "Dec 20", 95 * 60_000L, false),
    DailyBarPoint("2026-12-21", "M", "Dec 21", 110 * 60_000L, false),
    DailyBarPoint("2026-12-22", "T", "Dec 22", 75 * 60_000L, false),
    DailyBarPoint("2026-12-23", "W", "Dec 23", 130 * 60_000L, false),
    DailyBarPoint("2026-12-24", "T", "Dec 24", 88 * 60_000L, false),
    DailyBarPoint("2026-12-25", "F", "Dec 25", 102 * 60_000L, false),
    DailyBarPoint("2026-12-26", "S", "Dec 26", 137 * 60_000L, true),
)

private val SamplePreviewLimits = listOf(
    LimitProgress(
        rule = LimitRule(1, "Social", true, 120 * 60_000L, false, setOf("com.example.social", "com.example.video")),
        usedMs = 110 * 60_000L,
        remainingMs = 10 * 60_000L,
        fractionUsed = 110f / 120f,
        isReached = false,
    ),
)

private fun previewUiState(
    apps: List<AppUsageItem> = SamplePreviewApps,
    hasUsage: Boolean = true,
    loaded: Boolean = true,
    isRunning: Boolean = true,
    millisUntilReset: Long = 9L * 3600_000L,
    withLimits: Boolean = false,
): FocusUiState = FocusUiState(
    preferencesLoaded = loaded,
    permissionHealth = PermissionHealthState(
        hasUsageAccess = hasUsage,
        hasOverlayPermission = hasUsage,
        hasNotificationPermission = true,
        isBatteryOptimizationIgnored = true,
        requiresNotificationRuntimePermission = true,
    ),
    engineState = MonitorEngineState(
        isServiceRunning = isRunning,
        primaryForegroundLabel = apps.firstOrNull { it.isForegroundNow }?.label,
        totalUsageTodayMs = apps.sumOf { it.usageTodayMs },
        millisUntilReset = millisUntilReset,
        appUsages = apps,
        limitProgresses = if (withLimits) SamplePreviewLimits else emptyList(),
        budgetSummary = if (withLimits) {
            BudgetSummary(true, 110f / 120f, 10 * 60_000L, "Social", false)
        } else {
            BudgetSummary(false, null, null, null, false)
        },
        sevenDayHistory = if (apps.isNotEmpty()) SamplePreviewHistory else emptyList(),
    ),
)

@Preview(name = "Home · Light (Budget 92%)", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun DaylightHomeLightPreview() {
    FocusLockTheme(darkTheme = false) {
        DaylightHomeScreen(
            uiState = previewUiState(withLimits = true),
            onToggleMonitoring = {},
            onRefresh = {},
            onToggleShowProtected = {},
            onCycleTheme = {},
            onOpenSettings = {},
            onDismissBanner = {},
            onOpenLimits = {},
            isDarkModeActive = false,
        )
    }
}

@Preview(name = "Home · Dark (Limit reached)", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun DaylightHomeDarkPreview() {
    FocusLockTheme(darkTheme = true) {
        DaylightHomeScreen(
            uiState = previewUiState(withLimits = true).copy(
                engineState = previewUiState(withLimits = true).engineState.copy(
                    budgetSummary = BudgetSummary(true, 1f, 0L, "Social", true),
                ),
            ),
            onToggleMonitoring = {},
            onRefresh = {},
            onToggleShowProtected = {},
            onCycleTheme = {},
            onOpenSettings = {},
            onDismissBanner = {},
            onOpenLimits = {},
            isDarkModeActive = true,
        )
    }
}
