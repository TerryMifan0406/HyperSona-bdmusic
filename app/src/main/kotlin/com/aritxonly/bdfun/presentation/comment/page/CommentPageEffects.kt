package com.aritxonly.bdfun.ui

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.model.comment.CommentMention
import com.aritxonly.bdfun.feature.comment.application.commentPostTarget
import com.aritxonly.bdfun.feature.comment.application.threadReplyMessage
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
internal fun CommentPageEffects(runtime: CommentPageRuntime, layout: CommentScreenLayout, commentSectionIndex: Int) {
    val request = runtime.request
    LaunchedEffect(runtime.actions, layout.playerFullscreen) {
        if (layout.playerFullscreen) {
            runtime.ui.replySheetVisible = false
            runtime.menu.hide()
        }
    }
    val emotes = LocalRichTextDependencies.current.emotes
    LaunchedEffect(Unit) { emotes.ensure() }
    LaunchedEffect(runtime.list) { runtime.list.reset(request.query()) }
    LaunchedEffect(runtime.list) {
        runtime.list.state.map { it.loading }.distinctUntilChanged().collect { loading ->
            if (loading) runtime.threadController?.clearLocal()
        }
    }
    CommentPaginationEffect(runtime)
    val sectionScrollOffset = with(LocalDensity.current) {
        if (layout.immersiveStatusBar) -(TeakChromeDefaults.TopBarHeight - 8.dp).roundToPx() else 0
    }
    CommentSenderEffect(runtime, commentSectionIndex, sectionScrollOffset)
    if (!layout.playerFullscreen) CommentFocusEffect(runtime, commentSectionIndex)
}

@Composable
private fun CommentPaginationEffect(runtime: CommentPageRuntime) {
    val state by key(runtime.list) { runtime.list.state.collectAsState() }
    val listState = runtime.listState
    // 键里不再带 items.size/end：否则每翻一页都会重启 snapshotFlow，
    // 首帧还会重复触发一次加载判断；最新页码/结束态由 shouldLoadMore 在读时判断。
    LaunchedEffect(runtime.list, listState, state.query.sortHot) {
        snapshotFlow {
            val info = listState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: -1) to info.totalItemsCount
        }.collect { (last, count) ->
            if (runtime.list.shouldLoadMore(last, count)) runtime.list.loadMore()
        }
    }
}

@Composable
private fun CommentSenderEffect(runtime: CommentPageRuntime, sectionIndex: Int, sectionScrollOffset: Int) {
    val request = runtime.request
    val page = runtime.page
    val ui = runtime.ui
    DisposableEffect(runtime, sectionIndex, sectionScrollOffset) {
        if (request.commentType == 1) page.aid = request.aid
        val sender: suspend (String, String?, Boolean, Map<String, Long>) -> Boolean = sender@ { text, pictures, syncToDynamic, selectedMentions ->
            val visibleRoot = ui.replySheetTarget?.rpid?.takeIf { ui.replySheetVisible } ?: 0L
            val (root, parent) = commentPostTarget(page.replyTarget.root, page.replyTarget.parent, visibleRoot)
            val targetName = page.replyTarget.name
            val targetMid = page.replyTarget.mid
            // 回复楼里的某个人而不是楼主时，正文明确写出对象，否则服务端只会显示成回复楼主。
            val message = threadReplyMessage(text, targetName, parent, root)
            // 同时登记成真正的提及：对方能收到 @ 通知，正文里的 @ 也能点进主页。
            val replyMention = if (parent > 0L && parent != root && targetMid > 0L && !targetName.isNullOrBlank()) {
                mapOf(targetName to targetMid)
            } else {
                emptyMap()
            }
            val atNameToMid = selectedMentions.filterKeys { "@$it" in text } + replyMention
            val mentions = atNameToMid.map { (name, mid) -> CommentMention(mid, name) }
            val result = runtime.actions.post(message, root, parent, pictures, atNameToMid, syncToDynamic)
                ?: return@sender false
            currentCoroutineContext().ensureActive()
            if (!runtime.actions.isActive) return@sender false
            page.dependencies.sentHistory.record("comment", text, request.bvid, request.title)
            val local = runtime.localComment(message, result, root, parent, mentions)
            if (root <= 0L) {
                runtime.list.prependLocal(local)
                runtime.scope.launch {
                    runtime.listState.animateScrollToItem(sectionIndex, sectionScrollOffset)
                    runtime.flashComment(local.rpid)
                }
            } else {
                val attached = runtime.list.addLocalPreviewReply(root, local)
                val visibleThread = runtime.threadController?.takeIf {
                    ui.replySheetVisible && ui.replySheetTarget?.rpid == root && it.isActive
                }
                if (visibleThread != null) visibleThread.addLocal(local)
                else if (attached) runtime.flashComment(local.rpid)
            }
            runtime.context.showToast("回复成功")
            true
        }
        page.commentSender = sender
        onDispose { if (page.commentSender === sender) page.commentSender = null }
    }
}

@Composable
private fun CommentFocusEffect(runtime: CommentPageRuntime, sectionIndex: Int) {
    val root = runtime.request.focusRootRpid
    val target = runtime.request.focusTargetRpid
    if (root <= 0L) return
    LaunchedEffect(runtime.list, runtime.replies, root, target) {
        val key = "$root:$target"
        val ui = runtime.ui
        if (ui.consumedFocusKey == key) return@LaunchedEffect
        val nested = target > 0L && target != root
        // 楼中楼接口自带根评论，热评列表没有这层楼也能打开，且不重复拉取第一页。
        if (nested && runtime.openMessageThread(root, target)) {
            ui.consumedFocusKey = key
            return@LaunchedEffect
        }
        // 旧响应缺少根评论时保留列表回退。不要让分页更新取消正在执行的定位。
        while (isActive && !ui.replySheetVisible) {
            val state = runtime.list.state.first { !it.loading && !it.loadingMore }
            if (ui.replySheetVisible) return@LaunchedEffect
            val index = state.items.indexOfFirst { it.rpid == root }
            if (index >= 0) {
                if (nested) runtime.openReplySheet(state.items[index], target)
                ui.consumedFocusKey = key
                if (!nested) {
                    try {
                        runtime.listState.animateScrollToItem(sectionIndex + index + 1)
                    } finally {
                        runtime.flashComment(root)
                    }
                }
                return@LaunchedEffect
            }
            if (state.end || state.error != null || state.page !in 1..4) return@LaunchedEffect
            runtime.list.loadMore()
        }
    }
}
