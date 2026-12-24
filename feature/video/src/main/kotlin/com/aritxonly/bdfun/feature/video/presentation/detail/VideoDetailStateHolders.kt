package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.aritxonly.bdfun.feature.video.application.VideoMetadataStateHolder
import com.aritxonly.bdfun.feature.video.application.VideoPlaybackSelectionStateHolder

class VideoScreenStateHolders(
    val controllers: VideoDetailControllers,
    val metadata: VideoMetadataStateHolder,
    val ui: VideoDetailUiStateHolder,
    val description: VideoDescriptionStateHolder,
)

@Composable
fun rememberVideoScreenStateHolders(
    request: VideoScreenRequest, ports: VideoDetailStatePorts,
    publishFullscreen: (Boolean) -> Unit = {},
): VideoScreenStateHolders {
    val settings = ports.settings
    val readCache = ports.readCache
    val video = request.video
    val portrait = LocalPortraitMode.current
    val prepared = remember(video.bvid) {
        portrait?.selected?.takeIf { it.item.bvid == video.bvid && it.item.cid == video.cid }
    }
    val detail = remember(video.bvid) { prepared?.detail ?: ports.controllers.detail(readCache.related(video.bvid).orEmpty()) }
    val selection = remember(video.bvid) {
        val explicit = when {
            request.initialSeekMs > 0L -> request.initialSeekMs
            settings.resumePlayback -> video.startPositionMs
            else -> 0L
        }
        val local = if (explicit <= 0L && settings.resumePlayback) {
            ports.progress.resumeFor(video.bvid, video.cid)
        } else {
            0L
        }
        VideoPlaybackSelectionStateHolder(video.bvid, video.cid, request.defaultQuality,
            if (prepared != null) 0L else if (explicit > 0L) explicit else local).also {
            if (prepared != null) it.restoreCid(prepared.cid, video.cid)
        }
    }
    val ui = remember {
        VideoDetailUiStateHolder(
            publishFullscreen = publishFullscreen,
            initialFullscreen = portrait?.active == true,
        ).apply { metaReady.value = prepared != null }
    }
    val interaction = remember(video.bvid) { prepared?.interaction ?: ports.controllers.interaction() }
    val metadata = remember(video.bvid) { prepared?.metadata ?: ports.controllers.metadata() }
    val description = remember(video.bvid) { VideoDescriptionStateHolder() }
    return remember(detail, interaction, selection, metadata, ui, description) {
        VideoScreenStateHolders(VideoDetailControllers(detail, interaction, selection, readCache), metadata, ui, description)
    }
}
