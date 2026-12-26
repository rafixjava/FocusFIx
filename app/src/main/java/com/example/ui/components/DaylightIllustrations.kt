package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.ui.theme.DaylightCoral
import com.example.ui.theme.DaylightSun
import com.example.ui.theme.LocalFocusSemanticColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Simple flat geometric Canvas illustrations for Daylight onboarding.
 * Zero downloaded assets, zero decorative animations.
 */
@Composable
fun DawnHorizonIllustration(
    modifier: Modifier = Modifier.size(width = 240.dp, height = 148.dp),
) {
    val semantic = LocalFocusSemanticColors.current
    val ink = androidx.compose.material3.MaterialTheme.colorScheme.onBackground
    val subtle = semantic.divider

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val horizonY = h * 0.76f
        val cx = w * 0.5f

        // Soft sky band (flat pastel ellipse clipped visually by horizon)
        drawArc(
            color = semantic.twilight.copy(alpha = 0.14f),
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = true,
            topLeft = Offset(cx - w * 0.42f, horizonY - h * 0.62f),
            size = Size(w * 0.84f, h * 1.24f),
        )

        // Subtle dashed sun arc
        val arcPath = Path().apply {
            val rx = w * 0.36f
            val ry = h * 0.52f
            for (i in 0..36) {
                val angle = PI * (1.0 - i / 36.0)
                val x = cx + (cos(angle) * rx).toFloat()
                val y = horizonY - (sin(angle) * ry).toFloat()
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
        }
        drawPath(
            path = arcPath,
            color = ink.copy(alpha = 0.22f),
            style = Stroke(
                width = 1.5.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f),
            ),
        )

        // Rising sun resting gently above the horizon
        val sunCenter = Offset(cx - w * 0.10f, horizonY - h * 0.22f)
        drawCircle(
            color = DaylightSun,
            radius = 22.dp.toPx(),
            center = sunCenter,
        )

        // Quiet horizon line
        drawLine(
            color = subtle.copy(alpha = 1f),
            start = Offset(w * 0.06f, horizonY),
            end = Offset(w * 0.94f, horizonY),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round,
        )

        // Ground shadow tick
        drawLine(
            color = DaylightCoral.copy(alpha = 0.6f),
            start = Offset(cx - w * 0.20f, horizonY + 10.dp.toPx()),
            end = Offset(cx + w * 0.02f, horizonY + 10.dp.toPx()),
            strokeWidth = 3.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

@Composable
fun UsageAccessIllustration(
    isGranted: Boolean,
    modifier: Modifier = Modifier.size(width = 200.dp, height = 148.dp),
) {
    val semantic = LocalFocusSemanticColors.current
    val ink = androidx.compose.material3.MaterialTheme.colorScheme.onBackground
    val surface = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainer

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cardW = w * 0.72f
        val cardH = h * 0.78f
        val left = (w - cardW) / 2f
        val top = (h - cardH) / 2f

        // Quiet flat frame representing today's app timeline
        drawRoundRect(
            color = surface,
            topLeft = Offset(left, top),
            size = Size(cardW, cardH),
            cornerRadius = CornerRadius(20.dp.toPx(), 20.dp.toPx()),
        )

        // Three calm horizontal app-time bars
        val barLeft = left + 22.dp.toPx()
        val maxBarW = cardW - 44.dp.toPx()
        val barH = 8.dp.toPx()

        drawRoundRect(
            color = if (isGranted) semantic.healthy else semantic.twilight,
            topLeft = Offset(barLeft, top + cardH * 0.28f),
            size = Size(maxBarW * 0.90f, barH),
            cornerRadius = CornerRadius(barH, barH),
        )
        drawRoundRect(
            color = DaylightSun,
            topLeft = Offset(barLeft, top + cardH * 0.49f),
            size = Size(maxBarW * 0.62f, barH),
            cornerRadius = CornerRadius(barH, barH),
        )
        drawRoundRect(
            color = ink.copy(alpha = 0.22f),
            topLeft = Offset(barLeft, top + cardH * 0.70f),
            size = Size(maxBarW * 0.36f, barH),
            cornerRadius = CornerRadius(barH, barH),
        )

        // Small status dot at top-right corner
        drawCircle(
            color = if (isGranted) semantic.healthy else DaylightSun,
            radius = 9.dp.toPx(),
            center = Offset(left + cardW - 14.dp.toPx(), top + 14.dp.toPx()),
        )
    }
}

@Composable
fun OverlayIllustration(
    isGranted: Boolean,
    modifier: Modifier = Modifier.size(width = 200.dp, height = 148.dp),
) {
    val semantic = LocalFocusSemanticColors.current
    val ink = androidx.compose.material3.MaterialTheme.colorScheme.onBackground
    val surface = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainer

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val phoneW = w * 0.44f
        val phoneH = h * 0.88f
        val left = (w - phoneW) / 2f
        val top = (h - phoneH) / 2f

        // Base phone silhouette
        drawRoundRect(
            color = surface,
            topLeft = Offset(left, top),
            size = Size(phoneW, phoneH),
            cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
        )

        // Quiet calm curtain resting over the top portion of the phone
        val curtainColor = if (isGranted) semantic.healthy.copy(alpha = 0.85f) else semantic.twilight
        drawRoundRect(
            color = curtainColor,
            topLeft = Offset(left + 6.dp.toPx(), top + 6.dp.toPx()),
            size = Size(phoneW - 12.dp.toPx(), phoneH * 0.62f),
            cornerRadius = CornerRadius(13.dp.toPx(), 13.dp.toPx()),
        )

        // Minimal sun circle centered inside the calm curtain
        drawCircle(
            color = DaylightSun,
            radius = 12.dp.toPx(),
            center = Offset(w / 2f, top + phoneH * 0.34f),
        )

        // Minimal Home pill button below the curtain
        val pillW = phoneW * 0.48f
        drawRoundRect(
            color = ink.copy(alpha = 0.25f),
            topLeft = Offset((w - pillW) / 2f, top + phoneH * 0.78f),
            size = Size(pillW, 8.dp.toPx()),
            cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
        )
    }
}

