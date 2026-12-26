package com.example.ui.overlay

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.domain.BlockSourceKind
import com.example.domain.DayWindowCalculator
import com.example.ui.components.DaylightSkyCanvas
import com.example.ui.components.RealAppIcon
import com.example.ui.theme.DaylightHeroNumber
import com.example.ui.theme.DaylightInk
import com.example.ui.theme.DaylightSun
import com.example.ui.theme.FocusLockTheme
import com.example.ui.theme.LocalFocusSemanticColors
import com.example.ui.theme.NightBackground

data class BlockOverlayUiState(
    val packageName: String,
    val appLabel: String,
    val millisUntilReset: Long,
    val triggeredRuleName: String? = null,
    val sourceKind: BlockSourceKind = BlockSourceKind.LIMIT,
    val endsLabel: String = "Until midnight reset",
)

/**
 * Full-screen Daylight Night blocking overlay.
 * Calm, unmistakable, dark ink on sun button, zero click-through, and handles Back cleanly.
 */
@Composable
fun BlockOverlayContent(
    state: BlockOverlayUiState,
    onGoHome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onGoHome() }

    FocusLockTheme(darkTheme = true) {
        val semantic = LocalFocusSemanticColors.current
        val countdown = DayWindowCalculator.formatCountdown(state.millisUntilReset)
        val reasonLine = when (state.sourceKind) {
            BlockSourceKind.SCHEDULE -> if (!state.triggeredRuleName.isNullOrBlank()) {
                "${state.triggeredRuleName} schedule is active"
            } else {
                "A schedule is active"
            }
            BlockSourceKind.LIMIT -> if (!state.triggeredRuleName.isNullOrBlank()) {
                "${state.triggeredRuleName} limit reached for today"
            } else {
                "Daily limit reached for today"
            }
        }
        val sourceCaption = when (state.sourceKind) {
            BlockSourceKind.SCHEDULE -> "Schedule"
            BlockSourceKind.LIMIT -> "Daily limit"
        }

        Surface(
            modifier = modifier.fillMaxSize(),
            color = NightBackground,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top night sky anchored behind the content
                DaylightSkyCanvas(
                    progress = 0.96f,
                    horizonFadeColor = NightBackground,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .align(Alignment.TopCenter),
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(horizontal = 24.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "FocusLock · $sourceCaption",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.widthIn(max = 360.dp),
                    ) {
                        RealAppIcon(
                            packageName = state.packageName,
                            appLabel = state.appLabel,
                            size = 52.dp,
                        )

                        Text(
                            text = state.appLabel,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )

                        Text(
                            text = reasonLine,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.semantics { heading() },
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = countdown,
                            style = DaylightHeroNumber,
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.semantics {
                                contentDescription = "${state.endsLabel}, in $countdown"
                            },
                        )

                        Text(
                            text = state.endsLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.widthIn(max = 360.dp),
                    ) {
                        Button(
                            onClick = onGoHome,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = DaylightSun,
                                contentColor = DaylightInk,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("overlay_go_home_button"),
                        ) {
                            Text(
                                text = "Go Home",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }

                        Text(
                            text = "Phone, Messages, Settings, and emergency apps stay open.",
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.mutedInk,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

@Preview(name = "Overlay · Daylight Night (Limit)", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun BlockOverlayNightPreview() {
    BlockOverlayContent(
        state = BlockOverlayUiState(
            packageName = "com.example.social",
            appLabel = "Instagram",
            millisUntilReset = (5L * 60L + 12L) * 60_000L,
            sourceKind = BlockSourceKind.LIMIT,
            endsLabel = "Until midnight reset",
        ),
        onGoHome = {},
    )
}

@Preview(name = "Overlay · Daylight Night (Schedule)", showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun BlockOverlaySchedulePreview() {
    BlockOverlayContent(
        state = BlockOverlayUiState(
            packageName = "com.example.video",
            appLabel = "YouTube",
            millisUntilReset = (7L * 60L + 45L) * 60_000L,
            triggeredRuleName = "Sleep",
            sourceKind = BlockSourceKind.SCHEDULE,
            endsLabel = "Until 7:00 AM",
        ),
        onGoHome = {},
    )
}
