package com.musicfusion.ui.teak

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** bdFun TeakGlassSurface 的 HyperSona 适配入口。 */
@Composable
fun TeakGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = TeakShapes.pill(),
    materialAlpha: Float = 1f,
    flatBackgroundAlpha: Float = TeakGlassDefaults.flatBackgroundAlpha(),
    shadowElevation: Dp = 6.dp,
    glassRole: TeakGlassRole = TeakGlassRole.FloatingBar,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = LocalTeakColors.current
    val alpha = materialAlpha.coerceIn(0f, 1f)
    val flatAlpha = flatBackgroundAlpha.coerceIn(0f, 1f) * (1f - alpha)
    Box(
        modifier = modifier
            .clip(shape)
            .teakGlass(
                shape = shape,
                colors = colors,
                tint = colors.glassTint,
                shadowElevation = shadowElevation,
                glassRadius = 999.dp,
                glassRole = glassRole,
                sampleBackdrop = true,
            ),
        contentAlignment = contentAlignment,
    ) {
        if (flatAlpha > 0.001f) {
            Box(
                Modifier
                    .matchParentSize()
                    .graphicsLayer { this.alpha = flatAlpha }
                    .background(colors.surfaceContainer, shape),
            )
        }
        content()
    }
}

object TeakGlassDefaults {
    @Composable
    fun flatBackgroundAlpha(): Float = if (LocalTeakColors.current.isDark) 0.96f else 0.90f
}
