package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.ui.FullscreenTransport

import com.aritxonly.bdfun.ui.FullscreenPlaybackOptions




import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.aritxonly.bdfun.core.domain.PlaybackQualityOption
import com.aritxonly.bdfun.core.domain.playbackQualityMenu
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex

@Composable
internal fun PlayerFullscreenOverlay(
    media: VideoMediaInput,
    presentation: VideoPlayerPresentation,
    ui: VideoPlayerUiStateHolder,
    fsActions: FullscreenActions,
    playing: Boolean, positionMs: Long, durationMs: Long, bufferedMs: Long, ports: PlayerRenderPorts,
) {
    val PlayerUiState = ports.page
    val fullscreen = presentation.fullscreen
    val pictureInPicture = presentation.pictureInPicture
    val fullscreenInfo = presentation.fullscreenInfo
    var controlsVisible by ui.controlsVisible
    var fsInputOpen by ui.fsInputOpen
    var fsPanel by ui.fsPanel
    var fsScrubbing by ui.fsScrubbing
    var fsSeekLook by ui.fsSeekLook
    var fsBarPreviewMs by ui.fsBarPreviewMs
    val fsAudioOnly by ui.fsAudioOnly
    // 听视频模式关掉了视频轨，全屏界面不再只是"控件"，它就是画面本身：
    // 控件自动隐藏 / 进出全屏时不能把它一起藏掉，否则整屏全黑。
    androidx.compose.runtime.SideEffect {
        if (!fullscreen || pictureInPicture || fsAudioOnly) ui.fsPanelTransitionVisible.value = false
        else if (fsPanel != FullscreenPanel.None) ui.fsPanelTransitionVisible.value = true
    }
    val mode = LocalPortraitMode.current
    val story = mode?.active == true
    if (story) {
        val blocked = fsPanel != FullscreenPanel.None || fsInputOpen || fsScrubbing || fsAudioOnly
        androidx.compose.runtime.SideEffect {
            mode.blocked = blocked
            mode.bufferReady = bufferedMs - positionMs >= 2200L || (durationMs > 0 && bufferedMs >= durationMs - 250L)
        }
    }
    val chromeVisible = rememberFullscreenChromeVisible(fullscreen, controlsVisible, story, fsAudioOnly)
    val controlsAlpha = if (chromeVisible && !pictureInPicture) 1f else 0f
    if (fullscreen && !pictureInPicture) {
        val chrome = ports.fullscreenVisuals()
        val qualities = remember(media.info, chrome.viewerVip) {
            playbackQualityMenu(media.info, chrome.viewerVip)
        }
        val portrait = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
            android.content.res.Configuration.ORIENTATION_PORTRAIT
        if (chrome.chapterProgressAlwaysVisible && fullscreenInfo.chapters.isNotEmpty()) {
            PlayerChapterProgressOverlay(ui, fullscreenInfo, positionMs, durationMs, portrait, chromeVisible, fsActions.onSeek)
        }
        FullscreenPlayerChrome(
            info = fullscreenInfo,
            playback = fullscreenPlaybackProjection(media, ui, playing, positionMs, durationMs, bufferedMs, chrome, qualities, story),
            actions = fsActions,
            panel = fsPanel,
            onPanelChanged = { fsPanel = it },
            modifier = Modifier
                .fillMaxSize()
                .zIndex(10f)
                .offset(x = if (chromeVisible && !fsInputOpen) 0.dp else 10_000.dp)
                .graphicsLayer {
                    // 旧控件和推荐遮罩共用进度，避免先撤掉旧遮罩再显示推荐。
                    val remaining = recommendationChromeOpacity(ui.recommendationDrawer.fraction)
                    alpha = if (fsInputOpen) 0f else controlsAlpha * remaining
                },
            scrubOnly = fsScrubbing,
            scrub = FullscreenScrubActions(
            onScrubStart = { fsScrubbing = true },
            onScrubEnd = {
                fsScrubbing = false
                fsSeekLook = 0f
            },
            onScrubLook = { fsSeekLook = it },
            onScrubPreview = { fsBarPreviewMs = it },
            ),
            appearance = chrome.appearance,
            slots = chrome.slots,
            portrait = portrait,
            onPanelHidden = {
                ui.fsPanelTransitionVisible.value = false
                controlsVisible = false
                PlayerUiState.controlsVisible = false
            },
        )
    }

}

