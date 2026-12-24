package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import androidx.compose.runtime.collectAsState
import com.aritxonly.teakui.LocalTeakThemeMode
import com.aritxonly.teakui.ThemeMode

@Composable
internal fun BackgroundPlayDisc(settings: SettingsBindings, dependencies: DiscDependencies,
    modifier: Modifier = Modifier, size: Dp = 54.dp, outerSize: Dp? = null,
    breathEnabled: Boolean = true, externalGestureOwner: DiscTapTarget? = null,
    onOpenFallback: (VideoItem) -> Unit) {
    val runtime = rememberDiscRuntime(settings, dependencies, size, onOpenFallback)
    if (externalGestureOwner != null) {
        DisposableEffect(externalGestureOwner, runtime.openOriginal) {
            val open = runtime.openOriginal
            externalGestureOwner.openOriginal = open
            onDispose {
                if (externalGestureOwner.openOriginal === open) externalGestureOwner.openOriginal = null
            }
        }
    }
    DiscLifecycleEffects(runtime)
    val motion = rememberDiscMotion(runtime)
    DiscExitEffect(runtime)
    val showBreath = breathEnabled && settings.discBreathEnabled
    DiscCoverEffects(runtime, sampleTint = showBreath && settings.discBreathCoverColor)
    DiscPlaybackEffects(runtime, breathe = showBreath && runtime.session.playing)
    val visual = rememberDiscVisual(runtime, motion, showBreath && runtime.session.playing)
    DiscSurface(runtime, visual, modifier, outerSize, handleGestures = externalGestureOwner == null)
}

@Composable
private fun rememberDiscRuntime(settings: SettingsBindings, dependencies: DiscDependencies, size: Dp,
    onOpenFallback: (VideoItem) -> Unit): DiscRuntime {
    val context = LocalContext.current
    val oneTake = rememberOneTakeAnchor()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val radiusPx = with(density) { size.toPx() / 2f }
    val ui = remember { DiscPresentationStateHolder(dependencies.playback.state.value.cover) }
    val projection = remember(dependencies.playback) { observeDiscPlayback(dependencies.playback.state) }
    val initial = remember(dependencies.playback) {
        val snapshot = dependencies.playback.state.value
        DiscPlaybackState(snapshot.cover, snapshot.playback.playing)
    }
    val session by projection.collectAsState(initial)
    // ColorOS / OriginOS 的唱片不要黑胶纹路，封面略放大。
    val coverFraction = discCoverFraction(LocalTeakThemeMode.current)
    val coverPx = with(density) { (size * coverFraction).roundToPx() }
    val geometry = remember(density) { density.discGestureGeometry() }
    return remember(settings, dependencies, size, ui, scope, context, oneTake, coverPx, geometry, session, onOpenFallback) {
        DiscRuntime(settings, dependencies, size, ui, scope, context, oneTake, coverPx, geometry, session) {
            val base = dependencies.playback.video
            if (base != null) {
                val target = base.copy(
                    extras = base.extras.copy(
                        startPositionMs = dependencies.playback.positionMs.coerceAtLeast(0L),
                    ),
                )
                oneTake.open(context, target, radiusPx) { onOpenFallback(target) }
            }
        }
    }
}

@Composable
private fun rememberDiscMotion(runtime: DiscRuntime): DiscMotion {
    val ui = runtime.ui
    return DiscMotion(
        rememberSpringFloat(ui.dragTarget.x, stiffness = 520f, damping = 28f),
        rememberSpringFloat(ui.dragTarget.y, stiffness = 520f, damping = 28f),
        rememberManualProgress(if (ui.exiting) 1f else 0f, 240f),
    )
}

@Composable
private fun rememberDiscVisual(runtime: DiscRuntime, motion: DiscMotion, breathe: Boolean): DiscVisual {
    val ui = runtime.ui
    val blurProgress = rememberManualProgress(target = if (ui.exiting || ui.pressed || ui.longPressActive) 1f else 0f,
        durationMs = 140f)
    val changingCover by remember(ui) { androidx.compose.runtime.derivedStateOf { ui.coverBlur > 0.01f } }
    val glassBlurDp = if (changingCover) 0f else blurProgress * 3f
    return DiscVisual(motion.dragX, motion.dragY, motion.exitProgress, glassBlurDp, breathe,
        if (runtime.settings.discBreathCoverColor) ui.coverTintColor else Color.White)
}