@Composable
fun NotificationsIllustration(
    isGranted: Boolean,
    modifier: Modifier = Modifier.size(width = 200.dp, height = 148.dp),
) {
    val semantic = LocalFocusSemanticColors.current
    val surface = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainer

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val cy = h / 2f

        // Soft circular backdrop
        drawCircle(
            color = surface,
            radius = h * 0.42f,
            center = Offset(cx, cy),
        )

        // Minimal geometric bell dome + rim
        val bellColor = if (isGranted) semantic.healthy else semantic.twilight
        val bellW = 48.dp.toPx()
        val bellH = 44.dp.toPx()
        val bellLeft = cx - bellW / 2f
        val bellTop = cy - bellH / 2f - 4.dp.toPx()

        drawRoundRect(
            color = bellColor,
            topLeft = Offset(bellLeft, bellTop),
            size = Size(bellW, bellH),
            cornerRadius = CornerRadius(bellW / 2f, bellW / 2f),
        )
        drawRect(
            color = bellColor,
            topLeft = Offset(bellLeft, bellTop + bellH * 0.5f),
            size = Size(bellW, bellH * 0.5f),
        )
        drawRoundRect(
            color = bellColor,
            topLeft = Offset(bellLeft - 6.dp.toPx(), bellTop + bellH - 6.dp.toPx()),
            size = Size(bellW + 12.dp.toPx(), 8.dp.toPx()),
            cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
        )
        // Clapper dot
        drawCircle(
            color = DaylightSun,
            radius = 6.dp.toPx(),
            center = Offset(cx, bellTop + bellH + 8.dp.toPx()),
        )
        // Gentle alert dot on top-right
        drawCircle(
            color = if (isGranted) semantic.healthy else DaylightCoral,
            radius = 9.dp.toPx(),
            center = Offset(cx + 22.dp.toPx(), bellTop + 6.dp.toPx()),
        )
    }
}