@Composable
private fun rememberFullscreenChromeVisible(
    fullscreen: Boolean, controlsVisible: Boolean, story: Boolean, fsAudioOnly: Boolean,
): Boolean {
    // 进入全屏首帧 inline 的 controlsVisible 可能还是 true；等它被重置后再允许
    // 全屏控件跟随手动点击显示，避免过渡第一帧把全屏控件闪出来。
    var ready by androidx.compose.runtime.remember(fullscreen) {
        androidx.compose.runtime.mutableStateOf(!fullscreen)
    }
    androidx.compose.runtime.LaunchedEffect(fullscreen, controlsVisible) {
        if (fullscreen && (story || !controlsVisible)) ready = true
    }
    return story || (controlsVisible && ready) || fsAudioOnly
}

@Composable
private fun PlayerChapterProgressOverlay(
    ui: VideoPlayerUiStateHolder, info: FullscreenPlayerInfo, positionMs: Long, durationMs: Long,
    portrait: Boolean, chromeVisible: Boolean, onSelect: (Long) -> Unit,
) {
    val panelClosed = ui.fsPanel.value == FullscreenPanel.None
    val panelExiting = panelClosed && ui.fsPanelTransitionVisible.value && !ui.fsAudioOnly.value
    val visible = panelClosed && (!chromeVisible || panelExiting) && !ui.fsScrubbing.value &&
        !ui.fsInputOpen.value && ui.recommendationDrawer.fraction == 0f && durationMs > 0L
    val enter = if (panelExiting && com.aritxonly.teakui.chrome.TeakMotion.enabled) {
        slideInVertically(tween(180, easing = LinearOutSlowInEasing)) { it }
    } else EnterTransition.None
    Box(Modifier.fillMaxSize().zIndex(if (panelExiting) 9f else 12f).clipToBounds()) {
        AnimatedVisibility(visible, modifier = Modifier.align(Alignment.BottomCenter), enter = enter, exit = ExitTransition.None) {
            AlwaysVisibleChapterProgress(info.chapters, positionMs, durationMs, Modifier, onSelect)
        }
    }
}

private fun fullscreenPlaybackProjection(
    media: VideoMediaInput, ui: VideoPlayerUiStateHolder,
    playing: Boolean, positionMs: Long, durationMs: Long, bufferedMs: Long,
    settings: PlayerFullscreenVisuals,
    qualityMenu: List<PlaybackQualityOption>, story: Boolean,
): FullscreenPlaybackState {
    val info = media.info
    val quality = media.quality
    val autoQuality = media.autoQuality
    val controlsVisible = story || ui.controlsVisible.value
    val seekPreviewMs by ui.seekPreviewMs
    val speed by ui.speed
    val fsAutoPlayNext by ui.fsAutoPlayNext
    val fsLoopMode by ui.fsLoopMode
    val fsMirror by ui.fsMirror
    val fsResizeMode by ui.fsResizeMode
    val fsColorAssist by ui.fsColorAssist
    val fsAudioOnly by ui.fsAudioOnly
    val fsSleepAt by ui.fsSleepAt
    val fsSeekLook by ui.fsSeekLook
    val fsScrubbing by ui.fsScrubbing
    return FullscreenPlaybackState(
        qualityMenu = qualityMenu,
        chapterProgress = FullscreenChapterProgress(settings.chapterProgressAlwaysVisible, settings.onChapterProgressAlwaysVisibleChanged),
        transport = FullscreenTransport(
            playing = playing,
            positionMs = if (controlsVisible) {
                    if (seekPreviewMs >= 0L) seekPreviewMs else positionMs
                } else {
                    0L
                },
            durationMs = if (controlsVisible) durationMs else 0L,
            bufferedMs = if (controlsVisible) bufferedMs else 0L,
            speed = speed,
            seekLook = if (controlsVisible) fsSeekLook else 0f,
            scrubbing = controlsVisible && fsScrubbing,
        ),
        options = FullscreenPlaybackOptions(
            qualities = info?.qualities.orEmpty(),
            qualityId = quality?.id ?: 0,
            autoQuality = autoQuality,
            danmakuEnabled = settings.danmakuOn,
            autoPlayNext = fsAutoPlayNext,
            loopMode = fsLoopMode,
            mirror = fsMirror,
            resizeMode = fsResizeMode,
            colorAssist = fsColorAssist,
            audioOnly = fsAudioOnly,
            sleepAtMs = fsSleepAt,
            backgroundPlay = settings.backgroundPlay,
        ),
    )
}

