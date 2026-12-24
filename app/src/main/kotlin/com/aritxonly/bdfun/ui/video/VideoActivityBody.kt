package com.aritxonly.bdfun.ui


import com.aritxonly.bdfun.presentation.common.PageClickSpec
import com.aritxonly.bdfun.ui.LocalVideoPageState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.ui.CommentScreen
import com.aritxonly.bdfun.ui.VideoScreen
import kotlinx.coroutines.launch

@Composable
internal fun VideoActivityBody(
    isLoggedIn: () -> Boolean, settings: com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings,
    scene: VideoActivityScene, layout: VideoActivityLayout, ui: VideoActivityPageStateHolder,
    pager: androidx.compose.foundation.pager.PagerState, scope: kotlinx.coroutines.CoroutineScope,
    navigation: VideoBrowsingPageActions,
    contentBackdrop: top.yukonga.miuix.kmp.blur.LayerBackdrop? = null,
    forceAutoPlay: Boolean,
) {
    val VideoPageBus = LocalVideoPageState.current
    val PlayerUiState = VideoPageBus.playerUi
    val pipMode = layout.pictureInPicture
    val pageFullscreen = layout.fullscreen
    val pageOverlayAlpha = layout.overlayAlpha
    val paneLayout = layout.paneLayout
    val splitPanes = layout.splitPanes
    val statusBarDp = layout.statusBarTop
    val playerTopInset = layout.playerTopInset
    val loadedVideo = scene.video
    val commentRequest = scene.commentRequest
    BindVideoDetailScrollTop(pageFullscreen, pager)
    var comments by ui.comments
    // 默认清晰度按「打开这个视频时」的网络二选一：网络类型只随 bvid 变化读一次，
    // 避免组合期反复访问系统网络接口；设置值本身仍参与观察，改完后新打开的视频即时生效。
    val cellularNetwork = remember(loadedVideo?.bvid) { navigation.isCellular() }
    val defaultQuality = com.aritxonly.bdfun.core.domain.defaultVideoQuality(
        cellular = cellularNetwork,
        wifiQuality = settings.wifiQualityPreference,
        cellularQuality = settings.cellularQualityPreference,
    )

    VideoPageBody(layout, ui, playerBottomPx = { VideoPageBus.playerBottomPx },
        contentBackdrop = contentBackdrop,
        detail = {
        VideoScreen(
            isLoggedIn = isLoggedIn,
            request = com.aritxonly.bdfun.ui.VideoScreenRequest(
                video = loadedVideo,
                defaultQuality = defaultQuality,
                openedFromVideoPage = navigation.hasPreviousVideo,
                initialCommentRoot = commentRequest.first,
                initialCommentTarget = commentRequest.second,
                initialSeekMs = commentRequest.third,
                epId = scene.epId,
                seasonId = scene.seasonId,
            ),
            presentation = com.aritxonly.bdfun.ui.VideoScreenPresentation(
                paneLayout = paneLayout,
                pictureInPicture = pipMode,
                autoRotate = settings.autoRotate,
                autoFullscreen = settings.autoFullscreen,
                autoExitFullscreen = settings.autoExitFullscreen,
                immersiveStatusBar = settings.videoImmersiveStatusBar,
                // 半屏播放限制到 720P，全屏恢复原档位。
                fullscreen = pageFullscreen,
                // 从 Activity 根部读到的状态栏高度，避免页面内部读成 0。
                statusBarTop = statusBarDp,
            ),
            events = com.aritxonly.bdfun.ui.VideoScreenEvents(
                onOpenComments = {
                    if (paneLayout.isSplit) scope.launch { pager.animateScrollToPage(1, animationSpec = PageClickSpec) }
                    else comments = it
                },
                onBack = navigation.onBack,
                onPlayRelated = { navigation.onOpenRelated(it, true) },
                onBrowseRelated = { navigation.onOpenRelated(it, false) },
                forceAutoPlay = forceAutoPlay,
                // Tab 条在覆盖层，通过这个单向通道拿到详情里的 stat.reply。
                onCommentCount = { ui.commentCount.value = it },
            ),
            pager = pager,
        )
    }, comments = { c, onBack ->
        val target = com.aritxonly.bdfun.core.domain.videoCommentTarget(c)
        key(c.bvid, c.aid, target.oid, target.type) {
            CommentScreen(
                request = CommentScreenRequest(aid = c.aid, upMid = if (c.isPgc) 0L else c.ownerMid,
                    title = c.title, bvid = c.bvid,
                    commentOid = target.oid, commentType = target.type),
                onBack = onBack,
                showCommentCount = false,
                layout = CommentScreenLayout(flatList = true, scrollTop = true),
            )
        }
    })
}

/** 视频详情「简介」Tab 的回到顶部：必须挂在页面壳内部注册，否则拿不到 LocalPageChromeState。 */
@Composable
private fun BindVideoDetailScrollTop(fullscreen: Boolean, pager: androidx.compose.foundation.pager.PagerState) {
    val detailList = LocalVideoDetailListState.current
    if (detailList != null && !fullscreen && pager.currentPage == 0) {
        RegisterScrollTop(detailList, "video_detail")
    }
}
