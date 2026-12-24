package com.aritxonly.bdfun.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.Composable
import com.aritxonly.bdfun.core.common.messageOr
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun androidx.compose.foundation.layout.BoxScope.VideoDetailContentPager(
    request: VideoScreenRequest, presentation: VideoScreenPresentation,
    pager: androidx.compose.foundation.pager.PagerState, inlineLayout: VideoInlineLayout,
    pageUi: VideoDetailUiStateHolder, description: VideoDescriptionStateHolder,
    content: VideoScreenContent, actions: VideoDetailRenderActions, slots: VideoDetailPagerSlots,
) {
    val colors = MiuixTheme.colorScheme
    val fullscreen by pageUi.fullscreen
    val metaReady by pageUi.metaReady
    val pictureInPicture = presentation.pictureInPicture
    val paneLayout = presentation.paneLayout
    val splitPanes = paneLayout.isSplit && !fullscreen && !pictureInPicture
    val statusBarTop = presentation.statusBarTop
    val playerBlockHeight = inlineLayout.playerBlockHeight
    val tailSlots = slots.tail
    val collapseConnection = inlineLayout.collapseConnection
    val maxSheetHeight = tailSlots.sheetHeight()
    VideoDetailPager(
        VideoDetailPaneState(fullscreen, pictureInPicture, splitPanes, paneLayout, playerBlockHeight, statusBarTop),
        pager, collapseConnection,
        metadata = { VideoScreenMetadata(content, pageUi, description, actions.metadata, slots) },
        tail = {
            // 分P/收藏/更多/投屏统一以播放器下沿为最高点：顶边刚好贴着视频底部那条线，
            // 不再额外扣 32dp（拖拽条 + 间隙），否则永远差一截。
            videoScreenTail(content, metaReady, colors.onBackgroundVariant, actions, tailSlots, maxSheetHeight)
        },
        comments = { paneWidth ->
            VideoScreenComments(request, presentation, pager, inlineLayout, pageUi, content, paneWidth, slots)
        },
    )
}

@Composable
private fun VideoScreenMetadata(
    content: VideoScreenContent, ui: VideoDetailUiStateHolder,
    description: VideoDescriptionStateHolder, actions: VideoMetadataActions, slots: VideoDetailPagerSlots,
) {
    val detail = content.read.detail
    val video = content.video
    val metaReady by ui.metaReady
    val upFollowers = content.metadata.followers
    val upVideos = content.metadata.videos
    val onlineCount = content.metadata.onlineCount
    val onlineText = content.metadata.onlineText
    val interactionState = content.interaction
    val metadata = slots.metadata()
    VideoMetadataSection(
        VideoMetadataContent(detail, video, metaReady, upFollowers, upVideos, onlineCount, onlineText,
            content.metadata.tags),
        interactionState, description,
        actions,
        appearance = metadata.appearance, slots = metadata.slots,
    )
}

private fun androidx.compose.foundation.lazy.LazyListScope.videoScreenTail(
    content: VideoScreenContent, metaReady: Boolean,
    textColor: Color, actions: VideoDetailRenderActions, tailSlots: VideoDetailTailSlots,
    maxSheetHeight: androidx.compose.ui.unit.Dp,
) {
    val detail = content.read.detail
    val currentCid = content.selection.cid
    val error = content.read.error?.messageOr("加载失败")
    val related = content.read.related
    val subscription = if (detail != null && detail.ugcSeasonId > 0L && !detail.isPgc && content.read.localItems.isEmpty()) {
        VideoCollectionSubscription(content.interaction.seasonFav == true,
            !content.interaction.seasonFavBusy && (!content.loggedIn || content.interaction.seasonFav != null),
            actions.onToggleSeasonFavorite)
    } else null
    videoLocalCollection(content.read.localItems, content.read.localTitle, detail, metaReady, tailSlots, maxSheetHeight, actions.onRelated)
    videoDetailTail(detail, metaReady, currentCid, error, related,
        textColor, actions.onPage,
        onRelated = actions.onRelated, slots = tailSlots, maxSheetHeight = maxSheetHeight, subscription = subscription)
}

@Composable
private fun VideoScreenComments(
    request: VideoScreenRequest, presentation: VideoScreenPresentation,
    pager: androidx.compose.foundation.pager.PagerState, inlineLayout: VideoInlineLayout,
    ui: VideoDetailUiStateHolder, content: VideoScreenContent, paneWidth: Dp, slots: VideoDetailPagerSlots,
) {
    val detail = content.read.detail
    val fullscreen by ui.fullscreen
    val splitPanes = presentation.paneLayout.isSplit && !fullscreen && !presentation.pictureInPicture
    val statusBarTop = presentation.statusBarTop
    val playerBlockHeight = inlineLayout.playerBlockHeight
    val initialCommentRoot = request.initialCommentRoot
    val initialCommentTarget = request.initialCommentTarget
    val d = detail
    if (d != null) {
        slots.comments(VideoCommentPane(
            detail = d, root = initialCommentRoot, target = initialCommentTarget,
            // 竖屏：评论列表自己会补一次状态栏，这里按「tab 行底边 + 12dp」反算，
            // 不再用固定 24+36：既贴合 tab，也不会在高状态栏机型上离得太远。
            // 横屏分栏：tab 行在详情栏顶部自带状态栏，只需要 52dp 行高。
            topInset = if (splitPanes) 52.dp else {
                val tabRowBottom = playerBlockHeight + 52.dp
                // 沉浸状态栏下评论区直接顶在 tab 下面，视觉上离得太近；
                // 只给沉浸态多留 8dp，非沉浸保持原 12dp 间距不变。
                val gap = if (presentation.immersiveStatusBar) 20.dp else 12.dp
                // 列表自己会补一次状态栏：非沉浸时 Column 有 statusBarsPadding。
                // 沉浸态状态栏被播放器窗口隐藏（insets 为 0），这段补位是 0；
                // 不能再按 statusBarTop 反算，否则首行「按热度」会缩进 tab 里被盖住。
                val listStatusInset = if (presentation.immersiveStatusBar) 0.dp else statusBarTop
                (tabRowBottom + gap - listStatusInset - 4.dp).coerceAtLeast(0.dp)
            },
            trackBackProgress = pager.currentPage == 1,
            threadPlayerBottom = if (splitPanes) statusBarTop + 52.dp else playerBlockHeight,
            threadPaneWidth = if (splitPanes) paneWidth else null,
            fullscreen = fullscreen,
            compactHeaderSpacing = !splitPanes,
        ))
    }
}
