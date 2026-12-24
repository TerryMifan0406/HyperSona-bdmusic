package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import com.aritxonly.bdfun.feature.video.presentation.VideoPlaybackPlatform
import com.aritxonly.bdfun.feature.video.application.PlaybackTrackingStateHolder
import kotlinx.coroutines.flow.first

@Composable
fun BindPlayerInitialEffects(
    playback: VideoPlaybackPlatform, media: VideoMediaInput, ui: VideoPlayerUiStateHolder, ports: PlayerEnginePorts,
) {
    val log = ports.diagnostics.log
    val bvid = media.bvid
    val info = media.info
    val quality = media.quality
    var usingFallback by ui.usingFallback
    var usingOriginal by ui.usingOriginal
    BindPlayerLifecycle(playback, ports.page, ports.settings.backgroundPlay, ports.settings.continueAfterVideoExit)
    BindPlayerBuffering(playback, ui)
    LaunchedEffect(info, quality) {
        usingFallback = false
        usingOriginal = false
        log(
            "PLAYER",
            "quality-change bvid=$bvid q=${quality?.id} hasInfo=${info != null} " +
                "qualities=${info?.qualities?.size ?: 0}",
        )
    }
}

@Composable
fun BindPlayerPresentationSetup(
    media: VideoMediaInput, presentation: VideoPlayerPresentation, ui: VideoPlayerUiStateHolder, ports: PlayerEnginePorts,
    portraitVideo: Boolean = false,
) {
    val bvid = media.bvid
    val fullscreenInfo = presentation.fullscreenInfo
    val fullscreen = presentation.fullscreen
    // 全屏新 UI 的本地状态：二级面板、听视频、镜像、循环、画面尺寸、定时关闭等
    BindPlayerOrientation(fullscreen, ui, ports.page, portraitVideo)
    var fsAutoPlayNext by ui.fsAutoPlayNext
    LaunchedEffect(fsAutoPlayNext) {
        ports.settings.autoPlayNextChanged(fsAutoPlayNext)
    }
    // 循环播放要和自动连播一样记住：换视频、重进页面都沿用上次的选择。
    // 只在值真的变了之后才写盘——每次进视频都把同一个值再写一遍，
    // 等于每打开一个视频都往 SharedPreferences 多提交一次。
    var fsLoopMode by ui.fsLoopMode
    var writtenLoopMode by remember { mutableIntStateOf(fsLoopMode) }
    LaunchedEffect(fsLoopMode) {
        if (fsLoopMode != writtenLoopMode) {
            ports.settings.loopModeChanged(fsLoopMode)
            writtenLoopMode = fsLoopMode
        }
    }
    var videoScale by ui.videoScale
    var videoRotation by ui.videoRotation
    var videoOffset by ui.videoOffset
    LaunchedEffect(bvid, fullscreenInfo.currentCid) {
        videoScale = 1f
        videoRotation = 0f
        videoOffset = Offset.Zero
    }

}

@Composable
fun BindPlayerEngineEffects(
    playback: VideoPlaybackPlatform, observed: PlayerObservedStateHolder,
    media: VideoMediaInput, presentation: VideoPlayerPresentation,
    actions: VideoPlayerActions, ui: VideoPlayerUiStateHolder, tracking: PlaybackTrackingStateHolder, ports: PlayerEnginePorts,
) {
    val playing by observed.playing
    BindPlayerMediaBridge(playback, media, presentation, actions, ui, ports.background, ports.settings.boostDefaultSpeed)
    BindPlayerControlVisibility(playback, presentation.fullscreen, playing, ui, ports.page)
    BindPlayerObserver(playback, media, actions, ui, ports.page, ports.progress, ports.exit, ports.diagnostics)
    BindPlayerSource(playback, media, presentation, ui, ports.diagnostics, ports.settings.autoPlay, ports.progress, ports.settings.resumePlayback)
    BindPlayerProgressTracking(playback, media.bvid, ui, tracking, ports.page, ports.progress,
        ports.settings.resumePlayback, media.detail?.epId ?: 0L, media.detail?.seasonId ?: 0L)
}

/** 自动全屏按视频尺寸就绪触发，避免首帧时宽高还是 0 导致竖屏视频先横屏再纠正。 */
@Composable
fun BindPlayerAutoFullscreen(
    bvid: String, presentation: VideoPlayerPresentation,
    observed: PlayerObservedStateHolder, navigation: VideoNavigationActions,
) {
    val mediaKey = "$bvid:${presentation.fullscreenInfo.currentCid}"
    val story = LocalPortraitMode.current?.active == true
    val autoFullscreen = presentation.autoFullscreen
    val autoExitFullscreen = presentation.autoExitFullscreen
    LaunchedEffect(mediaKey, autoFullscreen, story) {
        if (story || !autoFullscreen) return@LaunchedEffect
        snapshotFlow { observed.videoWidth.value > 0 && observed.videoHeight.value > 0 }.first { it }
        navigation.onEnterFullscreen()
    }
    LaunchedEffect(mediaKey, autoExitFullscreen, story) {
        if (story || !autoExitFullscreen) return@LaunchedEffect
        snapshotFlow { observed.ended.value }.first { it }
        navigation.onExitFullscreen()
    }
}
