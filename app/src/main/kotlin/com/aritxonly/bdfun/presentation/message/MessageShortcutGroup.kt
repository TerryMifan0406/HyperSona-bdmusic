package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.icons.ResourceGlyph

import com.aritxonly.bdfun.navigateToMessageFeed
import com.aritxonly.bdfun.feature.message.application.replyAndMentionUnread
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 系统通知没有显式回调时沿用消息导航，只有主动接了回调的入口才需要先清本地角标。 */
private fun openSystem(navigation: MessageNavigation?, context: android.content.Context) {
    navigation?.feed?.invoke(MessageFeedKind.System, 0) ?: navigateToMessageFeed(context, "system")
}

@Composable
internal fun MessageShortcutGroup(unread: Map<String, Int>, events: MessageScreenEvents) {
    val colors = MiuixTheme.colorScheme
    val navigation = LocalMessageNavigation.current
    val context = LocalContext.current
    val classic = com.aritxonly.teakui.theme.TeakUiStyle.isClassic
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = if (classic) 6.dp else 18.dp)
            .clip(
                if (classic) androidx.compose.ui.graphics.RectangleShape
                else com.aritxonly.teakui.chrome.TeakContinuousCornerShape(22.dp),
            )
            .background(colors.surfaceContainer)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        MessageShortcut(
            label = "回复与@",
            modifier = Modifier.weight(1f),
            onClick = events.onOpenReplies,
            unread = unread.replyAndMentionUnread(),
        ) { androidx.compose.material3.Icon(teakIcons.Messages, null, Modifier.size(ShortcutGlyphSize), tint = MessageGreen) }
        MessageShortcut(
            label = "收到喜欢",
            modifier = Modifier.weight(1f),
            onClick = events.onOpenLikes,
            unread = unread["like"] ?: 0,
        ) { ResourceGlyph(res = teakIcons.drawables.like(true), tint = MessagePink, size = ShortcutLikeGlyphSize) }
        MessageShortcut(label = "系统通知", modifier = Modifier.weight(1f),
            unread = unread["sys_msg"] ?: 0,
            onClick = { events.onOpenSystem?.invoke() ?: openSystem(navigation, context) }) {
            androidx.compose.material3.Icon(teakIcons.Promotions, null, Modifier.size(ShortcutGlyphSize), tint = colors.primary)
        }
    }
}
