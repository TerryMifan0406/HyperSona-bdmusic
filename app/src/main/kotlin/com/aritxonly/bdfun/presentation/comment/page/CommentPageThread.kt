package com.aritxonly.bdfun.ui

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Composable
internal fun CommentPageThread(runtime: CommentPageRuntime, layout: CommentScreenLayout, fullscreenProgress: State<Float>? = null) {
    val host = LocalCommentThreadOverlayHost.current
    // 全屏评论面板自己就在最上层，楼中楼直接铺在评论页上；页面没提供覆盖槽时同理。
    if (host == null || fullscreenProgress != null) {
        CommentThreadSheetFor(runtime, layout, fullscreenProgress)
        return
    }
    // 普通页面：只把楼中楼登记给页面顶层渲染，否则 Tab 条 / 回复条会压在面板上。
    val binding = remember(runtime) { CommentThreadOverlayBinding(runtime) }
    SideEffect { binding.layout = layout }
    DisposableEffect(binding, host) {
        host.attach(binding)
        onDispose { host.detach(binding) }
    }
}

/** 楼中楼宿主内容；评论页与页面顶层共用同一份，参数派生和原来的实现逐行对应。 */
@Composable
internal fun CommentThreadSheetFor(runtime: CommentPageRuntime, layout: CommentScreenLayout, fullscreenProgress: State<Float>? = null) {
    val state by key(runtime.replies) { runtime.replies.state.collectAsState() }
    val request = runtime.request
    val ui = runtime.ui
    val density = LocalDensity.current
    val statusTop = rememberStatusBarTop()
    // 动态没有播放器，面板顶边最多停在返回键下面。
    val threadMinTopPx = if (layout.threadPaneWidth != null && layout.threadPlayerBottom != null) {
        with(density) { layout.threadPlayerBottom.toPx() }
    } else if (layout.bare) with(density) { (statusTop + 56.dp).toPx() } else 0f
    val sheetTarget = ui.replySheetTarget
    if (sheetTarget != null && !layout.playerFullscreen) {
        CommentThreadSheet(
            input = CommentThreadInput(
                visible = ui.replySheetVisible, comment = sheetTarget, replies = state.items,
                loading = state.loading || state.loadingMore,
                end = state.end || (ui.replySheetFocusRpid > 0L && state.error != null),
                commentOid = request.commentOid, commentType = request.commentType,
                bvid = request.bvid, videoTitle = request.title, sortHot = state.query.sortHot,
            ),
            viewport = CommentThreadViewport(
                focusRpid = ui.replySheetFocusRpid,
                minTopPx = threadMinTopPx, playerBottomDp = layout.threadPlayerBottom, paneWidth = layout.threadPaneWidth,
            ),
            navigation = CommentThreadNavigation(
                onToggleSort = { runtime.scope.launch {
                    runtime.threadController?.clearLocal()
                    runtime.replies.reset(request.query(sheetTarget.rpid, !state.query.sortHot))
                } },
                onLoadMore = { runtime.loadReplySheetPage(sheetTarget, state.page + 1, state.query.sortHot) },
                onDismiss = {
                    // 保留 target，等待原面板退场弹簧结束。
                    ui.replySheetVisible = false
                    ui.replySheetFocusRpid = 0L
                },
            ),
            runtime = runtime,
            flatList = layout.flatList,
            animationsEnabled = com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings.current.animationsEnabled,
            fullscreenProgress = fullscreenProgress,
        )
    }
}
