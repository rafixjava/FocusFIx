package com.example.ui.components

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.domain.StrictActionKind
import com.example.domain.StrictModeEngine
import com.example.ui.theme.DaylightCoral
import com.example.ui.theme.DaylightHeroNumber
import com.example.ui.theme.DaylightInk
import com.example.ui.theme.DaylightSun
import com.example.ui.theme.LocalFocusSemanticColors
import kotlinx.coroutines.delay
import kotlin.math.ceil

/**
 * Ephemeral strict-mode cooldown dialog.
 *
 * Uses monotonic [SystemClock.elapsedRealtime] so changing the wall clock cannot skip the wait.
 * Leaving the screen (ON_STOP), dismissing, or restarting the app always restarts at 60 seconds.
 */
@Composable
fun StrictModeDialog(
    actionKind: StrictActionKind,
    targetName: String,
    onConfirm: (reason: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val semantic = LocalFocusSemanticColors.current
    val lifecycleOwner = LocalLifecycleOwner.current

    // Strictly in-memory (never rememberSaveable) so process restart resets the wait.
    var startedAtElapsedMs by remember(actionKind, targetName) {
        mutableLongStateOf(SystemClock.elapsedRealtime())
    }
    var nowElapsedMs by remember(actionKind, targetName) {
        mutableLongStateOf(startedAtElapsedMs)
    }
    var reason by remember(actionKind, targetName) {
        mutableStateOf("")
    }

    // Leaving the app or screen pauses and restarts the 60-second wait cleanly on return.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    startedAtElapsedMs = 0L
                }
                Lifecycle.Event.ON_START -> {
                    if (startedAtElapsedMs == 0L) {
                        val fresh = SystemClock.elapsedRealtime()
                        startedAtElapsedMs = fresh
                        nowElapsedMs = fresh
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(startedAtElapsedMs) {
        while (startedAtElapsedMs > 0L) {
            nowElapsedMs = SystemClock.elapsedRealtime()
            val remaining = StrictModeEngine.remainingWaitMs(startedAtElapsedMs, nowElapsedMs)
            if (remaining <= 0L) break
            delay(200L)
        }
    }

    val remainingMs = StrictModeEngine.remainingWaitMs(startedAtElapsedMs, nowElapsedMs)
    val remainingSeconds = ceil(remainingMs / 1000.0).toInt().coerceAtLeast(0)
    val canConfirm = StrictModeEngine.canConfirm(startedAtElapsedMs, nowElapsedMs, reason)
    val trimmedLen = reason.trim().length
    val missingChars = (StrictModeEngine.MIN_REASON_LENGTH - trimmedLen).coerceAtLeast(0)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = actionKind.title,
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (targetName.isNotBlank()) {
                    Text(
                        text = targetName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }

                Text(
                    text = "${remainingSeconds}s",
                    style = DaylightHeroNumber,
                    color = if (remainingSeconds > 0) DaylightCoral else semantic.healthy,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics {
                        contentDescription = if (remainingSeconds > 0) {
                            "$remainingSeconds seconds remaining"
                        } else {
                            "Wait complete"
                        }
                    },
                )

                Text(
                    text = if (remainingSeconds > 0) {
                        "Stay on this screen to finish the wait. Leaving restarts the timer."
                    } else {
                        "Wait finished. Write a short reason to confirm."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(4.dp))

                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Why make this change?") },
                    placeholder = { Text("e.g., Need to reply to family") },
                    singleLine = false,
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    supportingText = {
                        Text(
                            text = if (missingChars > 0) {
                                "At least $missingChars more characters · Saved only on this phone."
                            } else {
                                "Saved only on this phone."
                            },
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("strict_mode_reason_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(reason.trim()) },
                enabled = canConfirm,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = DaylightSun,
                    contentColor = DaylightInk,
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("strict_mode_confirm_button"),
            ) {
                Text(
                    text = if (remainingSeconds > 0) "Wait ${remainingSeconds}s" else "Confirm",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("strict_mode_cancel_button"),
            ) {
                Text("Cancel")
            }
        },
    )
}
