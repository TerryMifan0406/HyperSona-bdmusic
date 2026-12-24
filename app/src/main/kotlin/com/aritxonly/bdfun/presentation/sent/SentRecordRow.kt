package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.model.user.SentRecord
import com.aritxonly.bdfun.feature.sent.application.*
import com.aritxonly.teakui.icons.AppGlyph
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun SentRecordRow(
    record: SentRecord,
    shape: androidx.compose.ui.graphics.Shape,
    onClick: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val isDanmaku = record.kind == "danmaku"
    val classic = com.aritxonly.teakui.theme.TeakUiStyle.isClassic
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = if (classic) 16.dp else 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoleBadge(text = if (isDanmaku) "弹幕" else "评论", fontSize = 11.sp)
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (isDanmaku) {
                    "视频内 ${formatVideoTime(record.videoTimeMs)}"
                } else {
                    formatSentAt(record.sentAt)
                },
                color = colors.onBackgroundVariant,
                fontSize = 10.5.sp,
            )
            Spacer(Modifier.weight(1f))
            AppGlyph(teakIcons.ArrowRight, size = 14.dp, tint = colors.outline)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = record.text,
            color = colors.onBackground,
            fontSize = 13.5.sp,
            lineHeight = 19.sp,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = record.title.ifBlank { record.bvid },
            color = colors.onBackgroundVariant,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (isDanmaku) {
            Spacer(Modifier.height(3.dp))
            Text(
                text = "发送于 ${formatSentAt(record.sentAt)}",
                color = colors.onBackgroundVariant.copy(alpha = 0.8f),
                fontSize = 10.sp,
            )
        }
    }
}
