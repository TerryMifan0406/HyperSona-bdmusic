package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.icons.AppGlyph

@Composable
internal fun MetricGlyph(
    play: Boolean,
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    size: androidx.compose.ui.unit.Dp = 13.dp,
) {
    AppGlyph(if (play) teakIcons.drawables.SquarePlay else teakIcons.drawables.SquareText, color, modifier = modifier, size = size)
}
