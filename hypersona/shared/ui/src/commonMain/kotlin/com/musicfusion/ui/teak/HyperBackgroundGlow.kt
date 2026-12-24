package com.musicfusion.ui.teak

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kotlin.math.cos
import kotlin.math.sin

/** 三个缓慢漂浮的柔光球背景，用于低干扰的整页背景氛围。 */
@Composable
fun HyperBackgroundGlow(
    modifier: Modifier = Modifier,
    darkTheme: Boolean,
    animated: Boolean = true,
) {
    val phase = if (animated) {
        val transition = rememberInfiniteTransition(label = "hyper_background_glow")
        transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(24_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "hyper_background_glow_phase",
        )
    } else null
    val colors = if (darkTheme) {
        listOf(Color(0xFF536FFF), Color(0xFFC05AEF), Color(0xFF25BCEB))
    } else {
        listOf(Color(0xFFFFA9C8), Color(0xFF9DAFFF), Color(0xFF79D7EF))
    }
    Canvas(modifier) {
        drawRect(if (darkTheme) Color(0xFF101116) else Color(0xFFF7F7FA))
        val t = phase?.value ?: 0f
        val centers = listOf(
            Offset(size.width * (0.20f + 0.035f * sin(t)), size.height * (0.22f + 0.025f * cos(t))),
            Offset(
                size.width * (0.82f + 0.035f * sin(t + 2.1f)),
                size.height * (0.38f + 0.03f * cos(t + 1.4f)),
            ),
            Offset(
                size.width * (0.46f + 0.04f * sin(t + 4.2f)),
                size.height * (0.88f + 0.025f * cos(t + 3.1f)),
            ),
        )
        val radius = size.maxDimension * 0.48f
        centers.forEachIndexed { index, center ->
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        colors[index].copy(alpha = if (darkTheme) 0.28f else 0.32f),
                        colors[index].copy(alpha = if (darkTheme) 0.12f else 0.15f),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = radius,
                ),
                center = center,
                radius = radius,
            )
        }
    }
}
