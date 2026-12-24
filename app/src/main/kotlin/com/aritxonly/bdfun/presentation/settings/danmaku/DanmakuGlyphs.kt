package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.icons.AppGlyph

internal enum class DmIconKind { Fixed, Scroll, Color, Advanced, Count }

@Composable
internal fun DmTypeGlyph(kind: DmIconKind, tint: Color) {
    val icon = when (kind) {
        DmIconKind.Fixed -> teakIcons.drawables.Captions
        DmIconKind.Scroll -> teakIcons.drawables.ArrowLeftRight
        DmIconKind.Color -> teakIcons.drawables.Palette
        DmIconKind.Advanced -> teakIcons.drawables.GraphStar
        DmIconKind.Count -> teakIcons.drawables.LampCeiling
    }
    AppGlyph(icon, tint, size = 22.dp)
}
