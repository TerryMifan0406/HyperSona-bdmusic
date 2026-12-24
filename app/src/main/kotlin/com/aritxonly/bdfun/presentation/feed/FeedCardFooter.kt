package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.model.feed.FeedItem
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun FeedCardFooter(item: FeedItem, presentation: FeedCardPresentation, actions: FeedCardActions) {
    val colors = MiuixTheme.colorScheme

    if (item.ipLocation.isNotBlank()) {
        Text(
            text = "IP属地：${item.ipLocation}",
            modifier = Modifier.padding(top = 8.dp),
            color = colors.onBackgroundVariant.copy(alpha = 0.72f),
            fontSize = 11.sp,
        )
    }

    if (presentation.showActions) {
        Spacer(Modifier.height(6.dp))
        FeedActionsRow(item, presentation.liked, actions.onLike, actions.onComment, actions.onRepost)
    }
}
