package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.icons.AppGlyph

@Composable
internal fun DanmakuLikeGlyph(liked: Boolean, tint: Color, @Suppress("UNUSED_PARAMETER") outlineInset: Dp, size: Dp = 15.dp) {
    AppGlyph(teakIcons.drawables.like(liked), tint, size = size)
}
