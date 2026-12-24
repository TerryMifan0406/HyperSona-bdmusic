package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.chrome.teakGlassGlyphColor
import com.aritxonly.teakui.icons.AppGlyph

/* ---------------------------------------------------------------- glyphs */

/** 快捷入口三个图标统一按这个尺寸绘制，视觉大小保持一致。 */
internal val ShortcutGlyphSize = 28.dp

/**
 * 「收到喜欢」用的是位图化资源，绘制时铺满整个尺寸；Miuix 矢量图标自带内边距，
 * 同样 28dp 时实心拇指看起来会大一圈，这里单独收小到视觉一致。
 */
internal val ShortcutLikeGlyphSize = 26.dp

@Composable
internal fun MarkReadGlyph() {
    AppGlyph(teakIcons.Community, teakGlassGlyphColor(), size = TeakChromeDefaults.currentTopBarIconSize)
}

@Composable
internal fun ThreeDotsGlyph() {
    AppGlyph(teakIcons.More, teakGlassGlyphColor(), size = TeakChromeDefaults.currentTopBarIconSize)
}
