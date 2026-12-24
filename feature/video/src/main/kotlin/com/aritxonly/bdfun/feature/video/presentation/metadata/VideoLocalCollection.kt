package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.model.video.VideoDetail
import com.aritxonly.bdfun.core.model.video.VideoEpisode
import com.aritxonly.bdfun.core.model.video.VideoItem

internal fun LazyListScope.videoLocalCollection(
    items: List<VideoItem>, title: String, detail: VideoDetail?, ready: Boolean,
    slots: VideoDetailTailSlots, maxHeight: Dp, onSelect: (VideoItem) -> Unit,
) {
    if (!ready || detail == null || items.size < 2) return
    item(key = "local-collection-card") {
        val episodes = items.mapIndexed { index, video ->
            VideoEpisode(bvid = video.bvid, aid = video.aid,
                cid = video.cid.takeIf { it > 0 } ?: -(index + 1L),
                title = video.title, cover = video.cover, duration = video.duration,
                play = video.play, danmaku = video.danmaku, pubdate = video.pubdate)
        }
        androidx.compose.foundation.layout.Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp)) {
            VideoCollectionCard(title, episodes, detail.cid, detail.bvid, maxHeight, slots) { episode ->
                items.firstOrNull { it.bvid == episode.bvid }?.let(onSelect)
            }
        }
    }
}
