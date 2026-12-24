package com.musicfusion.ui.teak

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp

/** Opaque handle to the platform backdrop sampler. */
expect class TeakBackdropHandle {
    val isSupported: Boolean
}

@Composable
expect fun rememberTeakBackdropHandle(): TeakBackdropHandle

/** Marks the subtree glass surfaces are allowed to sample. */
expect fun Modifier.teakBackdropSource(backdrop: TeakBackdropHandle): Modifier

@Composable
expect fun Modifier.teakProgressiveBlur(backdrop: TeakBackdropHandle): Modifier

enum class TeakGlassRole {
    Control,
    FloatingBar,
    Popup,
}

/**
 * 弹出菜单过渡档位。默认值完整保留 Miuix HyperPopupWindow 的弹出动画；
 * 关闭只保留淡入淡出；隐藏则立即出现。该值同时用于首次引导配置页与关于页。
 */
enum class TeakPopupMotionMode {
    Default,
    Off,
    Hidden,
}

val LocalTeakPopupMotionMode = compositionLocalOf { TeakPopupMotionMode.Default }

/** Android uses Miuix texture blur; desktop returns this modifier unchanged. */
@Composable
expect fun Modifier.teakTextureBlur(
    backdrop: TeakBackdropHandle,
    shape: Shape,
    colors: TeakColors,
    blurRadius: Dp,
    glassRadius: Dp? = null,
    glassRole: TeakGlassRole = TeakGlassRole.Control,
): Modifier

internal val LocalTeakBackdrop = staticCompositionLocalOf<TeakBackdropHandle?> { null }
internal val LocalTeakBackdropSamplingDisabled = staticCompositionLocalOf { false }
internal val LocalTeakBackdropEnabled = staticCompositionLocalOf { true }

@Composable
fun TeakBackdropProvider(
    enabled: Boolean = true,
    isolated: Boolean = false,
    content: @Composable (TeakBackdropHandle) -> Unit,
) {
    val parentBackdrop = LocalTeakBackdrop.current
    val materialEnabled = enabled && LocalTeakBackdropEnabled.current
    TeakGlassRuntimeDiagnostics.materialEnabled = materialEnabled
    if (parentBackdrop != null && !isolated) {
        content(parentBackdrop)
    } else {
        val backdrop = rememberTeakBackdropHandle()
        CompositionLocalProvider(
            LocalTeakBackdrop provides backdrop,
            LocalTeakBackdropEnabled provides materialEnabled,
            LocalTeakBackdropSamplingDisabled provides !materialEnabled,
        ) {
            content(backdrop)
        }
    }
}

@Composable
fun TeakNoBackdropSampling(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalTeakBackdropSamplingDisabled provides true) {
        content()
    }
}

/** 弹窗等独立窗口需要重新允许采样已录制的 backdrop，避免继承源页面的递归保护。 */
@Composable
fun TeakBackdropSamplingEnabled(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalTeakBackdropSamplingDisabled provides false) {
        content()
    }
}

@Composable
fun TeakBackdropSourceHost(
    backdrop: TeakBackdropHandle?,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val sourceAlreadyRecording = LocalTeakBackdropSamplingDisabled.current
    TeakNoBackdropSampling {
        Box(
            modifier = if (backdrop != null && !sourceAlreadyRecording) {
                modifier.teakBackdropSource(backdrop)
            } else {
                modifier
            },
            content = content,
        )
    }
}

