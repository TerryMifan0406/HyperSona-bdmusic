package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.bdfun.core.common.formatCount
import com.aritxonly.bdfun.core.common.formatDateTime

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import com.aritxonly.teakui.icons.AppGlyph
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun VideoMetadataTitle(content: VideoMetadataContent) {
    val colors = MiuixTheme.colorScheme
    val detail = content.detail
    val video = content.video
    androidx.compose.foundation.text.selection.SelectionContainer {
        Text(
            text = detail?.title ?: video.title,
            color = colors.onBackground,
            fontSize = 17.sp,
            lineHeight = 24.sp,
            fontWeight = FontWeight.Medium,
        )
    }
    if (video.isCharge || detail?.isCharge == true) {
        Text(
            text = "充电", color = Color.Black, fontSize = 10.sp,
            modifier = Modifier.padding(top = 4.dp)
                .background(Color(0xFFFFC107).copy(alpha = 0.92f), RoundedCornerShape(4.dp))
                .padding(horizontal = 5.dp, vertical = 2.dp),
        )
    }
}

@Composable
internal fun VideoMetadataStatistics(content: VideoMetadataContent, slots: VideoMetadataSlots) {
    val colors = MiuixTheme.colorScheme
    val detail = content.detail
    val video = content.video
    val online = if (content.onlineCount > 0 || content.onlineText.isNotBlank()) {
        content.onlineText.ifBlank { formatCount(content.onlineCount) }.trimEnd() + "人"
    } else null
    VideoStatisticsLine(
        detail?.play ?: video.play, detail?.danmaku ?: video.danmaku, detail?.pubdate ?: 0L,
        colors.onBackgroundVariant, online = online,
    ) { play -> slots.metric(play, colors.onBackgroundVariant, 13.dp) }
}

@Composable
internal fun VideoStatisticsLine(
    views: Long, danmaku: Long, pubdate: Long, tint: Color, modifier: Modifier = Modifier,
    online: String? = null, maxLines: Int = Int.MAX_VALUE, metric: @Composable (Boolean) -> Unit,
) {
    val iconSize = with(androidx.compose.ui.platform.LocalDensity.current) { 13.dp.toSp() }
    val placeholder = androidx.compose.ui.text.Placeholder(
        iconSize, iconSize, androidx.compose.ui.text.PlaceholderVerticalAlign.TextCenter,
    )
    val inlineContent = mapOf(
        "play" to androidx.compose.foundation.text.InlineTextContent(placeholder) {
            metric(true)
        },
        "danmaku" to androidx.compose.foundation.text.InlineTextContent(placeholder) {
            metric(false)
        },
        "online" to androidx.compose.foundation.text.InlineTextContent(placeholder) {
            AppGlyph(teakIcons.drawables.Users, tint, size = 13.dp)
        },
    )
    val text = androidx.compose.ui.text.buildAnnotatedString {
        appendInlineContent("play", "播放")
        append("\u00a0" + formatCount(views))
        append("   ")
        appendInlineContent("danmaku", "弹幕")
        append("\u00a0" + formatCount(danmaku))
        pubdate.takeIf { it > 0 }?.let { append("   " + formatDateTime(it)) }
        if (online != null) {
            append("   ")
            appendInlineContent("online", "在看")
            append("\u00a0" + online)
        }
    }
    Text(text = text, inlineContent = inlineContent, color = tint,
        modifier = modifier, fontSize = 12.sp, lineHeight = 18.sp, maxLines = maxLines,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
}
