package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.icons.teakBackIcon
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.icons.AppGlyph

private val InlineTopGlyphSize = 22.dp

@Composable
internal fun InlineBackGlyph() {
    AppGlyph(teakBackIcon(), Color.White, size = InlineTopGlyphSize, contentDescription = "返回")
}

/** 半屏播放器与评论收起态共用首页图标。 */
@Composable
internal fun InlineHomeGlyph(tint: Color = Color.White) {
    AppGlyph(teakIcons.Home, tint, size = InlineTopGlyphSize, contentDescription = "返回首页")
}

/** 相同耳机语义共用同一 Lucide 资源。 */
@Composable
internal fun InlineHeadphoneGlyph() {
    AppGlyph(teakIcons.drawables.Headphones, Color.White, size = InlineTopGlyphSize)
}

/** 半屏投屏保留预设选中的 ScreenMirroring，与全屏 Cast 区分。 */
@Composable
internal fun InlineCastGlyph() {
    AppGlyph(teakIcons.ScreenMirroring, Color.White, size = InlineTopGlyphSize)
}

@Composable
internal fun InlineMoreGlyph(tint: Color = Color.White) {
    AppGlyph(teakIcons.More, tint, size = InlineTopGlyphSize, contentDescription = "更多")
}
