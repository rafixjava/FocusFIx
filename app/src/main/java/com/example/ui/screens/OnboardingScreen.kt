package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.PermissionHealthState
import com.example.ui.theme.LocalFocusSemanticColors

@Composable
fun OnboardingScreen(
    permissionHealth: PermissionHealthState,
    onRequestUsageAccess: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onNotificationsResult: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val totalPermissionSteps = 3

    BackHandler(enabled = step > 0) {
        step -= 1
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        onNotificationsResult()
        onFinish()
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
                            MaterialTheme.colorScheme.background,
                            MaterialTheme.colorScheme.background,
                        ),
                    ),
                )
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 560.dp)
                    .padding(horizontal = 24.dp, vertical = 16.dp),
            ) {
                // Header bar with back & step indicator
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    if (step > 0) {
                        IconButton(
                            onClick = { step -= 1 },
                            modifier = Modifier.testTag("onboarding_back_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Go back",
                            )
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(vertical = 12.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(30.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shield,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    }

                    if (step > 0) {
                        Text(
                            text = stringResource(R.string.onboarding_step_label, step, totalPermissionSteps),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Surface(
                            shape = RoundedCornerShape(100.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WifiOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = stringResource(R.string.monitor_privacy_chip),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                        }
                    }
                }

                if (step > 0) {
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { step.toFloat() / totalPermissionSteps.toFloat() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(100.dp)),
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                AnimatedContent(
                    targetState = step,
                    transitionSpec = {
                        (slideInHorizontally(spring()) { it / 6 } + fadeIn())
                            .togetherWith(slideOutHorizontally(spring()) { -it / 6 } + fadeOut())
                    },
                    label = "onboarding_step",
                    modifier = Modifier.weight(1f),
                ) { currentStep ->
                    when (currentStep) {
                        0 -> WelcomeStepContent(
                            onGetStarted = { step = 1 },
                        )

                        1 -> PermissionStepContent(
                            icon = Icons.Rounded.DataUsage,
                            title = stringResource(R.string.perm_usage_title),
                            summary = stringResource(R.string.perm_usage_summary),
                            rationale = stringResource(R.string.perm_usage_why),
                            isGranted = permissionHealth.hasUsageAccess,
                            isRequired = true,
                            agreeLabel = if (permissionHealth.hasUsageAccess) {
                                stringResource(R.string.onboarding_continue)
                            } else {
                                stringResource(R.string.onboarding_agree)
                            },
                            agreeTestTag = "onboarding_usage_agree_button",
                            skipTestTag = "onboarding_usage_skip_button",
                            onAgree = {
                                if (permissionHealth.hasUsageAccess) {
                                    step = 2
                                } else {
                                    onRequestUsageAccess()
                                }
                            },
                            onAdvance = { step = 2 },
                            onNotNow = { step = 2 },
                        )

                        2 -> PermissionStepContent(
                            icon = Icons.Rounded.Layers,
                            title = stringResource(R.string.perm_overlay_title),
                            summary = stringResource(R.string.perm_overlay_summary),
                            rationale = stringResource(R.string.perm_overlay_why),
                            isGranted = permissionHealth.hasOverlayPermission,
                            isRequired = true,
                            agreeLabel = if (permissionHealth.hasOverlayPermission) {
                                stringResource(R.string.onboarding_continue)
                            } else {
                                stringResource(R.string.onboarding_agree)
                            },
                            agreeTestTag = "onboarding_overlay_agree_button",
                            skipTestTag = "onboarding_overlay_skip_button",
                            onAgree = {
                                if (permissionHealth.hasOverlayPermission) {
                                    step = 3
                                } else {
                                    onRequestOverlayPermission()
                                }
                            },
                            onAdvance = { step = 3 },
                            onNotNow = { step = 3 },
                        )

                        else -> {
                            val needsRuntimeNotif = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !permissionHealth.hasNotificationPermission
                            PermissionStepContent(
                                icon = Icons.Rounded.NotificationsActive,
                                title = stringResource(R.string.perm_notif_title),
                                summary = stringResource(R.string.perm_notif_summary),
                                rationale = stringResource(R.string.perm_notif_why),
                                isGranted = permissionHealth.hasNotificationPermission,
                                isRequired = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
                                agreeLabel = if (needsRuntimeNotif) {
                                    stringResource(R.string.onboarding_agree)
                                } else {
                                    stringResource(R.string.onboarding_done)
                                },
                                agreeTestTag = "onboarding_notif_agree_button",
                                skipTestTag = "onboarding_notif_skip_button",
                                onAgree = {
                                    if (needsRuntimeNotif) {
                                        notificationPermissionLauncher.launch(
                                            Manifest.permission.POST_NOTIFICATIONS,
                                        )
                                    } else {
                                        onFinish()
                                    }
                                },
                                onAdvance = onFinish,
                                onNotNow = onFinish,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WelcomeStepContent(
    onGetStarted: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Image(
                painter = painterResource(id = R.drawable.onboarding_focus_hero_1798281919423),
                contentDescription = stringResource(R.string.onboarding_hero_cd),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f)
                    .clip(RoundedCornerShape(24.dp)),
            )

            Text(
                text = stringResource(R.string.onboarding_welcome_title),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.semantics { heading() },
            )

            Text(
                text = stringResource(R.string.onboarding_welcome_body),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                WelcomePromiseRow(
                    icon = Icons.Rounded.Lock,
                    title = "No AccessibilityService",
                    subtitle = "Uses UsageStatsManager to measure foreground apps cleanly.",
                )
                WelcomePromiseRow(
                    icon = Icons.Rounded.WifiOff,
                    title = "Zero internet permission",
                    subtitle = "Every app limit and usage record stays strictly on your phone.",
                )
                WelcomePromiseRow(
                    icon = Icons.Rounded.Shield,
                    title = "Essential apps protected",
                    subtitle = "Phone, SMS, Settings, launcher, and emergency apps are never blocked.",
                )
            }
        }

        Column(modifier = Modifier.padding(top = 24.dp, bottom = 8.dp)) {
            Button(
                onClick = onGetStarted,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("onboarding_get_started_button"),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text(
                    text = stringResource(R.string.onboarding_get_started),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun WelcomePromiseRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.size(40.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PermissionStepContent(
    icon: ImageVector,
    title: String,
    summary: String,
    rationale: String,
    isGranted: Boolean,
    isRequired: Boolean,
    agreeLabel: String,
    agreeTestTag: String,
    skipTestTag: String,
    onAgree: () -> Unit,
    onAdvance: () -> Unit,
    onNotNow: () -> Unit,
) {
    val semantic = LocalFocusSemanticColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (isGranted) {
                        semantic.healthy.copy(alpha = 0.16f)
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    modifier = Modifier.size(64.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isGranted) Icons.Rounded.CheckCircle else icon,
                            contentDescription = null,
                            tint = if (isGranted) {
                                semantic.healthy
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(100.dp),
                    color = when {
                        isGranted -> semantic.healthy.copy(alpha = 0.16f)
                        isRequired -> MaterialTheme.colorScheme.tertiaryContainer
                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                ) {
                    Text(
                        text = when {
                            isGranted -> stringResource(R.string.onboarding_granted_badge)
                            isRequired -> stringResource(R.string.onboarding_required_badge)
                            else -> stringResource(R.string.onboarding_optional_badge)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = when {
                            isGranted -> semantic.healthy
                            isRequired -> MaterialTheme.colorScheme.onTertiaryContainer
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }

            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.semantics { heading() },
            )

            Text(
                text = summary,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(20.dp),
                    )
                    Text(
                        text = rationale,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            if (isGranted) {
                FilledTonalButton(
                    onClick = onAdvance,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("onboarding_granted_next_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = "Ready — move to next step")
                }
            }
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(top = 28.dp, bottom = 8.dp),
        ) {
            Button(
                onClick = onAgree,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag(agreeTestTag),
            ) {
                Text(
                    text = agreeLabel,
                    style = MaterialTheme.typography.labelLarge,
                )
            }

            if (!isGranted) {
                OutlinedButton(
                    onClick = onNotNow,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag(skipTestTag),
                ) {
                    Text(
                        text = stringResource(R.string.onboarding_skip_for_now),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}
