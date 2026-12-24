package com.musicfusion.ui.teak

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.core.spring
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text

const val TeakPageSwitchDurationMs = 300

val TeakPageSwitchEasing: Easing = Easing { t ->
    val left = 1f - t
    1f - left * left * left
}

fun TeakPageSwitchSpec(): FiniteAnimationSpec<Float> =
    spring(dampingRatio = 0.92f, stiffness = 430f)

@Composable
fun TeakPageSwitchHost(
    targetKey: Any?,
    modifier: Modifier = Modifier,
    content: @Composable AnimatedContentScope.(Any?) -> Unit,
) {
    val active = LocalTeakNavigationActive.current
    AnimatedContent(
        targetState = targetKey,
        modifier = modifier,
        transitionSpec = {
            slideInHorizontally(
                animationSpec = spring(dampingRatio = 0.92f, stiffness = 430f),
                initialOffsetX = { width -> directionForPageSwitch(initialState, targetState) * width },
            ).togetherWith(
                slideOutHorizontally(
                    animationSpec = spring(dampingRatio = 0.92f, stiffness = 430f),
                    targetOffsetX = { width -> -directionForPageSwitch(initialState, targetState) * width },
                ),
            )
        },
        label = "teak_page_switch",
    ) { destination ->
        CompositionLocalProvider(LocalTeakNavigationActive provides (active && destination == targetKey)) {
            content(destination)
        }
    }
}

private fun directionForPageSwitch(initial: Any?, target: Any?): Int =
    if (initial is Enum<*> && target is Enum<*> && initial::class == target::class &&
        target.ordinal < initial.ordinal
    ) -1 else 1

/** Directional content transition for pages selected from a top tab row. */
@Composable
fun TeakTabSwitchHost(
    selected: Int,
    modifier: Modifier = Modifier,
    content: @Composable (Int) -> Unit,
) {
    AnimatedContent(
        targetState = selected,
        modifier = modifier,
        transitionSpec = {
            val direction = if (targetState >= initialState) 1 else -1
            slideInHorizontally(
                animationSpec = spring(dampingRatio = 0.92f, stiffness = 430f),
                initialOffsetX = { it * direction },
            ).togetherWith(
                slideOutHorizontally(
                    animationSpec = spring(dampingRatio = 0.92f, stiffness = 430f),
                    targetOffsetX = { -it * direction },
                ),
            )
        },
        label = "teak_top_tab_switch",
    ) { page -> content(page) }
}

@Composable
fun TeakLoadingIndicator(
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    label: String? = null,
) {
    val colors = LocalTeakColors.current
    val transition = rememberInfiniteTransition(label = "teak_loading")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
        ),
        label = "teak_loading_rotation",
    )
    val pulse by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(650, easing = TeakPageSwitchEasing),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse,
        ),
        label = "teak_loading_pulse",
    )
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(Modifier.size(size)) {
            val radius = this.size.minDimension / 2f
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val ringRadius = radius * 0.64f
            drawArc(
                color = colors.onBackgroundVariant.copy(alpha = 0.22f),
                startAngle = 0f,
                sweepAngle = 300f,
                useCenter = false,
                topLeft = Offset(center.x - ringRadius, center.y - ringRadius),
                size = androidx.compose.ui.geometry.Size(ringRadius * 2f, ringRadius * 2f),
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
            )
            drawArc(
                color = colors.primary,
                startAngle = rotation,
                sweepAngle = 96f,
                useCenter = false,
                topLeft = Offset(center.x - ringRadius, center.y - ringRadius),
                size = androidx.compose.ui.geometry.Size(ringRadius * 2f, ringRadius * 2f),
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
            )
            val dotAngle = Math.toRadians((rotation + 210f).toDouble())
            drawCircle(
                color = colors.primary.copy(alpha = pulse),
                radius = 1.8.dp.toPx(),
                center = Offset(
                    center.x + kotlin.math.cos(dotAngle).toFloat() * ringRadius,
                    center.y + kotlin.math.sin(dotAngle).toFloat() * ringRadius,
                ),
            )
        }
        if (label != null) {
            Spacer(Modifier.height(7.dp))
            Text(
                text = label,
                color = colors.onBackgroundVariant,
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
fun TeakLoadingRow(
    label: String = "正在加载…",
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    verticalPadding: Dp = 34.dp,
) {
    Box(
        modifier = modifier.fillMaxWidth().padding(vertical = verticalPadding),
        contentAlignment = Alignment.Center,
    ) {
        TeakLoadingIndicator(size = size, label = label)
    }
}

@Composable
fun TeakSkeletonBlock(
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape = TeakContinuousCornerShape(20.dp),
) {
    val colors = LocalTeakColors.current
    val transition = rememberInfiniteTransition(label = "teak_skeleton")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
        ),
        label = "teak_skeleton_sweep",
    )
    Canvas(
        modifier = modifier,
    ) {
        val left = -size.width * 0.35f + progress * size.width * 1.7f
        val brush = androidx.compose.ui.graphics.Brush.linearGradient(
            colors = listOf(
                colors.surfaceContainerHigh,
                Color.White.copy(alpha = if (colors.isDark) 0.10f else 0.58f),
                colors.surfaceContainerHigh,
            ),
            start = Offset(left - size.width * 0.3f, 0f),
            end = Offset(left + size.width * 0.3f, 0f),
        )
        drawPath(
            path = androidx.compose.ui.graphics.Path().also {
                val outline = shape.createOutline(
                    size = androidx.compose.ui.geometry.Size(size.width, size.height),
                    layoutDirection = androidx.compose.ui.unit.LayoutDirection.Ltr,
                    density = this,
                )
                when (outline) {
                    is androidx.compose.ui.graphics.Outline.Generic -> it.addPath(outline.path)
                    else -> it.addRect(
                        androidx.compose.ui.geometry.Rect(
                            0f,
                            0f,
                            size.width,
                            size.height,
                        ),
                    )
                }
            },
            brush = brush,
        )
    }
}