@Composable
internal fun BoxScope.PlayerLockOverlay(ui: VideoPlayerUiStateHolder, fullscreen: Boolean, page: PlayerPageHost) {
    val PlayerUiState = page
    var fsLocked by ui.fsLocked
    var fsLockHint by ui.fsLockHint
    var controlsVisible by ui.controlsVisible
    var fsPanel by ui.fsPanel
    var fsInputOpen by ui.fsInputOpen
    var qualityMenu by ui.qualityMenu
    var speedMenu by ui.speedMenu
    // 全屏锁：未锁定时跟控件一起出现；锁定后点画面才短暂显示锁图标。
    if (fullscreen && fsLocked) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(15f)
                .pointerInput(Unit) {
                    detectTapGestures {
                        fsLockHint = true
                    }
                },
        )
    }
    if (fullscreen && ((fsLocked && fsLockHint) ||
            (!fsLocked && controlsVisible && fsPanel == FullscreenPanel.None && !ui.fsPanelTransitionVisible.value && !fsInputOpen))
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 10.dp)
                .size(50.dp)
                .zIndex(20f)
                .graphicsLayer { alpha = recommendationChromeOpacity(ui.recommendationDrawer.fraction) }
                .clickable(interactionSource = null, indication = null) {
                    fsLocked = !fsLocked
                    fsLockHint = false
                    if (fsLocked) {
                        controlsVisible = false
                        PlayerUiState.controlsVisible = false
                        fsPanel = FullscreenPanel.None
                        fsInputOpen = false
                        qualityMenu = false
                        speedMenu = false
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(44.dp).background(Color.Black.copy(alpha = 0.50f), CircleShape),
                contentAlignment = Alignment.Center) { LockGlyph(locked = fsLocked) }
        }
    }

}

@Composable
internal fun BoxScope.PlayerScrubOverlay(
    ui: VideoPlayerUiStateHolder, fullscreen: Boolean,
    positionMs: Long, durationMs: Long, bufferedMs: Long,
    chapters: List<com.aritxonly.bdfun.core.model.video.VideoChapter>,
    accentColor: Color,
) {
    val fsScrubbing by ui.fsScrubbing
    val fsBarPreviewMs by ui.fsBarPreviewMs
    val seekPreviewMs by ui.seekPreviewMs
    val fsSeekLook by ui.fsSeekLook
    if (fullscreen && fsScrubbing) {
        val portrait = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
            android.content.res.Configuration.ORIENTATION_PORTRAIT
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(if (portrait) 138.dp else 105.dp)
                .zIndex(11f)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)))),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(
                    start = if (portrait) 24.dp else 52.dp,
                    end = if (portrait) 14.dp else 42.dp,
                    bottom = if (portrait) 82.dp else 52.dp,
                )
                .zIndex(11f),
        ) {
            FullscreenSeekBar(
                positionMs = when {
                    fsBarPreviewMs >= 0L -> fsBarPreviewMs
                    seekPreviewMs >= 0L -> seekPreviewMs
                    else -> positionMs
                },
                durationMs = durationMs,
                bufferedMs = bufferedMs,
                onSeek = {},
                modifier = Modifier.fillMaxWidth(),
                externalPressed = true,
                externalLook = fsSeekLook,
                chapters = chapters,
                accentColor = accentColor,
            )
        }
    }


}

@Composable
internal fun PlayerSubtitleLayer(
    fullscreenInfo: FullscreenPlayerInfo, fullscreen: Boolean,
    ui: VideoPlayerUiStateHolder, positionMs: Long,
) {
    val fsAudioOnly by ui.fsAudioOnly
    val fsSubtitlesOn by ui.fsSubtitlesOn
    val fsPanel by ui.fsPanel
    val controlsVisible by ui.controlsVisible
    // 字幕层：控件自动隐藏后仍然保留当前句
    if (!fsAudioOnly && fsSubtitlesOn && fsPanel == FullscreenPanel.None &&
        !fullscreenInfo.subtitleCues.isEmpty()
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.BottomCenter,
        ) {
            SubtitleOverlay(
                cues = fullscreenInfo.subtitleCues,
                positionMs = positionMs,
                // 控件打开时字幕抬到进度条上方，控件收起时贴到底部。
                bottomPadding = if (controlsVisible) {
                    if (fullscreen) 116.dp else 52.dp
                } else {
                    if (fullscreen) 24.dp else 14.dp
                },
            )
        }
    }

}
