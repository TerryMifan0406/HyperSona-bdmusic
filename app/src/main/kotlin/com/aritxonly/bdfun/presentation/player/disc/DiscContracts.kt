package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.teakui.ThemeMode

internal class DiscDiagnostics(val onCreate: () -> Unit, val onDispose: () -> Unit, val log: (String) -> Unit)
internal class DiscDependencies(val playback: com.aritxonly.bdfun.core.application.BackgroundDiscPlayback, val diagnostics: DiscDiagnostics)
internal data class DiscGestureGeometry(val swipeThreshold: Float, val touchSlop: Float, val maxDragPx: Float)
internal fun Density.discGestureGeometry() = DiscGestureGeometry(
    swipeThreshold = 32.dp.toPx(), touchSlop = 8.dp.toPx(), maxDragPx = 8.dp.toPx(),
)

internal class DiscRuntime(
    val settings: SettingsBindings, val dependencies: DiscDependencies, val size: Dp,
    val ui: DiscPresentationStateHolder, val scope: kotlinx.coroutines.CoroutineScope,
    val context: android.content.Context, val oneTake: OneTakeAnchor, val coverPx: Int,
    val geometry: DiscGestureGeometry, val session: DiscPlaybackState,
    val openOriginal: () -> Unit,
)
internal fun discCoverFraction(mode: ThemeMode): Float =
    if (mode == ThemeMode.Color || mode == ThemeMode.Origin) 0.70f else 0.60f

internal fun discShowsGrooves(mode: ThemeMode): Boolean =
    mode != ThemeMode.Color && mode != ThemeMode.Origin
internal data class DiscMotion(val dragX: Float, val dragY: Float, val exitProgress: Float)
internal data class DiscVisual(
    val dragX: Float, val dragY: Float, val exitProgress: Float, val glassBlurDp: Float,
    val breathEnabled: Boolean, val breathTint: Color,
)

/** 堆叠槽拥有手势时，仍通过当前唱片的锚点打开原视频。 */
internal class DiscTapTarget {
    var openOriginal: (() -> Unit)? = null
}

internal const val DiscLongPressMillis = 380L
