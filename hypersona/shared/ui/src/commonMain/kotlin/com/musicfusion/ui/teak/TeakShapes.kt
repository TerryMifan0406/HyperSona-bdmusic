package com.musicfusion.ui.teak

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.min

/**
 * TeakUI 的连续曲率圆角。
 *
 * 原实现依赖 Miuix 的 `addSquircleRect`。KMP common 没有该 API，
 * 这里用四段三次贝塞尔近似同一轮廓：控制点向角外展开，曲率在直线段与圆角之间连续过渡。
 */
data class TeakContinuousCornerShape(private val radius: Dp) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        if (size.width <= 0f || size.height <= 0f) {
            return Outline.Rectangle(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height))
        }
        val r = min(with(density) { radius.toPx() }, min(size.width, size.height) / 2f)
        if (r <= 0f) return Outline.Rectangle(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height))
        val path = Path().apply {
            addContinuousRect(size.width, size.height, r)
        }
        return Outline.Generic(path)
    }
}

private fun Path.addContinuousRect(width: Float, height: Float, radius: Float) {
    // 0.45 而不是圆弧近似的 0.5523：角部先收得更快，接近 HyperOS 的 squircle。
    val c = 0.45f * radius
    moveTo(radius, 0f)
    lineTo(width - radius, 0f)
    cubicTo(width - c, 0f, width, c, width, radius)
    lineTo(width, height - radius)
    cubicTo(width, height - c, width - c, height, width - radius, height)
    lineTo(radius, height)
    cubicTo(c, height, 0f, height - c, 0f, height - radius)
    lineTo(0f, radius)
    cubicTo(0f, c, c, 0f, radius, 0f)
    close()
}

object TeakShapes {
    @Composable
    fun card(): Shape = TeakContinuousCornerShape(LocalTeakRadius.current.card.dp)

    @Composable
    fun artwork(): Shape = TeakContinuousCornerShape(LocalTeakRadius.current.artwork.dp)

    @Composable
    fun artworkLarge(): Shape = TeakContinuousCornerShape(LocalTeakRadius.current.artworkLarge.dp)

    @Composable
    fun sheet(): Shape = TeakContinuousCornerShape(LocalTeakRadius.current.sheet.dp)

    @Composable
    fun dialog(): Shape = TeakContinuousCornerShape(LocalTeakRadius.current.dialog.dp)

    @Composable
    fun control(): Shape = TeakContinuousCornerShape(LocalTeakRadius.current.control.dp)

    fun pill(): Shape = TeakContinuousCornerShape(999.dp)
}

/**
 * TeakUI 柔光玻璃的静态近似：
 * `TeakGlassSurface` 的 72% 中性染色 + 顶部柔光 + 0.5dp 边缘高光 + Deadliner 三段阴影。
 *
 * 原组件会用 Miuix `textureBlur` 实时采样背景；Miuix 是 Android-only 且锁定
 * Compose 1.13.0-rc01，不能进入本项目的 KMP common 层。这里保留同一套
 * 颜色、透明度、边缘和高光配方，用染色而非实时模糊，桌面与 Android 表现一致。
 */
@Composable
fun Modifier.teakGlass(
    shape: Shape,
    colors: TeakColors,
    tint: Color = colors.glassTint,
    shadowElevation: Dp = if (colors.isDark) 11.dp else 10.dp,
    border: Boolean = true,
    clipContent: Boolean = true,
    glassRadius: Dp? = null,
    glassRole: TeakGlassRole = TeakGlassRole.Control,
    sampleBackdrop: Boolean = true,
    blurRadius: Dp? = null,
): Modifier {
    var modifier = this
    if (shadowElevation > 0.dp) {
        modifier = modifier.shadow(shadowElevation, shape, clip = false)
    }
    if (clipContent) modifier = modifier.clip(shape)
    val samplesBackdrop = !LocalTeakBackdropSamplingDisabled.current && sampleBackdrop && LocalTeakBackdrop.current?.isSupported == true
    if (!LocalTeakBackdropSamplingDisabled.current && sampleBackdrop) {
        LocalTeakBackdrop.current?.let { backdrop ->
            modifier = modifier.teakTextureBlur(
                backdrop = backdrop,
                shape = shape,
                colors = colors,
                blurRadius = blurRadius ?: when {
                    glassRole == TeakGlassRole.FloatingBar -> 36.dp
                    glassRole == TeakGlassRole.Popup -> 40.dp
                    colors.isDark -> 9.dp
                    else -> 8.dp
                },
                glassRadius = glassRadius,
                glassRole = glassRole,
            )
        }
    }
    val visibleTint = if (samplesBackdrop && (glassRadius != null || glassRole == TeakGlassRole.FloatingBar)) {
        // Keep the sampled image visible. The blur and refraction are the body of the
        // material; tint only supplies a neutral lift over the sampled pixels.
        tint.copy(alpha = min(tint.alpha, if (colors.isDark) 0.42f else 0.34f))
    } else {
        tint
    }
    modifier = modifier
        .background(visibleTint, shape)
        .background(
            Brush.verticalGradient(
                0f to colors.glassHighlight.copy(alpha = colors.glassHighlight.alpha * 0.38f),
                0.42f to Color.Transparent,
                1f to Color.Transparent,
            ),
        )
        .background(
            Brush.linearGradient(
                0f to Color.Transparent,
                0.24f to colors.glassHighlight.copy(alpha = colors.glassHighlight.alpha * 0.16f),
                0.46f to Color.Transparent,
                0.78f to Color.Transparent,
                1f to colors.glassEdge.copy(alpha = colors.glassEdge.alpha * 0.10f),
            ),
        )
    if (border) {
        modifier = modifier.border(0.5.dp, colors.glassEdge.copy(alpha = colors.glassEdge.alpha * 0.58f), shape)
    }
    return modifier
}

/** 内容控件的静态柔光底板；用于圆钮、底栏和播放控件。 */
@Composable
fun Modifier.teakGlassControl(
    shape: Shape,
    colors: TeakColors,
    elevation: Dp = if (colors.isDark) 9.dp else 7.dp,
): Modifier = teakGlass(
    shape = shape,
    colors = colors,
    shadowElevation = elevation,
    glassRadius = 999.dp,
    glassRole = TeakGlassRole.Control,
    blurRadius = 20.dp,
)
