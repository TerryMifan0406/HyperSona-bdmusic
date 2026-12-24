package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.icons.AppGlyph

/** 播放器设置行的小图标，统一 22dp 线性风格。 */

@Composable
fun AutoPlayNextGlyph(tint: Color = Color.White) {
    AppGlyph(teakIcons.drawables.CircleFadingPlay, tint, size = 22.dp)
}

@Composable
fun LoopGlyph(tint: Color = Color.White) {
    AppGlyph(teakIcons.drawables.Repeat2, tint, size = 22.dp)
}

@Composable
fun MirrorGlyph(tint: Color = Color.White) {
    AppGlyph(teakIcons.drawables.MirrorRectangular, tint, size = 22.dp)
}

@Composable
fun BackgroundListenGlyph(tint: Color = Color.White) {
    AppGlyph(teakIcons.drawables.BookHeadphonesFilled, tint, size = 22.dp)
}

@Composable
internal fun ResizeGlyph(tint: Color = Color.White) {
    AppGlyph(teakIcons.ExpandMore, tint, size = 22.dp)
}

@Composable
internal fun ColorAssistGlyph(tint: Color = Color.White) {
    AppGlyph(teakIcons.drawables.CirclePile, tint, size = 22.dp)
}

@Composable
fun SpeedGlyph(tint: Color = Color.White) {
    AppGlyph(teakIcons.drawables.Gauge, tint, size = 22.dp)
}

@Composable
fun TimerGlyph(tint: Color = Color.White) {
    AppGlyph(teakIcons.drawables.Timer, tint, size = 22.dp)
}

@Composable
fun SubtitleGlyph(tint: Color = Color.White) {
    AppGlyph(teakIcons.drawables.Captions, tint, size = 22.dp)
}

@Composable
fun DanmakuSettingGlyph(tint: Color = Color.White) {
    AppGlyph(teakIcons.Tune, tint, size = 22.dp)
}

/** CDN 设置入口：和设置页的测速同义，用仪表盘图标。 */
@Composable
fun CdnSettingGlyph(tint: Color = Color.White) {
    AppGlyph(teakIcons.drawables.Gauge, tint, size = 22.dp)
}

@Composable
fun DislikeGlyph(tint: Color = Color.White, sizeDp: androidx.compose.ui.unit.Dp = 24.dp) {
    AppGlyph(teakIcons.drawables.FaceSlightlyFrowning, tint, size = sizeDp)
}

@Composable
fun PipGlyphSmall(tint: Color = Color.White, sizeDp: androidx.compose.ui.unit.Dp = 24.dp) {
    AppGlyph(teakIcons.drawables.PictureInPicture2, tint, size = sizeDp)
}

@Composable
fun CastGlyphSmall(tint: Color = Color.White, sizeDp: androidx.compose.ui.unit.Dp = 24.dp) {
    AppGlyph(teakIcons.ScreenMirroring, tint, size = sizeDp)
}
