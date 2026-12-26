package com.example.ui.components

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import com.example.ui.theme.DaylightCoral
import com.example.ui.theme.DaylightSun
import com.example.ui.theme.MoonLight
import com.example.ui.theme.SkyDawnBottom
import com.example.ui.theme.SkyDawnTop
import com.example.ui.theme.SkyDayBottom
import com.example.ui.theme.SkyDayTop
import com.example.ui.theme.SkyGoldenBottom
import com.example.ui.theme.SkyGoldenTop
import com.example.ui.theme.SkyNightBottom
import com.example.ui.theme.SkyNightTop
import com.example.ui.theme.SkySunsetBottom
import com.example.ui.theme.SkySunsetTop
import com.example.ui.theme.SkyTwilightBottom
import com.example.ui.theme.SkyTwilightTop
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private data class SkyStop(
    val at: Float,
    val top: Color,
    val bottom: Color,
)

private val SkyStops = listOf(
    SkyStop(0.00f, SkyNightTop, SkyNightBottom),
    SkyStop(0.22f, SkyDawnTop, SkyDawnBottom),
    SkyStop(0.45f, SkyDayTop, SkyDayBottom),
    SkyStop(0.68f, SkyGoldenTop, SkyGoldenBottom),
    SkyStop(0.80f, SkySunsetTop, SkySunsetBottom),
    SkyStop(0.90f, SkyTwilightTop, SkyTwilightBottom),
    SkyStop(1.00f, SkyNightTop, SkyNightBottom),
)

private data class StarPoint(
    val xFraction: Float,
    val yFraction: Float,
    val radiusDp: Float,
    val alpha: Float,
)

private val QuietStars = listOf(
    StarPoint(0.11f, 0.22f, 1.5f, 0.65f),
    StarPoint(0.21f, 0.14f, 1.1f, 0.50f),
    StarPoint(0.33f, 0.29f, 1.3f, 0.55f),
    StarPoint(0.44f, 0.16f, 1.0f, 0.45f),
    StarPoint(0.56f, 0.25f, 1.4f, 0.60f),
    StarPoint(0.67f, 0.13f, 1.2f, 0.52f),
    StarPoint(0.76f, 0.30f, 1.1f, 0.48f),
    StarPoint(0.85f, 0.19f, 1.6f, 0.70f),
    StarPoint(0.91f, 0.35f, 1.0f, 0.42f),
    StarPoint(0.15f, 0.46f, 1.0f, 0.36f),
    StarPoint(0.49f, 0.41f, 0.9f, 0.32f),
)

/**
 * Computes whether foreground text/icons over the sky at [progress] should use dark ink.
 */
fun isSkyBrightForDarkInk(progress: Float): Boolean {
    val p = progress.coerceIn(0f, 1f)
    return p in 0.20f..0.77f
}

/**
 * Reads Android's animator duration scale so reduced-motion users never get forced animations.
 */
@Composable
fun rememberPrefersReducedMotion(): Boolean {
    val context = LocalContext.current
    val isPreview = LocalInspectionMode.current
    return remember(context, isPreview) {
        if (isPreview) {
            true
        } else {
            readAnimatorScale(context) == 0f
        }
    }
}

private fun readAnimatorScale(context: Context): Float {
    return try {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        )
    } catch (_: SecurityException) {
        1f
    } catch (_: RuntimeException) {
        1f
    }
}

private fun sampleSkyColors(progress: Float): Pair<Color, Color> {
    val p = progress.coerceIn(0f, 1f)
    for (i in 0 until SkyStops.lastIndex) {
        val start = SkyStops[i]
        val end = SkyStops[i + 1]
        if (p in start.at..end.at) {
            val span = (end.at - start.at).coerceAtLeast(0.0001f)
            val t = (p - start.at) / span
            return lerp(start.top, end.top, t) to lerp(start.bottom, end.bottom, t)
        }
    }
    val last = SkyStops.last()
    return last.top to last.bottom
}

/**
 * Signature Daylight sky canvas.
 *
 * The sun moves smoothly along a quiet arc from dawn (left) across midday (zenith)
 * toward dusk (right). At twilight/night it dips below the horizon and soft stars appear.
 * Only animates when [progress] changes, and respects the system reduced-motion setting.
 */
