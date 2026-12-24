package com.aritxonly.bdfun.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import com.aritxonly.teakui.LocalTeakThemeMode
import com.aritxonly.teakui.ThemeMode
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 动画层每侧预留的阴影空间；低于这个值时 dropShadow 的 RenderNode 会被方形边界裁掉。 */
internal val DiscShadowRoom = 40.dp

@Composable
internal fun DiscSurface(runtime: DiscRuntime, visual: DiscVisual, modifier: Modifier, outerSize: Dp? = null, handleGestures: Boolean = true) {
    val interactiveMaterial = LocalTeakThemeMode.current in setOf(ThemeMode.Color, ThemeMode.Origin) && !com.aritxonly.teakui.theme.TeakUiStyle.isClassic
    Box(modifier = modifier.size(outerSize ?: (runtime.size + 16.dp)), contentAlignment = Alignment.Center) {
        if (visual.breathEnabled) DiscBreathGlow(visual, runtime.ui)
        // 拖拽/退出时位移和淡出必须放在放大的图层上：阴影画在 52dp 唱片节点上可以溢出节点，
        // 但一旦同一节点带 graphicsLayer，RenderNode 的方形边界会把阴影裁成方块。
        Box(
            modifier = Modifier
                .requiredSize(runtime.size + DiscShadowRoom * 2)
                .graphicsLayer {
                    translationX = visual.dragX
                    translationY = visual.dragY - visual.exitProgress * 26.dp.toPx()
                    alpha = 1f - visual.exitProgress
                    scaleX = if (!interactiveMaterial && runtime.ui.pressed) 0.96f else 1f
                    scaleY = if (!interactiveMaterial && runtime.ui.pressed) 0.96f else 1f
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(runtime.size)
                    .then(runtime.oneTake.modifier)
                    .then(if (handleGestures) Modifier.discPointerInput(runtime, interactiveMaterial) else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                DiscRecord(runtime, visual)
            }
        }
    }
}

@Composable
private fun DiscBreathGlow(visual: DiscVisual, ui: DiscPresentationStateHolder) {
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = 1f - visual.exitProgress },
    ) {
        // 光圈比唱片外壳更大，允许画到 70dp 盒子之外，浅色背景下也能看出光晕在呼吸。
        val breath = (0.5f + 0.5f * kotlin.math.sin(ui.breathPhase * 2f * kotlin.math.PI.toFloat())).coerceIn(0f, 1f)
        val glowRadius = this.size.minDimension * (0.58f + 0.10f * breath)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    visual.breathTint.copy(alpha = 0.30f * breath),
                    visual.breathTint.copy(alpha = 0.72f * (0.30f + 0.70f * breath)),
                    visual.breathTint.copy(alpha = 0.20f * breath),
                    Color.Transparent,
                ),
                center = center,
                radius = glowRadius,
            ),
            radius = glowRadius,
            center = center,
        )
    }
}
