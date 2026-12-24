package com.aritxonly.bdfun.ui

import androidx.compose.foundation.pager.PagerState
import com.aritxonly.bdfun.feature.video.presentation.observeVideoFeatureState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope

@Composable
fun VideoDetailEntry(
    isLoggedIn: () -> Boolean, request: VideoScreenRequest, presentation: VideoScreenPresentation, events: VideoScreenEvents,
    pager: PagerState, ports: VideoDetailScreenPorts,
) {
    val holders = rememberVideoScreenStateHolders(request, ports.state, ports.effects.publishFullscreen)
    // 稍后再看入口：按当前 bvid 取本地合集，塞进详情后选集/连播都走合集系统。
    val localCollection = ports.localCollectionFor(request.video.bvid)
    androidx.compose.runtime.LaunchedEffect(request.video.bvid, localCollection.first) {
        holders.controllers.detail.setLocalCollection(localCollection.first, localCollection.second)
    }
    val collected = key(request.video.bvid) {
        observeVideoFeatureState(holders.controllers.detail, holders.controllers.selection,
            holders.controllers.interaction, holders.metadata)
    }
    val (detail, selection, interaction, metadata) = collected
    val portraitMode = LocalPortraitMode.current
    LaunchedEffect(request.video.bvid, detail.error, detail.playError) {
        if (portraitMode?.active == true && (detail.error != null || detail.playError != null)) {
            portraitMode.failedVideo = request.video.bvid
        }
    }
    // 只更新当前标识；真正退出时仍由 Activity 清理读取缓存。
    LaunchedEffect(selection.bvid) { ports.publishBvid(selection.bvid) }
    // Tab 在 Activity 覆盖层里，拿不到 read.detail，评论数只能单向发布出去。
    // 换集/PGC 换集/缓存恢复都会替换 detail，这里跟着刷。
    val commentCount = detail.detail?.reply ?: 0L
    LaunchedEffect(commentCount) { events.onCommentCount(commentCount) }
    val playing by holders.ui.playing
    val qualities = detail.playInfo?.qualities.orEmpty()
    val selectedQuality = if (selection.autoQuality) {
        ports.automaticQuality.select(qualities)
    } else {
        qualities.firstOrNull { it.id == selection.quality } ?: qualities.firstOrNull()
    }
    // 半屏不再压清晰度：设置里选多少就是多少，「自动」档则由自动选档器按网络决定。
    // 之前「半屏先 720P、全屏再升级」的策略会让手动选的最高档在小窗里被悄悄降掉。
    val quality = selectedQuality
    // 用当前清晰度/详情/入口快照的真实宽高比判断竖屏视频；都读不到才按原来的 16:9 处理。
    val videoAspectRatio = resolveVideoAspectRatio(quality, detail.detail, request.video)
    val inlineLayout = rememberVideoInlineLayout(selection.bvid, playing, pager.currentPage,
        presentation.paneLayout, presentation.immersiveStatusBar, presentation.statusBarTop, ports.collapse,
        videoAspectRatio)
    val scope = rememberCoroutineScope()
    val actions = rememberVideoDetailActions(isLoggedIn, request, holders, scope, events.onBack, ports.actionHost)
    val content = VideoScreenContent(request.video, detail, selection, interaction, metadata, quality, isLoggedIn())
    BindVideoDetailEffects(request, content, holders, actions, pager, ports.load, ports.effects,
        presentation.autoRotate, autoFullscreen = presentation.autoFullscreen)
    ports.slots.layout(VideoDetailLayoutContent(request, presentation, events, pager, inlineLayout,
        holders, content, actions, scope))
    ports.slots.sheets(holders.ui, interaction, actions)
}
