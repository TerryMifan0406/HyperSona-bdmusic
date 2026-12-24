package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.model.feed.FeedItem
import com.aritxonly.teakui.icons.AppGlyph
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun FeedActionsRow(
    item: FeedItem,
    liked: Boolean,
    onLike: () -> Unit,
    onComment: () -> Unit,
    onRepost: () -> Unit,
    tint: Color = MiuixTheme.colorScheme.onBackgroundVariant,
    iconSize: Dp = 18.dp,
) {
    val likeTint = if (liked) MiuixTheme.colorScheme.primary else tint
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        FeedAction(
            modifier = Modifier.weight(1f),
            icon = { AppGlyph(teakIcons.Share, tint, size = iconSize, contentDescription = "转发") },
            count = item.forward,
            tint = tint,
            onClick = onRepost,
        )
        FeedAction(
            modifier = Modifier.weight(1f),
            icon = { AppGlyph(teakIcons.Reply, tint, size = iconSize, contentDescription = "评论") },
            count = item.comment,
            tint = tint,
            onClick = onComment,
        )
        FeedAction(
            modifier = Modifier.weight(1f),
            icon = {
                AppGlyph(teakIcons.drawables.like(liked), likeTint, size = iconSize * 0.90f,
                    contentDescription = if (liked) "取消点赞" else "点赞")
            },
            count = item.like,
            tint = likeTint,
            animatePress = true,
            onClick = onLike,
        )
    }
}