@Composable
fun DaylightSkyCanvas(
    progress: Float,
    horizonFadeColor: Color,
    modifier: Modifier = Modifier,
) {
    val clampedTarget = progress.coerceIn(0f, 1f)
    val reducedMotion = rememberPrefersReducedMotion()

    val animatedProgress by animateFloatAsState(
        targetValue = clampedTarget,
        animationSpec = if (reducedMotion) {
            tween(durationMillis = 0)
        } else {
            tween(durationMillis = 650, easing = FastOutSlowInEasing)
        },
        label = "daylight_sun_progress",
    )

    val p = if (reducedMotion) clampedTarget else animatedProgress

    Canvas(modifier = modifier.fillMaxSize()) {
        val width = size.width
        val height = size.height
        val horizonY = height * 0.80f

        val (topColor, bottomColor) = sampleSkyColors(p)
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to topColor,
                    0.78f to bottomColor,
                    1.0f to horizonFadeColor,
                ),
                startY = 0f,
                endY = height,
            ),
        )

        // Subtle starfield fades in strictly during twilight/night.
        val starVisibility = when {
            p < 0.22f -> ((0.22f - p) / 0.14f).coerceIn(0f, 1f)
            p > 0.78f -> ((p - 0.78f) / 0.16f).coerceIn(0f, 1f)
            else -> 0f
        }
        if (starVisibility > 0.01f) {
            for (star in QuietStars) {
                drawCircle(
                    color = MoonLight.copy(alpha = star.alpha * starVisibility),
                    radius = star.radiusDp.dp.toPx(),
                    center = Offset(width * star.xFraction, horizonY * star.yFraction),
                )
            }
        }

        // Arc geometry spanning left dawn margin to right dusk margin.
        val horizontalMargin = width * 0.10f
        val arcSpan = width - horizontalMargin * 2f
        val arcRadiusX = arcSpan / 2f
        val arcRadiusY = horizonY * 0.56f
        val centerX = width / 2f

        // Quiet dashed guide arc (single hairline path).
        val arcPath = Path().apply {
            val steps = 48
            for (i in 0..steps) {
                val frac = i.toFloat() / steps.toFloat()
                val angle = PI * (1.0 - frac)
                val x = centerX + (cos(angle) * arcRadiusX).toFloat()
                val y = horizonY - (sin(angle) * arcRadiusY).toFloat()
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
        }
        val guideInk = if (isSkyBrightForDarkInk(p)) {
            Color(0xFF1C2140).copy(alpha = 0.14f)
        } else {
            Color.White.copy(alpha = 0.18f)
        }
        drawPath(
            path = arcPath,
            color = guideInk,
            style = Stroke(
                width = 1.25.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f),
            ),
        )

        // Subtle horizon hairline.
        drawLine(
            color = guideInk.copy(alpha = guideInk.alpha * 1.15f),
            start = Offset(horizontalMargin * 0.65f, horizonY),
            end = Offset(width - horizontalMargin * 0.65f, horizonY),
            strokeWidth = 1.dp.toPx(),
        )

        // Map day progress: 0.18..0.82 runs above the horizon (angle PI..0).
        // Outside that window the sun rests softly below the horizon while night holds a quiet crescent.
        val daylightFrac = ((p - 0.18f) / (0.82f - 0.18f))
        if (daylightFrac in -0.08f..1.08f) {
            val angle = PI * (1.0 - daylightFrac.toDouble())
            val sunX = centerX + (cos(angle) * arcRadiusX).toFloat()
            val sunY = horizonY - (sin(angle) * arcRadiusY).toFloat()
            val warmth = when {
                daylightFrac < 0.2f -> (1f - daylightFrac / 0.2f).coerceIn(0f, 1f)
                daylightFrac > 0.72f -> ((daylightFrac - 0.72f) / 0.28f).coerceIn(0f, 1f)
                else -> 0f
            }
            val sunCoreColor = lerp(DaylightSun, DaylightCoral, warmth * 0.65f)
            val sunRadius = 18.dp.toPx()

            // Soft atmospheric halo around the sun.
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        sunCoreColor.copy(alpha = 0.42f),
                        sunCoreColor.copy(alpha = 0.0f),
                    ),
                    center = Offset(sunX, sunY),
                    radius = sunRadius * 2.8f,
                ),
                radius = sunRadius * 2.8f,
                center = Offset(sunX, sunY),
            )
            // Crisp sun disc.
            drawCircle(
                color = sunCoreColor,
                radius = sunRadius,
                center = Offset(sunX, sunY),
            )
        } else {
            // Night sky shows a calm pale crescent near the top-right quarter.
            val moonCenter = Offset(width * 0.72f, horizonY * 0.34f)
            val moonRadius = 14.dp.toPx()
            drawCircle(
                color = MoonLight.copy(alpha = 0.90f),
                radius = moonRadius,
                center = moonCenter,
            )
            drawCircle(
                color = lerp(topColor, bottomColor, 0.30f),
                radius = moonRadius * 0.88f,
                center = Offset(moonCenter.x + moonRadius * 0.42f, moonCenter.y - moonRadius * 0.16f),
            )
        }

        // Clean horizon blend into the flat background beneath the sky.
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    horizonFadeColor,
                ),
                startY = horizonY,
                endY = height,
            ),
            topLeft = Offset(0f, horizonY),
            size = androidx.compose.ui.geometry.Size(width, height - horizonY),
        )
    }
}
