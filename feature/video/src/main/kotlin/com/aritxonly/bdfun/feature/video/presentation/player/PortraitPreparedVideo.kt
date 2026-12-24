package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.feature.video.application.VideoStateFactory
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** 只准备数据。播放器、进度和播放记录由占据屏幕过半的页面接管。 */
class PortraitPreparedVideo(val item: VideoItem, factory: VideoStateFactory) {
    val detail = factory.detail(emptyList())
    val metadata = factory.metadata()
    val interaction = factory.interaction()
    var preferredQuality = 0
        private set
    var cid = 0L
        private set
    var loading: kotlinx.coroutines.Job? = null
    val playable get() = detail.state.value.playInfo != null

    suspend fun prepare(quality: Int, codec: String, cdn: String, loggedIn: Boolean, onStream: () -> Unit) {
        preferredQuality = quality
        coroutineScope {
            detail.load(item.bvid, quality, codec, cdn, resume = { false }, requestedCid = item.cid,
                onPartSelected = { part ->
                    cid = part
                    val d = requireNotNull(detail.state.value.detail)
                    interaction.bind(d)
                    val token = interaction.relationToken()
                    launch { metadata.loadOnline(d.aid, part) }
                    launch { metadata.loadTags(d.bvid) }
                    launch { metadata.loadSubtitles(d.aid, part) }
                    if (d.ownerMid > 0) launch {
                        metadata.loadAuthor(d.ownerMid, loggedIn, d.isFollowed) {
                            interaction.restoreFollowed(it, token)
                        }
                    }
                },
                onReady = { onStream() },
            )
        }
    }
}
