package com.musicfusion.ui.teak

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.draw.blur
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * The clicked search control expands into a page while the home recedes.
 * All per-frame state is read in the layer; no full-screen blur pass is needed.
 */
object TeakSearchTransitionDefaults {
    val ContentLift = 106.dp
    const val UnderlayAlphaMs = 150
    const val ForegroundAlphaMs = 220
    const val ForegroundAlphaDelayMs = 0
    const val SpringDampingRatio = 0.97f
    const val SpringStiffness = 247f
    const val LargeTitleShrink = 0.16f

    fun springSpec(): SpringSpec<Float> = spring(
        dampingRatio = SpringDampingRatio,
        stiffness = SpringStiffness,
    )
}

@Stable
class TeakSearchTransitionState internal constructor() {
    internal val progress = Animatable(0f, visibilityThreshold = 0.001f)
    internal val underlayAlpha = Animatable(1f, visibilityThreshold = 0.001f)
    internal val underlayBlur = Animatable(0f, visibilityThreshold = 0.001f)
    internal val foregroundAlpha = Animatable(0f, visibilityThreshold = 0.001f)

    var foregroundVisible by mutableStateOf(false)
        private set

    suspend fun open() {
        foregroundVisible = true
        coroutineScope {
            launch {
                underlayAlpha.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(
                        durationMillis = TeakSearchTransitionDefaults.UnderlayAlphaMs,
                        easing = LinearEasing,
                    ),
                )
            }
            launch {
                underlayBlur.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = TeakSearchTransitionDefaults.UnderlayAlphaMs,
                        easing = LinearEasing,
                    ),
                )
            }
            launch {
                foregroundAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = 320,
                        delayMillis = TeakSearchTransitionDefaults.ForegroundAlphaDelayMs,
                        easing = LinearEasing,
                    ),
                )
            }
            progress.animateTo(
                targetValue = 1f,
                animationSpec = TeakSearchTransitionDefaults.springSpec(),
            )
        }
    }

    suspend fun close() {
        coroutineScope {
            launch {
                underlayAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = TeakSearchTransitionDefaults.UnderlayAlphaMs,
                        easing = LinearEasing,
                    ),
                )
            }
            launch {
                underlayBlur.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(
                        durationMillis = TeakSearchTransitionDefaults.UnderlayAlphaMs,
                        easing = LinearEasing,
                    ),
                )
            }
            launch {
                foregroundAlpha.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(
                        durationMillis = TeakSearchTransitionDefaults.ForegroundAlphaMs,
                        easing = LinearEasing,
                    ),
                )
            }
            progress.animateTo(
                targetValue = 0f,
                animationSpec = TeakSearchTransitionDefaults.springSpec(),
            )
        }
        foregroundVisible = false
    }

    suspend fun showImmediately() {
        foregroundVisible = true
        progress.snapTo(1f)
        underlayAlpha.snapTo(0f)
        underlayBlur.snapTo(1f)
        foregroundAlpha.snapTo(1f)
    }

    suspend fun hideImmediately() {
        progress.snapTo(0f)
        underlayAlpha.snapTo(1f)
        underlayBlur.snapTo(0f)
        foregroundAlpha.snapTo(0f)
        foregroundVisible = false
    }
}

@Composable
fun rememberTeakSearchTransitionState(): TeakSearchTransitionState =
    remember { TeakSearchTransitionState() }

/**
 * Keeps the underlying page composed until the search foreground has fully
 * entered. Closing reverses the same layers, so the outgoing search page never
 * disappears before its motion finishes.
 */
@Composable
fun TeakSearchTransitionLayout(
    state: TeakSearchTransitionState,
    modifier: Modifier = Modifier,
    anchor: Rect = Rect.Zero,
    base: @Composable BoxScope.() -> Unit,
    foreground: @Composable BoxScope.() -> Unit,
) {
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val active = LocalTeakNavigationActive.current
    val underlayBlurRadius = with(LocalDensity.current) { 50f.toDp() }
    Box(modifier.fillMaxSize().onSizeChanged { viewport = it }) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .teakSearchUnderlay(
                    progress = { state.progress.value },
                    alpha = { state.underlayAlpha.value },
                    blurProgress = { state.underlayBlur.value },
                    blurRadius = underlayBlurRadius,
                ),
        ) {
            CompositionLocalProvider(LocalTeakNavigationActive provides (active && !state.foregroundVisible)) {
                base()
            }
        }
        if (state.foregroundVisible) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val reveal = state.progress.value.coerceIn(0f, 1f)
                        if (anchor.width > 0f && viewport.width > 0 && viewport.height > 0) {
                            transformOrigin = TransformOrigin(0f, 0f)
                            val width = anchor.width + (viewport.width - anchor.width) * reveal
                            val height = anchor.height + (viewport.height - anchor.height) * reveal
                            val scale = width / viewport.width
                            scaleX = scale
                            scaleY = scale
                            translationX = anchor.left * (1f - reveal)
                            translationY = anchor.top * (1f - reveal)
                            val radius = minOf(anchor.width, anchor.height) * 0.5f * (1f - reveal) / scale
                            shape = object : androidx.compose.ui.graphics.Shape {
                                override fun createOutline(size: androidx.compose.ui.geometry.Size,
                                    layoutDirection: androidx.compose.ui.unit.LayoutDirection,
                                    density: androidx.compose.ui.unit.Density): Outline = Outline.Rounded(
                                        RoundRect(0f, 0f, size.width, height / scale, CornerRadius(radius)),
                                    )
                            }
                            clip = reveal < 0.999f
                        } else {
                            translationY = (1f - reveal) * TeakSearchTransitionDefaults.ContentLift.toPx()
                        }
                        alpha = if (anchor.width > 0f) (reveal / 0.12f).coerceIn(0f, 1f)
                            else state.foregroundAlpha.value.coerceIn(0f, 1f)
                    },
            ) {
                CompositionLocalProvider(LocalTeakNavigationActive provides active) { foreground() }
            }
        }
    }
}

internal fun Modifier.teakSearchUnderlay(
    progress: () -> Float,
    alpha: () -> Float,
    blurProgress: () -> Float = progress,
    blurRadius: androidx.compose.ui.unit.Dp = 50.dp,
): Modifier {
    return this
        .blur(blurRadius * blurProgress().coerceIn(0f, 1f))
        .graphicsLayer {
            val p = progress().coerceIn(0f, 1f)
            translationY = -TeakSearchTransitionDefaults.ContentLift.toPx() * p
            scaleX = 1f
            scaleY = 1f
            this.alpha = alpha().coerceIn(0f, 1f)
            transformOrigin = TransformOrigin(0.5f, 0.42f)
        }
}
