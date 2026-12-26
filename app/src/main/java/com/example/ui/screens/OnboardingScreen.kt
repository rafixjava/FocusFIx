package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.domain.PermissionHealthState
import com.example.ui.components.DawnHorizonIllustration
import com.example.ui.components.NotificationsIllustration
import com.example.ui.components.OverlayIllustration
import com.example.ui.components.UsageAccessIllustration
import com.example.ui.theme.DaylightInk
import com.example.ui.theme.DaylightSun
import com.example.ui.theme.DaylightTimeCaption
import com.example.ui.theme.FocusLockTheme
import com.example.ui.theme.LocalFocusSemanticColors

/**
 * Daylight Onboarding: calm, flat, one permission per screen with a simple drawn
 * Canvas illustration, one primary button, and a clear "Not now" choice.
 */
@Composable
fun OnboardingScreen(
    permissionHealth: PermissionHealthState,
    onRequestUsageAccess: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onNotificationsResult: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
    initialStep: Int = 0,
) {
    var step by rememberSaveable(initialStep) { mutableIntStateOf(initialStep) }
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
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 520.dp)
                    .padding(horizontal = 24.dp, vertical = 16.dp),
            ) {
                // Top navigation row: Back button + quiet step dots
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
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
                                tint = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                    } else {
                        Text(
                            text = "FocusLock",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }

                    if (step > 0) {
                        StepDots(
                            currentStep = step,
                            totalSteps = totalPermissionSteps,
                        )
                    }
                }

                when (step) {
                    0 -> WelcomeStep(
                        onGetStarted = { step = 1 },
                        modifier = Modifier.weight(1f),
                    )

                    1 -> SinglePermissionStep(
                        illustration = {
                            UsageAccessIllustration(
                                isGranted = permissionHealth.hasUsageAccess,
                                modifier = Modifier
                                    .size(width = 200.dp, height = 148.dp)
                                    .semantics {
                                        contentDescription = "Illustration of daily app usage bars"
                                    },
                            )
                        },
                        title = "Usage Access",
                        body = "Lets FocusLock see which app is open and count how long it is used today. Nothing is read inside your apps and all data stays on this phone.",
                        isGranted = permissionHealth.hasUsageAccess,
                        primaryLabel = if (permissionHealth.hasUsageAccess) "Continue" else "Agree",
                        primaryTestTag = "onboarding_usage_agree_button",
                        skipTestTag = "onboarding_usage_skip_button",
                        onPrimary = {
                            if (permissionHealth.hasUsageAccess) {
                                step = 2
                            } else {
                                onRequestUsageAccess()
                            }
                        },
                        onNotNow = { step = 2 },
                        modifier = Modifier.weight(1f),
                    )

                    2 -> SinglePermissionStep(
                        illustration = {
                            OverlayIllustration(
                                isGranted = permissionHealth.hasOverlayPermission,
                                modifier = Modifier
                                    .size(width = 200.dp, height = 148.dp)
                                    .semantics {
                                        contentDescription = "Illustration of a calm pause screen over a phone"
                                    },
                            )
                        },
                        title = "Display over other apps",
                        body = "Lets FocusLock show a calm pause screen when a daily limit is reached. Phone, Messages, Settings, and emergency apps are never blocked.",
                        isGranted = permissionHealth.hasOverlayPermission,
                        primaryLabel = if (permissionHealth.hasOverlayPermission) "Continue" else "Agree",
                        primaryTestTag = "onboarding_overlay_agree_button",
                        skipTestTag = "onboarding_overlay_skip_button",
                        onPrimary = {
                            if (permissionHealth.hasOverlayPermission) {
                                step = 3
                            } else {
                                onRequestOverlayPermission()
                            }
                        },
                        onNotNow = { step = 3 },
                        modifier = Modifier.weight(1f),
                    )

                    else -> {
                        val needsRuntimeNotif = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !permissionHealth.hasNotificationPermission
                        SinglePermissionStep(
                            illustration = {
                                NotificationsIllustration(
                                    isGranted = permissionHealth.hasNotificationPermission,
                                    modifier = Modifier
                                        .size(width = 200.dp, height = 148.dp)
                                        .semantics {
                                            contentDescription = "Illustration of a quiet notification bell"
                                        },
                                )
                            },
                            title = "Notifications",
                            body = "Keeps a quiet status note visible while FocusLock is tracking and sends gentle reminders before a limit is reached.",
                            isGranted = permissionHealth.hasNotificationPermission,
                            primaryLabel = if (needsRuntimeNotif) "Agree" else "Done",
                            primaryTestTag = "onboarding_notif_agree_button",
                            skipTestTag = "onboarding_notif_skip_button",
                            onPrimary = {
                                if (needsRuntimeNotif) {
                                    notificationPermissionLauncher.launch(
                                        Manifest.permission.POST_NOTIFICATIONS,
                                    )
                                } else {
                                    onFinish()
                                }
                            },
                            onNotNow = onFinish,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StepDots(
    currentStep: Int,
    totalSteps: Int,
) {
    val semantic = LocalFocusSemanticColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.semantics {
            contentDescription = "Step $currentStep of $totalSteps"
        },
    ) {
        Text(
            text = "$currentStep of $totalSteps",
            style = DaylightTimeCaption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (i in 1..totalSteps) {
                Box(
                    modifier = Modifier
                        .size(width = if (i == currentStep) 16.dp else 6.dp, height = 6.dp)
                        .clip(CircleShape)
                        .background(
                            if (i <= currentStep) DaylightSun else semantic.divider,
                        ),
                )
            }
        }
    }
}

@Composable
private fun WelcomeStep(
    onGetStarted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Spacer(modifier = Modifier.height(32.dp))

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            DawnHorizonIllustration(
                modifier = Modifier
                    .size(width = 240.dp, height = 148.dp)
                    .semantics {
                        contentDescription = "Illustration of a calm sun rising over the horizon"
                    },
            )

            Text(
                text = "Make room for your day",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )

            Text(
                text = "FocusLock measures daily screen time strictly on this phone. No accounts, no cloud, no internet access.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 40.dp, bottom = 16.dp),
        ) {
            Button(
                onClick = onGetStarted,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = DaylightSun,
                    contentColor = DaylightInk,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("onboarding_get_started_button"),
            ) {
                Text(
                    text = "Get started",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun SinglePermissionStep(
    illustration: @Composable () -> Unit,
    title: String,
    body: String,
    isGranted: Boolean,
    primaryLabel: String,
    primaryTestTag: String,
    skipTestTag: String,
    onPrimary: () -> Unit,
    onNotNow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = LocalFocusSemanticColors.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Spacer(modifier = Modifier.height(24.dp))

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            illustration()

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() },
                )

                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                if (isGranted) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(semantic.healthy),
                        )
                        Text(
                            text = "Already allowed",
                            style = MaterialTheme.typography.labelLarge,
                            color = semantic.healthy,
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 32.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Button(
                onClick = onPrimary,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = DaylightSun,
                    contentColor = DaylightInk,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag(primaryTestTag),
            ) {
                Text(
                    text = primaryLabel,
                    style = MaterialTheme.typography.labelLarge,
                )
            }

            if (!isGranted) {
                TextButton(
                    onClick = onNotNow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag(skipTestTag),
                ) {
                    Text(
                        text = "Not now",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

// ---------- Compose Previews ----------

@Preview(name = "Onboarding · Welcome (Light)", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun OnboardingWelcomeLightPreview() {
    FocusLockTheme(darkTheme = false) {
        OnboardingScreen(
            permissionHealth = PermissionHealthState(),
            onRequestUsageAccess = {},
            onRequestOverlayPermission = {},
            onNotificationsResult = {},
            onFinish = {},
            initialStep = 0,
        )
    }
}

@Preview(name = "Onboarding · Usage Access (Light)", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun OnboardingUsageLightPreview() {
    FocusLockTheme(darkTheme = false) {
        OnboardingScreen(
            permissionHealth = PermissionHealthState(),
            onRequestUsageAccess = {},
            onRequestOverlayPermission = {},
            onNotificationsResult = {},
            onFinish = {},
            initialStep = 1,
        )
    }
}

@Preview(name = "Onboarding · Overlay (Dark)", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun OnboardingOverlayDarkPreview() {
    FocusLockTheme(darkTheme = true) {
        OnboardingScreen(
            permissionHealth = PermissionHealthState(hasUsageAccess = true),
            onRequestUsageAccess = {},
            onRequestOverlayPermission = {},
            onNotificationsResult = {},
            onFinish = {},
            initialStep = 2,
        )
    }
}

@Preview(name = "Onboarding · Notifications (Dark)", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun OnboardingNotifDarkPreview() {
    FocusLockTheme(darkTheme = true) {
        OnboardingScreen(
            permissionHealth = PermissionHealthState(
                hasUsageAccess = true,
                hasOverlayPermission = true,
                hasNotificationPermission = false,
                requiresNotificationRuntimePermission = true,
            ),
            onRequestUsageAccess = {},
            onRequestOverlayPermission = {},
            onNotificationsResult = {},
            onFinish = {},
            initialStep = 3,
        )
    }
}
