package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.aritxonly.bdfun.core.model.user.SentRecord
import com.aritxonly.bdfun.feature.mine.application.*
import com.aritxonly.bdfun.feature.sent.application.formatSentAt

@Composable
internal fun MineRecent(cardShape: androidx.compose.ui.graphics.Shape, records: List<SentRecord>, navigation: MineNavigation) {
    val colors = MiuixTheme.colorScheme
    Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(
        com.aritxonly.teakui.theme.TeakUiStyle.design.itemSpacing(12.dp, 6.dp),
    )) {
        MinePreviewHeader("我的评论与弹幕", navigation.onOpenSentHistory)
        if (records.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().clip(cardShape).background(colors.surfaceContainer)) {
                records.forEach { record -> MineRecentRecord(record, navigation) }
            }
        }
    }
}

@Composable
private fun MineRecentRecord(record: SentRecord, navigation: MineNavigation) {
    val colors = MiuixTheme.colorScheme
    val isDanmaku = record.kind == "danmaku"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = null,
                indication = null,
            ) {
                navigation.openRecord(record)
            }
            .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoleBadge(text = if (isDanmaku) "弹幕" else "评论", fontSize = 11.sp)
        Spacer(Modifier.width(8.dp))
        Text(
            text = record.text,
            color = colors.onBackgroundVariant,
            fontSize = 11.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = formatSentAt(record.sentAt),
            color = colors.onBackgroundVariant.copy(alpha = 0.8f),
            fontSize = 10.sp,
            maxLines = 1,
        )
    }
}
