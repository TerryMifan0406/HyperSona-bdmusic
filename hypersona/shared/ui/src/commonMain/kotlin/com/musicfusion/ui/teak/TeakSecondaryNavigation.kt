package com.musicfusion.ui.teak

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/** Outgoing pages remain composed for motion, but must not handle Back. */
val LocalTeakNavigationActive = compositionLocalOf { true }
val LocalTeakTiltBackMotionEnabled = compositionLocalOf { true }

@Composable
expect fun TeakBackHandler(enabled: Boolean, onBack: () -> Unit)

@Composable
fun <T : Any> TeakSecondaryNavigationHost(
    destination: T?,
    base: @Composable () -> Unit,
    detail: @Composable (T) -> Unit,
) {
    var retained by remember { mutableStateOf(destination) }
    SideEffect { if (destination != null) retained = destination }
    val active = LocalTeakNavigationActive.current
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalTeakNavigationActive provides (active && destination == null)) {
            base()
        }
        TeakSecondaryPage(destination != null) {
            (destination ?: retained)?.let { detail(it) }
        }
    }
}

/** Retains secondary pages during reverse motion; state reads stay in the layer.
 * Perspective/settling inspired by HyperChanger, independently tuned for this app.
 */
@Composable
fun TeakSecondaryPage(visible: Boolean, content: @Composable () -> Unit) {
    val colors = LocalTeakColors.current
    val active = LocalTeakNavigationActive.current
    val tiltBackEnabled = LocalTeakTiltBackMotionEnabled.current
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(240)),
        exit = fadeOut(tween(240)),
    ) {
        val motion = transition.animateFloat(
            transitionSpec = { tween(320, easing = TeakPageSwitchEasing) },
            label = "secondary_perspective",
        ) { if (it == EnterExitState.Visible) 0f else 1f }
        Box(Modifier.fillMaxSize().graphicsLayer {
            val p = motion.value
            translationX = size.width * (if (tiltBackEnabled) 0.16f else 0.12f) * p
            scaleX = if (tiltBackEnabled) 1f - 0.06f * p else 1f
            scaleY = scaleX
            rotationY = if (tiltBackEnabled) -7f * p else 0f
            rotationZ = if (tiltBackEnabled) 0.8f * p else 0f
            cameraDistance = if (tiltBackEnabled) 24f * density else 1f
            transformOrigin = TransformOrigin(0.5f, 0.5f)
            shape = RoundedCornerShape((if (tiltBackEnabled) 28f * p else 0f).dp)
            clip = p > 0.001f
        }.background(colors.background)) {
            CompositionLocalProvider(LocalTeakNavigationActive provides (active && visible)) { content() }
        }
    }
}
