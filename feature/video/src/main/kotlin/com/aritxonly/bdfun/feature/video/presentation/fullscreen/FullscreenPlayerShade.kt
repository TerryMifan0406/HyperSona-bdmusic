package com.aritxonly.bdfun.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal const val PortraitPanelShadeFraction = 0.45f

internal fun Modifier.fullscreenPlayerShade(
    portrait: Boolean,
    activePanel: FullscreenPanel,
    controlsOpacity: () -> Float,
    panelOpacity: () -> Float,
): Modifier = drawWithCache {
    val topHeight = (if (portrait) 80.dp else 117.dp).toPx()
    val bottomHeight = (if (portrait) 270.dp else 124.dp).toPx()
    val screenHeight = size.height.coerceAtLeast(1f)
    val bandHeight = (topHeight + bottomHeight).div(0.9f).coerceAtLeast(screenHeight)
    val top = topHeight / bandHeight
    val bottom = bottomHeight / bandHeight
    val controls = Brush.verticalGradient(
        0f to Color.Black.copy(alpha = 0.62f),
        top * (if (portrait) 0.75f else 0.5f) to Color.Black.copy(alpha = if (portrait) 0.42f else 0.25f),
        top to Color.Transparent,
        (1f - bottom).coerceAtLeast(top) to Color.Transparent,
        1f - bottom * (1f - bottomShadeMidpoint(portrait)) to bottomShadeMidColor(portrait),
        1f to BottomShadeEndColor,
    )
    val panel = if (portrait && activePanel != FullscreenPanel.Comments) {
        Brush.verticalGradient(
            0.25f to Color.Transparent,
            0.45f to Color.Black.copy(alpha = 0.25f),
            (1f - PortraitPanelShadeFraction) to Color.Black.copy(alpha = 0.74f),
            0.68f to Color.Black.copy(alpha = 0.95f),
            1f to Color.Black,
        )
    } else {
        val fadeWidth = 34.dp.toPx()
        val shadeWidth = fullscreenSidePanelWidth(activePanel, size.width.toDp()).toPx() + fadeWidth
        val panelEdge = (fadeWidth / shadeWidth).coerceAtMost(0.4f)
        // 横屏画质/倍速这类紧凑二级菜单面积小，原透明度下压不住播放器画面，单独加深。
        val compact = activePanel.isCompactSidePanel()
        Brush.horizontalGradient(
            0f to Color.Transparent,
            panelEdge to Color.Black.copy(alpha = if (compact) 0.72f else 0.59f),
            0.55f to Color.Black.copy(alpha = if (compact) 0.85f else 0.77f),
            1f to Color.Black.copy(alpha = if (compact) 0.92f else 0.87f),
            startX = size.width - shadeWidth,
            endX = size.width,
        )
    }
    val bounds = Rect(Offset.Zero, size)
    val shadePaint = Paint()
    onDrawBehind {
        val outgoing = controlsOpacity()
        val incoming = panelOpacity()
        if (outgoing > 0f && incoming > 0f) {
            // 两份遮罩先在透明层内按比例相加，避免叠盖造成中途突然变亮。
            val canvas = drawContext.canvas
            canvas.saveLayer(bounds, shadePaint)
            drawRect(controls, alpha = outgoing)
            drawRect(panel, alpha = incoming, blendMode = BlendMode.Plus)
            canvas.restore()
        } else if (incoming > 0f) {
            drawRect(panel, alpha = incoming)
        } else if (outgoing > 0f) {
            drawRect(controls, alpha = outgoing)
        }
    }
}

private val BottomShadeEndColor = Color.Black.copy(alpha = 0.82f)
private fun bottomShadeMidpoint(portrait: Boolean): Float = if (portrait) 0.25f else 0.45f
private fun bottomShadeMidColor(portrait: Boolean): Color = Color.Black.copy(alpha = if (portrait) 0.44f else 0.35f)

internal fun FullscreenPanel.isCompactSidePanel(): Boolean = this == FullscreenPanel.Speed ||
    this == FullscreenPanel.Quality || this == FullscreenPanel.Cache || this == FullscreenPanel.Subtitles

internal fun fullscreenSidePanelWidth(panel: FullscreenPanel, available: Dp): Dp = when {
    panel == FullscreenPanel.Comments -> (available * 0.44f).coerceIn(minOf(400.dp, available), available)
    panel.isCompactSidePanel() -> minOf(252.dp, available * 0.72f)
    else -> (available * 0.41f).coerceIn(minOf(360.dp, available), available)
}
