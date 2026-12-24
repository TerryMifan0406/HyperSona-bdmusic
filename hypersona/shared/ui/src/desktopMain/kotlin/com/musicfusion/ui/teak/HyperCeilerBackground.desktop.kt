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

@Composable
actual fun HyperCeilerAboutBackground(
    modifier: Modifier,
    darkTheme: Boolean,
    tablet: Boolean,
    animated: Boolean,
) {
    if (animated) {
        val transition = rememberInfiniteTransition(label = "hyperceiler_desktop_bg")
        val animatedTime by transition.animateFloat(
            initialValue = 0f,
            targetValue = 12f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 12_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "hyperceiler_desktop_time",
        )
        HyperCeilerDesktopCanvas(
            modifier = modifier,
            darkTheme = darkTheme,
            tablet = tablet,
            time = animatedTime,
        )
    } else {
        HyperCeilerDesktopCanvas(
            modifier = modifier,
            darkTheme = darkTheme,
            tablet = tablet,
            time = 0f,
        )
    }
}

@Composable
private fun HyperCeilerDesktopCanvas(
    modifier: Modifier,
    darkTheme: Boolean,
    tablet: Boolean,
    time: Float,
) {
    val points = floatArrayOf(0.8f, 0.2f, 1f, 0.8f, 0.9f, 1f, 0.2f, 0.9f, 1f, 0.2f, 0.2f, 1f)
    val darkColors = arrayOf(
        Color(0xFF3310E0),
        Color(0xFF9E36AB),
        Color(0xFF100FCA),
        Color(0xFF1C0BAD),
    )
    val lightColors = arrayOf(
        Color(0xFFFFE6F0),
        Color(0xFFE9ECFF),
        Color(0xFFFFBACB),
        Color(0xFFA3BAFF),
    )
    val colors = if (darkTheme) darkColors else lightColors
    val offset = if (tablet) 0.2f else 0.4f

    Canvas(modifier) {
        drawRect(
            brush = Brush.linearGradient(
                if (darkTheme) {
                    listOf(Color.Black, Color(0xFF080617), Color.Black)
                } else {
                    listOf(Color(0xFFF6F5FF), Color(0xFFFFFFFF), Color(0xFFFFF4F8))
                },
            ),
        )
        val top = size.height * if (tablet) 0.36f else 0.43f
        points.toList().chunked(3).forEachIndexed { index, point ->
            val x = (point[0] + sin(time + point[1]) * offset) * size.width
            val y = top * (point[1] + cos(time + point[0]) * offset)
            val radius = size.maxDimension * 0.25f * point[2]
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        colors[index].copy(alpha = if (darkTheme) 0.42f else 0.32f),
                        Color.Transparent,
                    ),
                    center = Offset(x, y),
                    radius = radius,
                ),
                radius = radius,
                center = Offset(x, y),
            )
        }
    }
}
