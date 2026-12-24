package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.icons.teakBackIcon
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.icons.AppGlyph

@Composable
fun BackChevron(tint: Color = Color.White) {
    AppGlyph(teakBackIcon(), tint, size = 23.5.dp)
}

@Composable
internal fun MoreGlyph(tint: Color = Color.White) {
    AppGlyph(teakIcons.More, tint, size = 20.dp)
}

@Composable
internal fun CloseGlyph(tint: Color = Color.White.copy(alpha = 0.7f)) {
    AppGlyph(teakIcons.Close, tint, size = 18.dp)
}

/** 选中勾直接用 Miuix 的图标（Medium 字重和系统列表选中态一致），不再自绘。 */
@Composable
internal fun CheckGlyph(tint: Color = Color.White) {
    androidx.compose.material3.Icon(
        painter = androidx.compose.ui.graphics.vector.rememberVectorPainter(teakIcons.Ok),
        contentDescription = null,
        modifier = Modifier.size(16.dp),
        tint = tint,
    )
}

@Composable
internal fun ChevronRightGlyph(tint: Color = Color.White.copy(alpha = 0.4f)) {
    AppGlyph(teakIcons.ArrowRight, tint, size = 14.dp)
}

@Composable
internal fun HeadphoneGlyph(tint: Color = Color.White) {
    AppGlyph(teakIcons.drawables.Headphones, tint, size = 24.dp)
}

@Composable
internal fun PipGlyph(tint: Color = Color.White) {
    AppGlyph(teakIcons.drawables.PictureInPicture2, tint, size = 24.dp)
}

@Composable
internal fun CastGlyph(tint: Color = Color.White) {
    AppGlyph(teakIcons.drawables.Cast, tint, size = 24.dp)
}

/* -------------------------------------------------------------- helpers */
