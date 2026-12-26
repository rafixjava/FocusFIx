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
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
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
import com.example.domain.DayWindowCalculator
import com.example.domain.MonitorEngineState
import com.example.domain.PermissionHealthState
import com.example.ui.FocusUiState
import com.example.ui.components.DaylightSkyCanvas
import com.example.ui.components.RealAppIcon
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
 * Pure presentation Home screen following the "Daylight" concept:
 * - Signature Compose Canvas sky driven by real time elapsed today (until Phase 3 adds limits).
 * - One very large hero number (today's total screen time).
 * - Quiet, flat app list with real icons and thin usage bars (no cards around rows).
 * - One prompt only if a permission is missing; full permission management lives in Settings.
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
    isDarkModeActive: Boolean = false,
    forceStatusOverride: HomeScreenStatus? = null,
    skyProgressOverride: Float? = null,
) {
    val engine = uiState.engineState
    val health = uiState.permissionHealth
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

    val dayProgress = remember(engine.millisUntilReset, skyProgressOverride) {
        skyProgressOverride ?: run {
            val elapsed = (MILLIS_PER_DAY - engine.millisUntilReset.coerceIn(0L, MILLIS_PER_DAY))
            (elapsed.toFloat() / MILLIS_PER_DAY.toFloat()).coerceIn(0f, 1f)
        }
    }

    val maxUsageMs = remember(displayedApps) {
        displayedApps.maxOfOrNull { it.usageTodayMs }?.coerceAtLeast(1L) ?: 1L
    }

    val topBarInk = if (isSkyBrightForDarkInk(dayProgress)) DaylightInk else Color(0xFFF2F3FA)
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
                            progress = dayProgress,
                            horizonFadeColor = MaterialTheme.colorScheme.background,
                            modifier = Modifier.fillMaxSize(),
                        )

                        // Quiet top navigation bar floating cleanly over the sky.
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
                                    onClick = onRefresh,
                                    modifier = Modifier.testTag("home_refresh_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Refresh,
                                        contentDescription = "Refresh usage",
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

                        // Subtle horizon caption anchored near bottom-left of the sky.
                        val dayPercent = (dayProgress * 100f).toInt().coerceIn(0, 100)
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(horizontal = 24.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Day $dayPercent%",
                                style = DaylightTimeCaption,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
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

                // 2. Hero today's total (ONE very large number on the screen)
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

                        Spacer(modifier = Modifier.height(16.dp))

                        // Quiet single-row tracking toggle.
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                engine.isServiceRunning -> semantic.healthy
                                                else -> semantic.mutedInk
                                            },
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
                                    Text(
                                        text = "Pause",
                                        style = MaterialTheme.typography.labelLarge,
                                    )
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
                                    Text(
                                        text = "Start",
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                }
                            }
                        }

                        // Single transient feedback message when user taps Start without Usage Access.
                        uiState.statusBannerMessage?.let { message ->
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onDismissBanner() }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                // 3. Single quiet prompt ONLY when a permission is missing.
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
                                    text = if (isMissingUsage) {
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
                                    Text(
                                        text = "Open Settings",
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                }
                            }
                        }
                    }
                }

                // 4. Apps section (clean flat rows, real icons, thin usage bars, no cards).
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
                                repeat(4) {
                                    LoadingAppRowPlaceholder()
                                }
                            }
                        }
                    }

                    HomeScreenStatus.PERMISSION_MISSING -> {
                        // Prompt above already handles this cleanly with zero extra clutter.
                    }

                    HomeScreenStatus.EMPTY -> {
                        item(key = "empty_state") {
                            Spacer(modifier = Modifier.height(40.dp))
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

            // Thin flat usage bar.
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

// ---------- Compose Previews (for visual review before restyling other screens) ----------

private val SamplePreviewApps = listOf(
    AppUsageItem("com.example.video", "YouTube", 68 * 60_000L, isForegroundNow = true, isProtected = false),
    AppUsageItem("com.example.social", "Instagram", 42 * 60_000L, isForegroundNow = false, isProtected = false),
    AppUsageItem("com.example.browser", "Chrome", 19 * 60_000L, isForegroundNow = false, isProtected = false),
    AppUsageItem("com.example.notes", "Notes", 8 * 60_000L, isForegroundNow = false, isProtected = false),
)

private fun previewUiState(
    apps: List<AppUsageItem> = SamplePreviewApps,
    hasUsage: Boolean = true,
    loaded: Boolean = true,
    isRunning: Boolean = true,
    millisUntilReset: Long = 9L * 3600_000L,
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
    ),
)

@Preview(name = "Home · Light (Midday)", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun DaylightHomeLightPreview() {
    FocusLockTheme(darkTheme = false) {
        DaylightHomeScreen(
            uiState = previewUiState(millisUntilReset = 12L * 3600_000L),
            onToggleMonitoring = {},
            onRefresh = {},
            onToggleShowProtected = {},
            onCycleTheme = {},
            onOpenSettings = {},
            onDismissBanner = {},
            isDarkModeActive = false,
            skyProgressOverride = 0.50f,
        )
    }
}

@Preview(name = "Home · Dark (Twilight)", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun DaylightHomeDarkPreview() {
    FocusLockTheme(darkTheme = true) {
        DaylightHomeScreen(
            uiState = previewUiState(millisUntilReset = 3L * 3600_000L),
            onToggleMonitoring = {},
            onRefresh = {},
            onToggleShowProtected = {},
            onCycleTheme = {},
            onOpenSettings = {},
            onDismissBanner = {},
            isDarkModeActive = true,
            skyProgressOverride = 0.87f,
        )
    }
}

@Preview(name = "Home · Empty (Light)", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun DaylightHomeEmptyPreview() {
    FocusLockTheme(darkTheme = false) {
        DaylightHomeScreen(
            uiState = previewUiState(apps = emptyList(), millisUntilReset = 17L * 3600_000L),
            onToggleMonitoring = {},
            onRefresh = {},
            onToggleShowProtected = {},
            onCycleTheme = {},
            onOpenSettings = {},
            onDismissBanner = {},
            skyProgressOverride = 0.28f,
        )
    }
}

@Preview(name = "Home · Loading (Light)", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun DaylightHomeLoadingPreview() {
    FocusLockTheme(darkTheme = false) {
        DaylightHomeScreen(
            uiState = previewUiState(loaded = false),
            onToggleMonitoring = {},
            onRefresh = {},
            onToggleShowProtected = {},
            onCycleTheme = {},
            onOpenSettings = {},
            onDismissBanner = {},
            skyProgressOverride = 0.45f,
        )
    }
}

@Preview(name = "Home · Permission Missing (Light)", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun DaylightHomePermissionMissingPreview() {
    FocusLockTheme(darkTheme = false) {
        DaylightHomeScreen(
            uiState = previewUiState(apps = emptyList(), hasUsage = false, isRunning = false),
            onToggleMonitoring = {},
            onRefresh = {},
            onToggleShowProtected = {},
            onCycleTheme = {},
            onOpenSettings = {},
            onDismissBanner = {},
            skyProgressOverride = 0.68f,
        )
    }
}
