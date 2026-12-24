package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.model.video.VideoItem
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun SpaceVideoStats(video: VideoItem, hasMore: Boolean) {
    val tint = MiuixTheme.colorScheme.onBackgroundVariant
    Row(Modifier.fillMaxWidth().padding(end = if (hasMore) 28.dp else 0.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        MetricGlyph(play = true, color = tint)
        Text(formatCount(video.play), color = tint, fontSize = 11.sp, maxLines = 1)
        Spacer(Modifier.width(4.dp))
        MetricGlyph(play = false, color = tint)
        Text(formatCount(video.danmaku), color = tint, fontSize = 11.sp, maxLines = 1)
    }
}
