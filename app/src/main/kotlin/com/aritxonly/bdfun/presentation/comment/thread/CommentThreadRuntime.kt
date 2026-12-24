package com.aritxonly.bdfun.ui

import android.content.Context
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.aritxonly.bdfun.core.domain.CommentQuery
import com.aritxonly.bdfun.core.model.comment.CommentItem
import com.aritxonly.bdfun.feature.comment.application.CommentThreadStateHolder
import kotlinx.coroutines.*

internal class CommentThreadRuntime(
    val controller: CommentThreadStateHolder,
    val transient: CommentThreadPresentationStateHolder,
    val scope: CoroutineScope,
    val context: Context,
    val listState: LazyListState,
) {
    val actions get() = controller.actions
    /** 定位/发送成功后闪一下灰：与设置页按压同款，900ms 后清掉高亮。 */
    fun flash(rpid: Long) {
        transient.flashRpid = rpid
        transient.flashSeq++
        scope.launch {
            delay(900)
            if (transient.flashRpid == rpid) transient.flashRpid = 0L
        }
    }
    fun toggleLike(item: CommentItem) {
        scope.launch { actions.toggleLike(item)?.let { context.showToast(it) } }
    }
}

@Composable
internal fun rememberCommentThreadRuntime(input: CommentThreadInput): CommentThreadRuntime {
    val dependencies = LocalVideoPageState.current.dependencies.comments
    val owner = dependencies.session.identity
    val generation by dependencies.likeGeneration.collectAsState()
    val page = LocalVideoPageState.current
    val parent = rememberCoroutineScope()
    val actions = remember(owner, generation, page, input.commentOid, input.commentType, input.comment.rpid) {
        dependencies.controllers.actions(CommentQuery(input.commentOid, input.commentType, 0, input.comment.rpid))
    }
    val controller = remember(actions) { CommentThreadStateHolder(actions, input.comment.rpid) }
    val scope = remember(controller) { CoroutineScope(parent.coroutineContext + SupervisorJob(parent.coroutineContext[Job])) }
    DisposableEffect(controller) { onDispose { controller.close(); actions.close(); scope.cancel() } }
    val transient = remember(owner, input.commentOid, input.commentType, input.comment.rpid) {
        CommentThreadPresentationStateHolder()
    }
    return CommentThreadRuntime(controller, transient, scope, LocalContext.current, rememberLazyListState())
}
