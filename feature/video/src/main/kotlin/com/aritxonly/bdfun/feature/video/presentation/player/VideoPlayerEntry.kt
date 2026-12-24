package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.aritxonly.bdfun.core.application.PlaybackVideoOutputMode
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun VideoPlayerEntry(
    media: VideoMediaInput, presentation: VideoPlayerPresentation,
    actions: VideoPlayerActions, modifier: Modifier = Modifier, ports: PlayerEntryPorts,
    halfMoreOpen: MutableState<Boolean>,
) {
    val ui = remember(halfMoreOpen) {
        VideoPlayerUiStateHolder(
            ports.defaultSpeed(), ports.autoPlayNext(), ports.loopMode(), presentation.fullscreen, halfMoreOpen,
        )
    }
    val slot = LocalPortraitSlot.current
    val playback = remember(slot) {
        slot?.player ?: ports.createPlayback()
    }
    // 评论区时间点需要页面级的 seek 端口；播放器组合/释放时同步登记与清理。
    val latestPresentation by androidx.compose.runtime.rememberUpdatedState(presentation)
    androidx.compose.runtime.DisposableEffect(playback, ports.engine.page) {
        ports.engine.page.seekAction = { positionMs ->
            // 画中画里看不到评论面板，任何触发都只跳进度，避免视频在后台被评论误拉起播。
            if (latestPresentation.pictureInPicture) playback.seekTo(positionMs)
            else playback.seekToAndPlay(positionMs)
        }
        onDispose { ports.engine.page.seekAction = null }
    }
    val observed = rememberPlayerObservedState(playback)
    BindPlayerAutoFullscreen(media.bvid, presentation, observed, actions.navigation)
    BindPlayerInitialEffects(playback, media, ui, ports.engine)
    val tracking = remember { ports.tracking() }
    val sponsor = rememberPlayerSponsor(media.bvid, presentation.fullscreenInfo.currentCid, tracking, observed, ports.sponsorSkipMode)
    val story = LocalPortraitMode.current?.active == true
    BindPlayerPresentationSetup(media, presentation, ui, ports.engine, story || observed.portraitVideo.value)
    val latencyMs = ports.bluetoothLatency()
    val continuing = !story && BindPlayerContinuation(playback, presentation.fullscreenInfo, actions.transport.onPageSelected, ui,
        ports.engine.page, ports.queue, ports.engine.diagnostics.toast)
    BindPlayerEngineEffects(playback, observed, media, presentation, actions, ui, tracking, ports.engine)
    val audioOnly by ui.fsAudioOnly
    val sheetOpen = story && (LocalPortraitMode.current?.detailTab != null || LocalPortraitSheetHeight.current > 0f)
    val danmakuVisible = !sheetOpen && !audioOnly && ports.danmakuOn() && media.danmaku.isNotEmpty()
    val playing by observed.playing
    BindPlayerHotDanmaku(playback, danmakuVisible, ui)
    BindPlayerDanmakuClock(playback, playing, danmakuVisible, ui, media.danmakuCid)
    BindPlayerSystemBars(presentation.fullscreen, presentation.immersiveStatusBar, ui, story || observed.portraitVideo.value)
    val outputTarget by playback.videoOutputTarget.collectAsState()
    BindPlayerWindowBrightness(media.bvid)
    BindPlayerHdrWindow(outputTarget?.mode ?: PlaybackVideoOutputMode.Standard)
    val visibleQualityId = outputTarget?.qualityId
    val visiblePresentation = if (media.autoQuality || visibleQualityId == media.quality?.id) presentation else {
        presentation.withQualityLabel(media.info?.qualities?.firstOrNull { it.id == visibleQualityId }?.label)
    }
    VideoPlayerLayout(playback, observed, media, visiblePresentation, actions, ui, danmakuVisible, latencyMs, sponsor, modifier,
        ports.render(playback, media, visiblePresentation, actions, ui), continuing)
}

private fun VideoPlayerPresentation.withQualityLabel(label: String?): VideoPlayerPresentation {
    if (label == null || label == fullscreenInfo.qualityLabel) return this
    return copy(fullscreenInfo = fullscreenInfo.copy(media = fullscreenInfo.media.copy(qualityLabel = label)))
}
