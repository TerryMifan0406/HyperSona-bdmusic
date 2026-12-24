package com.aritxonly.bdfun.ui

import android.content.Context
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.aritxonly.bdfun.core.domain.CommentQuery
import com.aritxonly.bdfun.core.model.comment.CommentItem
import com.aritxonly.bdfun.core.model.comment.CommentMention
import com.aritxonly.bdfun.feature.comment.application.CommentListStateHolder
import com.aritxonly.bdfun.feature.comment.application.localCommentItem
import com.aritxonly.bdfun.feature.comment.application.CommentActionsStateHolder
import kotlinx.coroutines.*

internal class CommentPageRuntime(
    val request: CommentScreenRequest,
    val ui: CommentPagePresentationStateHolder,
    val page: VideoPagePresentationState,
    val list: CommentListStateHolder,
    val actions: CommentActionsStateHolder,
    val replies: CommentListStateHolder,
    val menu: CommentMenuStateHolder,
    val listState: LazyListState,
    val scope: CoroutineScope,
    val context: Context,
) {
    var threadController: com.aritxonly.bdfun.feature.comment.application.CommentThreadStateHolder?
        get() = ui.threadController
        set(value) { ui.threadController = value }

    /** 刚发出的评论/回复先按本地内容显示；刷新后由 API 结果取代。 */
    fun localComment(
        text: String, rpid: Long, root: Long = 0L, parent: Long = 0L,
        mentions: List<CommentMention> = emptyList(),
    ): CommentItem =
        localCommentItem(
            rpid = rpid,
            text = text,
            profile = page.dependencies.comments.session.value,
            oid = request.commentOid.toLongOrNull() ?: 0L,
            root = root,
            parent = parent,
            nowMs = System.currentTimeMillis(),
            mentions = mentions,
        )

    /** 定位/发送成功后闪一下灰：与设置页按压同款，900ms 后清掉高亮。 */
    fun flashComment(rpid: Long) {
        ui.highlightRpid = rpid
        ui.flashSeq++
        scope.launch {
            delay(900)
            if (ui.highlightRpid == rpid) ui.highlightRpid = 0L
        }
    }

    fun startReply(target: CommentItem) {
        if (!actions.isActive) return
        val root = if (target.root > 0) target.root else target.rpid
        page.replyTarget.set(target.uname, target.mid, root, target.rpid, target.message)
        page.requestReplyFocus++
    }
    fun toggleLike(target: CommentItem) {
        scope.launch { actions.toggleLike(target)?.let { context.showToast(it) } }
    }
    fun toggleDislike(target: CommentItem) {
        scope.launch { actions.toggleDislike(target)?.let { context.showToast(it) } }
    }
    fun openReplySheet(target: CommentItem, focusRpid: Long = 0L) {
        if (!actions.isActive) return
        showReplySheet(target, focusRpid)
        scope.launch { replies.reset(request.query(target.rpid, sortHot = false)) }
    }
    suspend fun openMessageThread(root: Long, focus: Long): Boolean {
        if (ui.replySheetVisible || !actions.isActive) return false
        val query = request.query(root, sortHot = false)
        replies.reset(query)
        val loaded = replies.state.value
        if (!actions.isActive || ui.replySheetVisible || loaded.query != query) return false
        val comment = loaded.threadRoot ?: return false
        showReplySheet(comment, focus)
        return true
    }
    private fun showReplySheet(target: CommentItem, focusRpid: Long) {
        threadController?.clearLocal()
        ui.replySheetTarget = target
        ui.replySheetFocusRpid = focusRpid
        ui.replySheetVisible = true
    }
    fun loadReplySheetPage(target: CommentItem, next: Int, sortHot: Boolean) {
        scope.launch {
            if (next <= 1) replies.reset(request.query(target.rpid, sortHot))
            else replies.loadMore()
        }
    }
}
internal fun CommentScreenRequest.query(root: Long = 0L, sortHot: Boolean = true) =
    CommentQuery(commentOid, commentType, upMid, root, sortHot)

@Composable
internal fun rememberCommentPageRuntime(request: CommentScreenRequest): CommentPageRuntime {
    val ui = remember { CommentPagePresentationStateHolder() }
    val page = LocalVideoPageState.current
    val parent = rememberCoroutineScope()
    val dependencies = LocalVideoPageState.current.dependencies.comments
    val owner = dependencies.session.identity
    val generation by dependencies.likeGeneration.collectAsState()
    val context = LocalContext.current
    val list = remember(owner, generation, page, request.bvid, request.commentOid, request.commentType) { dependencies.controllers.list(request.query()) }
    val actions = remember(owner, generation, page, request.bvid, request.commentOid, request.commentType) { dependencies.controllers.actions(request.query()) }
    val replies = remember(owner, generation, page, request.bvid, request.commentOid, request.commentType) { dependencies.controllers.list(request.query()) }
    val scope = remember(list, actions, replies) {
        CoroutineScope(parent.coroutineContext + SupervisorJob(parent.coroutineContext[Job]))
    }
    DisposableEffect(list, actions, replies) {
        onDispose { list.close(); replies.close(); actions.close(); scope.cancel() }
    }
    val menu = remember(actions, list, replies, ui, context, scope, request.bvid) {
        CommentMenuStateHolder(context, scope, actions, request.bvid, reply@ { target ->
            if (!actions.isActive) return@reply
            val root = if (target.root > 0) target.root else target.rpid
            page.replyTarget.set(target.uname, target.mid, root, target.rpid, target.message)
            page.requestReplyFocus++
        }, { item ->
            if (item.root > 0L) {
                list.removePreviewReply(item.root, item.rpid)
                if (ui.replySheetTarget?.rpid == item.root) {
                    replies.remove(item.rpid)
                    ui.threadController?.markDeleted(item.rpid)
                }
            } else {
                list.remove(item.rpid)
                if (ui.replySheetTarget?.rpid == item.rpid) ui.replySheetVisible = false
            }
        })
    }
    val listState = rememberLazyListState()
    return remember(request, ui, page, list, actions, replies, menu, listState, scope, context) {
        CommentPageRuntime(request, ui, page, list, actions, replies, menu, listState, scope, context)
    }
}
