package com.aritxonly.bdfun

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.icons.AppGlyph
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal fun LazyListScope.spacePlaybackControls(content: SpaceScreenContent, actions: SpaceScreenActions) {
    item("space-playback-controls") {
        val colors = MiuixTheme.colorScheme
        // 上下留白 6dp → 3dp；图标和文字统一 12（dp/sp），两行视觉同高。
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.clickable(interactionSource = null, indication = null, enabled = !content.ui.preparingPlayback, onClick = actions.onPlayAll),
                verticalAlignment = Alignment.CenterVertically) {
                AppGlyph(teakIcons.drawables.CirclePlay, colors.primary, size = 12.dp)
                Spacer(Modifier.width(4.dp))
                Text(if (content.ui.preparingPlayback) "正在准备" else "播放全部", color = colors.primary, fontSize = 12.sp)
            }
            Row(Modifier.clickable(interactionSource = null, indication = null) { actions.onVideoOrder(!content.ui.videoByPlay) }.padding(4.dp),
                verticalAlignment = Alignment.CenterVertically) {
                AppGlyph(teakIcons.drawables.Filter, colors.onBackgroundVariant, size = 12.dp)
                Spacer(Modifier.width(4.dp))
                Text(if (content.ui.videoByPlay) "最多播放" else "最新发布", color = colors.onBackgroundVariant, fontSize = 12.sp)
            }
        }
    }
}
