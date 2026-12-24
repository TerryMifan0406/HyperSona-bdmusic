package com.aritxonly.bdfun.feature.comment.application

import com.aritxonly.bdfun.core.model.comment.CommentItem
import com.aritxonly.bdfun.core.model.comment.CommentMention
import com.aritxonly.bdfun.core.model.user.UserProfile
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal data class CommentThreadState(val extra: List<CommentItem> = emptyList(), val deleted: Set<Long> = emptySet(), val latestLocalRpid: Long = 0L, val localRevision: Long = 0L)

/** 新发送回复和删除投影属于根楼作用域，切换根楼不沿用上一楼的本地条目。 */
internal class CommentThreadStateHolder(val actions: CommentActionsStateHolder, private val root: Long) {
    private val mutableState = MutableStateFlow(CommentThreadState())
    val state = mutableState.asStateFlow()
    private var closed = false
    val isActive get() = !closed && actions.isActive
    fun close() { closed = true }

    suspend fun send(
        text: String, parent: Long, profile: UserProfile?,
        atNameToMid: Map<String, Long> = emptyMap(), clock: () -> Long,
    ): Long? {
        if (!isActive) return null
        val result = actions.post(text, root, parent, atNameToMid = atNameToMid) ?: return null
        currentCoroutineContext().ensureActive()
        if (!isActive) return null
        val nowMs = clock()
        val item = localCommentItem(
            rpid = result,
            text = text,
            profile = profile,
            oid = 0L,
            root = root,
            parent = parent,
            nowMs = nowMs,
            mentions = atNameToMid.filterValues { it > 0L }.map { (name, mid) -> CommentMention(mid, name) },
        )
        // 按发送先后追加；展示层再把每条回复插到它回复的那条下面。
        addLocal(item)
        return result
    }
    fun addLocal(item: CommentItem) {
        if (isActive && item.root == root) mutableState.update { it.copy(extra = it.extra.filterNot { existing -> existing.rpid == item.rpid } + item, latestLocalRpid = item.rpid, localRevision = it.localRevision + 1) }
    }
    fun markDeleted(rpid: Long) { mutableState.update { it.copy(extra = it.extra.filterNot { item -> item.rpid == rpid }, deleted = it.deleted + rpid) } }
    fun clearLocal() { mutableState.update { it.copy(extra = emptyList()) } }
    suspend fun delete(rpid: Long): Boolean {
        if (!isActive) return false
        val ok = actions.delete(rpid)
        currentCoroutineContext().ensureActive()
        if (!isActive) return false
        if (ok) mutableState.update { it.copy(deleted = it.deleted + rpid) }
        return ok
    }
}
