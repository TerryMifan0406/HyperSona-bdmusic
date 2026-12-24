package com.musicfusion.ui.teak

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp

actual class TeakBackdropHandle internal constructor() {
    actual val isSupported: Boolean get() = false
}

@Composable
actual fun rememberTeakBackdropHandle(): TeakBackdropHandle =
    remember { TeakBackdropHandle() }

actual fun Modifier.teakBackdropSource(backdrop: TeakBackdropHandle): Modifier = this

@Composable
actual fun Modifier.teakProgressiveBlur(backdrop: TeakBackdropHandle): Modifier = this

@Composable
actual fun Modifier.teakTextureBlur(
    backdrop: TeakBackdropHandle,
    shape: Shape,
    colors: TeakColors,
    blurRadius: Dp,
    glassRadius: Dp?,
    glassRole: TeakGlassRole,
): Modifier = this

