package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.BrandPink
import com.aritxonly.bdfun.ui.TeakIcon
import com.aritxonly.bdfun.cast.CastDialog
import com.aritxonly.bdfun.cast.CastRequestState
import com.aritxonly.bdfun.feature.video.presentation.VideoPlaybackPlatform

/** 平台动作/资源按原页面装配；各getter与slot保留原条件分支中的读取时机。 */
@Composable
internal fun rememberPlayerRenderPorts(
    playback: VideoPlaybackPlatform, media: VideoMediaInput, presentation: VideoPlayerPresentation,
    actions: VideoPlayerActions, ui: VideoPlayerUiStateHolder,
): PlayerRenderPorts {
    val context = LocalContext.current
    val page = LocalVideoPageState.current
    val settings = page.settings
    // 全屏播放 60 / 全屏操作 120；半屏不锁，避免评论列表被压到 60。
    BindPlayerWindowRefreshRate(playback, ui, presentation.fullscreen)
    val viewer = com.aritxonly.bdfun.AppGraph.session.value
    // 全屏 chrome 与互动弹幕共用同一份头像 slot，关注弹幕直接复用它。
    val fullscreenChrome = rememberFullscreenChromeAssembly()
    val fsActions = VideoFullscreenActionBindings(
        context, playback, presentation.fullscreenInfo, actions, ui, page,
        onCast = rememberCastRequest(media, presentation.fullscreenInfo.currentCid, ui),
        dolbyVision = {
            playback.videoOutputTarget.value?.mode == com.aritxonly.bdfun.core.application.PlaybackVideoOutputMode.DolbyVision
        },
    ).create()
    // 全屏/半屏共用 onCast 写请求状态，这里统一挂一个投屏面板，避免复制第二份入口。
    val castUrl = CastRequestState.url
    // 半屏时投屏面板从播放器下边界开始，避免盖住正在看的画面；全屏仍用原高度。
    val castMaxHeight = rememberVideoSheetMaxHeight(
        playerBottomPx = if (presentation.fullscreen) 0f else page.playerBottomPx,
        fullscreen = presentation.fullscreen,
    )
    CastDialog(visible = castUrl != null, url = castUrl,
        onDismiss = CastRequestState::clear, maxBodyHeight = castMaxHeight)
    // CDN 选择器按页面持有：装配层创建、离开页面关闭；展示层只拿实例，不直接查全局容器。
    val cdnSettings = androidx.compose.runtime.remember {
        com.aritxonly.bdfun.AppGraph.settingsCdnStateHolder()
    }
    androidx.compose.runtime.DisposableEffect(cdnSettings) {
        onDispose { cdnSettings.close() }
    }
    return PlayerRenderPorts(
        page = page,
        gestures = PlayerGestureOptions({ settings.gestureBrightnessVolume }, { settings.boostDefaultSpeed },
            { settings.gestureCenterFullscreen }, { settings.gestureBoostSwipe },
            { settings.vibrationEnabled }),
        fullscreenActions = fsActions,
        picture = VideoPictureSettings(
            settings.progressBarMode,
            settings.hotDanmakuEnabled,
            BrandPink,
            settings.danmakuStroke,
            hotDanmakuTextScale = if (presentation.fullscreen) settings.danmakuScaleFullscreen else settings.danmakuScaleInline,
            danmakuOpacity = settings.danmakuOpacity,
            playIcon = TeakIcon.PlayerPlay,
            chapterProgressAlwaysVisible = settings.chapterProgressAlwaysVisible,
        ),
        surface = rememberPlayerSurfaceSlots(),
        feedback = playerFeedbackSlots(playback, media.bvid, presentation.fullscreenInfo.currentCid) {
            settings.showFullscreenRecommendations
        },
        cover = { cover, modifier -> InlinePlayerCover(cover, modifier) },
        inlineAppearance = ::inlinePlayerAppearance,
        fullscreenVisuals = {
            PlayerFullscreenVisuals(fullscreenChrome.appearance, fullscreenChrome.slots, settings.danmakuOn, settings.backgroundPlay,
                chapterProgressAlwaysVisible = settings.chapterProgressAlwaysVisible,
                onChapterProgressAlwaysVisibleChanged = { settings.chapterProgressAlwaysVisible = it },
                chapterSheetMaxHeight = castMaxHeight,
                viewerVip = viewer?.vip == true)
        },
        danmakuComposer = PlayerDanmakuComposePorts(
            { page.styledDanmakuSender },
            allowVipColor = viewer?.vip == true,
            allowUpIdentity = viewer != null && viewer.mid > 0 && viewer.mid == page.danmakuOwnerMid,
        ),
        danmakuOverlays = { visible ->
            if (visible && !settings.danmakuBlockAdvanced && !ui.fsAudioOnly.value) {
                SpecialVideoDanmakuOverlay(media.danmaku, playback, ui, page.aid, presentation.fullscreenInfo.currentCid)
                if (settings.videoInteraction) {
                    PlayerCommandOverlays(playback, page.aid, presentation, actions.interaction, ui, fullscreenChrome.slots.avatar)
                }
            }
            DanmakuSelectionActions(playback, presentation.fullscreenInfo.currentCid)
        },
        inlineMore = { PlayerInlineMore(playback, media, presentation, actions, fsActions, ui, cdnSettings) },
    )
}

@Composable
private fun BoxScope.PlayerCommandOverlays(
    playback: VideoPlaybackPlatform,
    aid: Long,
    presentation: VideoPlayerPresentation,
    interaction: VideoInteractionActions,
    ui: VideoPlayerUiStateHolder,
    avatar: @Composable (String, Modifier) -> Unit,
) {
    val info = presentation.fullscreenInfo
    DanmakuCommandOverlay(
        playback, aid, info.currentCid, interaction, info.liked,
        authorFace = info.authorFace,
        followed = info.followed,
        avatar = avatar,
        chrome = CommandPlayerChrome(
            fullscreen = presentation.fullscreen,
            controlsVisible = ui.controlsVisible.value,
            modalVisible = ui.fsPanelTransitionVisible.value || ui.fsInputOpen.value,
        ),
    )
}

private fun playerFeedbackSlots(
    playback: VideoPlaybackPlatform, bvid: String, cid: Long,
    showFullscreenRecommendations: () -> Boolean,
) = PlayerFeedbackSlots(
    buffering = { modifier ->
        if (com.aritxonly.bdfun.ui.LocalPortraitMode.current?.active == true) {
            com.aritxonly.teakui.chrome.TeakLoadingIndicator(modifier = modifier, label = "正在加载…")
        } else TvBuffering(modifier = modifier, tvSize = 26.4.dp, transferredBytes = { playback.transferredBytes })
    },
    seekThumbnail = { position, modifier -> PlayerSeekThumbnail(bvid, cid, position, modifier) },
    endedRecommendations = playerEndedRecommendationSlots,
    showFullscreenRecommendations = showFullscreenRecommendations,
)
