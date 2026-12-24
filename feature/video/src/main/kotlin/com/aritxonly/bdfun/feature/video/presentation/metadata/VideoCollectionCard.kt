package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.model.video.VideoEpisode
import com.aritxonly.bdfun.core.model.video.VideoPage
import com.aritxonly.teakui.theme.LocalTeakContentColors
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.teakContainerShape
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Add
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.theme.MiuixTheme

data class VideoCollectionSubscription(val subscribed: Boolean, val enabled: Boolean, val onToggle: () -> Unit)

@Composable
internal fun VideoCollectionCard(
    title: String,
    episodes: List<VideoEpisode>,
    currentCid: Long,
    currentBvid: String,
    maxSheetHeight: Dp,
    slots: VideoDetailTailSlots,
    subscription: VideoCollectionSubscription? = null,
    onSelect: (VideoEpisode) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val currentIndex = episodes.indexOfFirst { it.cid == currentCid }.let { byCid ->
        if (byCid >= 0) byCid else episodes.indexOfFirst { it.bvid == currentBvid }.coerceAtLeast(0)
    }
    val pages = remember(episodes) {
        episodes.mapIndexed { index, episode ->
            VideoPage(episode.cid, index + 1, episode.title, episode.duration, episode.cover)
        }
    }
    Column(Modifier.fillMaxWidth().clip(teakContainerShape(14.dp))
        .background(LocalTeakContentColors.current.groupedBackground)) {
        VideoCollectionHeader(title, episodes.size, currentIndex) { open = true }
    }
    val subscribeAction: (@Composable () -> Unit)? = subscription?.let { { CollectionSubscriptionButton(it) } }
    VideoPagesSheet(
        show = open,
        title = title,
        pages = pages,
        currentIndex = currentIndex,
        fallbackCover = "",
        publishDate = 0L,
        collectionRow = { index, active, onClick ->
            slots.collectionRow(episodes[index], active, onClick)
        },
        onDismiss = { open = false },
        onPage = { page ->
            open = false
            episodes.getOrNull(page.page - 1)?.let(onSelect)
        },
        cover = slots.cover,
        maxBodyHeight = maxSheetHeight,
        startAction = subscribeAction,
    )
}

@Composable
private fun CollectionSubscriptionButton(subscription: VideoCollectionSubscription) {
    val colors = MiuixTheme.colorScheme
    val foreground = if (subscription.subscribed) colors.onBackgroundVariant else colors.primary
    Row(
        Modifier.heightIn(min = 29.dp)
            .clickable(enabled = subscription.enabled, interactionSource = null, indication = null, onClick = subscription.onToggle)
            .padding(horizontal = 4.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        AppGlyph(if (subscription.subscribed) MiuixIcons.Regular.Ok else MiuixIcons.Regular.Add, foreground, size = 13.dp)
        Text(if (subscription.subscribed) "已订阅" else "订阅", color = foreground, fontSize = 12.sp, maxLines = 1)
    }
}
