package com.aritxonly.bdfun.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.aritxonly.bdfun.feature.video.presentation.VideoPlaybackPlatform

@Composable
fun VideoPlayerLayout(
    playback: VideoPlaybackPlatform, observed: PlayerObservedStateHolder,
    media: VideoMediaInput, presentation: VideoPlayerPresentation, actions: VideoPlayerActions,
    ui: VideoPlayerUiStateHolder, danmakuVisible: Boolean, btLatencyMs: Int,
    sponsor: PlayerSponsorPresentation, modifier: Modifier, ports: PlayerRenderPorts, continuing: Boolean,
) {
    val fullscreen = presentation.fullscreen
    val fullscreenInfo = presentation.fullscreenInfo
    val danmaku = media.danmaku
    val onToggleFullscreen = actions.navigation.onToggleFullscreen
    val playing by observed.playing
    val positionMs by observed.positionMs
    val durationMs by observed.durationMs
    val bufferedMs by observed.bufferedMs
    val storyMode = LocalPortraitMode.current
    val story = fullscreen && storyMode?.active == true && !presentation.pictureInPicture
    rememberStoryBoostActions(playback, ui, ports, storyMode, story)
    if (!story) BindRelatedWait(ui, actions.navigation)
    Box(
        modifier = modifier
            .background(Color.Black)
            .onGloballyPositioned { ui.danmakuHit.coordinates = it }
            .then(if (story) Modifier else playerInteractionModifier(playback, ui, fullscreen, ports.page, ports.gestures, onToggleFullscreen)),
    ) {
        PlayerSurface(
            playback, media, presentation, ui, danmakuVisible, btLatencyMs,
            sponsor.prompt,
            picture = ports.picture,
            slots = ports.surface,
        ) { segment ->
            playback.seekTo(segment.endMs)
            sponsor.dismiss(segment)
        }

        // 自动跳过：进入片段即跳到结尾；不写 dismissed，用户拖回片段时会再次生效。
        val autoSkip = sponsor.autoSkip
        LaunchedEffect(autoSkip) {
            autoSkip?.let { playback.seekTo(it.endMs) }
        }

        // 新视频/分 P 首帧未出来时保持黑屏加载，不再先闪一下封面；
        // 换 CDN 和清晰度仍由播放器保留上一帧。

        BindPlayerOverlayBackHandling(ui, fullscreen)

        val fsActions = ports.fullscreenActions
        if (story) {
            val ended by observed.ended
            LaunchedEffect(ended) { if (ended) playback.seekToAndPlay(0L) }
        }
        if (!story && !continuing && PlayerEndState(playback, observed, media, presentation, actions.navigation, ui, ports)) return@Box

        PlayerStatusOverlays(ui, fullscreen, ports.picture.playIcon, ports.feedback.buffering)

        PlayerZoomResetOverlay(ui, fullscreen)

        androidx.compose.runtime.CompositionLocalProvider(LocalPortraitActions provides actions) {
            PlayerFullscreenOverlay(
                media, presentation, ui, fsActions, playing, positionMs, durationMs, bufferedMs, ports,
            )
        }

// 听视频会把视频轨关掉，整屏只剩一块听视频界面，没有能看的画面，锁按钮也没有意义。
        val audioOnly by ui.fsAudioOnly
        if (!story && !audioOnly) PlayerLockOverlay(ui, fullscreen, ports.page)
        PlayerScrubOverlay(ui, fullscreen, positionMs, durationMs, bufferedMs,
            presentation.fullscreenInfo.chapters, ports.picture.accentColor)
        if (!audioOnly && !presentation.pictureInPicture) {
            PlayerSeekFeedback(ui, fullscreen, durationMs, ports.feedback.seekThumbnail)
        }

        PlayerSubtitleLayer(fullscreenInfo, fullscreen, ui, positionMs)

        PlayerInlineControls(playback, observed, presentation, actions, fsActions, ui, ports)
        PlayerInlineAudio(playback, observed, presentation, fsActions, ui, ports)

        PlayerDanmakuInputOverlay(fullscreen, danmaku, ui, ports.danmakuComposer)

        ports.inlineMore()
        if (!presentation.pictureInPicture) ports.danmakuOverlays(this, danmakuVisible)
        if (!story) FullscreenRecommendations(media, presentation, actions.navigation, ui, ports)
    }
}

/** 给竖屏模式头像页上的播放器挂上长按加速；加速本身只在画面区域生效。 */
@Composable
private fun rememberStoryBoostActions(
    playback: VideoPlaybackPlatform, ui: VideoPlayerUiStateHolder, ports: PlayerRenderPorts,
    mode: PortraitMode?, story: Boolean,
): StoryBoostActions {
    val context = LocalContext.current
    val boost = remember(playback, ui, ports.page, ports.gestures) {
        PlayerBoostController(context, playback, ui, ports.page, ports.gestures, hideControls = false)
    }
    val storyBoost = remember(boost, ports.gestures) {
        StoryBoostActions(boost::start, boost::end, { ports.gestures.boostSwipeEnabled() }, boost::adjust)
    }
    SideEffect {
        when {
            story -> mode?.boostActions = storyBoost
            mode?.boostActions === storyBoost -> mode?.boostActions = null
        }
    }
    return storyBoost
}

@Composable
private fun BindPlayerOverlayBackHandling(ui: VideoPlayerUiStateHolder, fullscreen: Boolean) {
    val controlsVisible by ui.controlsVisible
    var qualityMenu by ui.qualityMenu
    var speedMenu by ui.speedMenu
    var fsLocked by ui.fsLocked
    var fsPanel by ui.fsPanel
    var fsInputOpen by ui.fsInputOpen
    // 控件隐藏时画质/倍速面板一起收回（之前画质面板会一直挂着）
    LaunchedEffect(controlsVisible) {
        if (!controlsVisible) {
            qualityMenu = false
            speedMenu = false
        }
    }

    BackHandler(enabled = fullscreen && fsLocked) {
        // 锁屏时返回键只解锁，不退出全屏。
        fsLocked = false
    }

    BackHandler(enabled = fullscreen && (fsPanel != FullscreenPanel.None || fsInputOpen)) {
        if (fsInputOpen) {
            fsInputOpen = false
        } else {
            fsPanel = FullscreenPanel.None
        }
    }

}
