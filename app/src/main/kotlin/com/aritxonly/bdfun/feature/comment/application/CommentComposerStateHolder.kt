package com.aritxonly.bdfun.feature.comment.application

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.CommentImageRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal typealias CommentSender = suspend (String, String?) -> Boolean
internal data class CommentSendRequest(val text: String, val sender: CommentSender)

internal data class CommentDraftMention(val start: Int, val endExclusive: Int, val name: String, val mid: Long)

internal data class CommentComposerUiState(
    val draft: String = "",
    val showEmoji: Boolean = false,
    val editing: Boolean = false,
    val sending: Boolean = false,
    val uploading: Boolean = false,
    val pendingPictures: String? = null,
    val pendingPreview: String? = null,
    val failed: Boolean = false,
    val syncToDynamic: Boolean = false,
    val showMentionPicker: Boolean = false,
    val mentionTokens: List<CommentDraftMention> = emptyList(),
    val inlineMentionStart: Int? = null,
) {
    val mentions: Map<String, Long> get() = mentionTokens.associate { it.name to it.mid }
    val inlineMentionQuery get() = inlineMentionStart?.let { draft.substring(it + 1) }
}

/** 页面实例拥有草稿；附件与发送使用旧入口的读取/清空顺序，不改成乐观草稿合并。 */
internal class CommentComposerStateHolder(private val images: CommentImageRepository) {
    private val mutable = MutableStateFlow(CommentComposerUiState())
    val state = mutable.asStateFlow()
    private var closed = false

    fun close() {
        closed = true
        mutable.update { it.copy(sending = false, uploading = false) }
    }
    fun setDraft(value: String, previousSelectionStart: Int? = null, cursor: Int? = null): Int? {
        if (closed) return null
        val current = mutable.value
        val old = current.draft
        if (old == value) return null
        var start = old.commonPrefixWith(value).length
        var suffix = old.drop(start).commonSuffixWith(value.drop(start)).length
        // 光标可消除相同字符连续出现时前后缀匹配的歧义。
        if (previousSelectionStart != null && cursor != null && cursor in 0..value.length) {
            val candidateStart = minOf(previousSelectionStart, cursor)
            val candidateSuffix = value.length - cursor
            val candidateOldEnd = old.length - candidateSuffix
            if (candidateStart >= 0 && previousSelectionStart in candidateStart..candidateOldEnd &&
                old.regionMatches(0, value, 0, candidateStart) &&
                old.regionMatches(candidateOldEnd, value, cursor, candidateSuffix)
            ) {
                start = candidateStart
                suffix = candidateSuffix
            }
        }
        val oldEnd = old.length - suffix
        val newEnd = value.length - suffix
        val affected = current.mentionTokens.filter { token ->
            (start < token.endExclusive && oldEnd > token.start) ||
                (start == oldEnd && start > token.start && start < token.endExclusive) ||
                (oldEnd - start == 1 && newEnd == start && start == token.endExclusive &&
                    previousSelectionStart == token.endExclusive + 1 && old.getOrNull(start) == ' ')
        }
        val finalStart = affected.minOfOrNull { it.start }?.let { minOf(start, it) } ?: start
        val finalOldEnd = affected.maxOfOrNull { it.endExclusive }?.let { maxOf(oldEnd, it) } ?: oldEnd
        val normalized = if (finalStart == start && finalOldEnd == oldEnd) value
            else old.replaceRange(finalStart, finalOldEnd, value.substring(start, newEnd))
        val delta = normalized.length - old.length
        val tokens = current.mentionTokens.mapNotNull { token ->
            when {
                token in affected -> null
                token.endExclusive <= finalStart -> token
                token.start >= finalOldEnd -> token.copy(start = token.start + delta, endExclusive = token.endExclusive + delta)
                else -> null
            }
        }
        val inlineStart = current.inlineMentionStart?.let { offset ->
            when {
                offset < finalStart -> offset
                offset >= finalOldEnd -> offset + delta
                else -> null
            }
        }
        mutable.value = current.copy(draft = normalized, mentionTokens = tokens,
            showMentionPicker = if (current.inlineMentionStart != null) inlineStart != null else current.showMentionPicker,
            inlineMentionStart = inlineStart)
        return (finalStart + newEnd - start).takeIf { normalized != value }
    }
    fun appendEmoji(value: String) { if (!closed) mutable.update { it.copy(draft = it.draft + value) } }
    fun setEditing(value: Boolean) { if (!closed) mutable.update { it.copy(editing = value) } }
    fun showMentionPicker(show: Boolean) {
        if (!closed) mutable.update { it.copy(showMentionPicker = show, inlineMentionStart = null) }
    }
    fun beginInlineMention() {
        if (!closed) mutable.update {
            if (it.inlineMentionQuery != null) it
            else it.copy(draft = it.draft + "@", showMentionPicker = true, inlineMentionStart = it.draft.length)
        }
    }
    fun selectMention(name: String, mid: Long, replaceQuery: Boolean = false) {
        if (closed || name.isBlank() || mid <= 0) return
        mutable.update {
            val prefix = if (replaceQuery) it.inlineMentionStart?.let(it.draft::take) ?: it.draft else it.draft
            it.copy(draft = "$prefix@$name ", mentionTokens = it.mentionTokens.filter { token -> token.endExclusive <= prefix.length } +
                CommentDraftMention(prefix.length, prefix.length + name.length + 1, name, mid),
                showMentionPicker = false, showEmoji = false, inlineMentionStart = null)
        }
    }
    fun toggleSyncToDynamic() { if (!closed) mutable.update { it.copy(syncToDynamic = !it.syncToDynamic) } }
    fun toggleEmoji() { if (!closed) mutable.update { it.copy(showEmoji = !it.showEmoji, editing = true) } }

    /**
     * 按「回复对象」记住草稿（issue #144）：同一个视频里给 A 打了一半的话，
     * 走开去回复 B、再回来找 A，输入框要把上次对 A 写的内容捞回来。
     */
    private val drafts = mutableMapOf<String, Pair<String, List<CommentDraftMention>>>()
    private var activeKey: String? = "root"

    fun bindTarget(key: String) {
        if (closed || activeKey == key) return
        activeKey?.let { drafts[it] = mutable.value.draft to mutable.value.mentionTokens }
        activeKey = key
        val saved = drafts[key]
        mutable.update { it.copy(draft = saved?.first.orEmpty(), mentionTokens = saved?.second.orEmpty(),
            syncToDynamic = false, showMentionPicker = false, inlineMentionStart = null) }
    }

    /** 退出输入栏：先把当前草稿记在它对应的回复对象下面，再把界面状态清干净。 */
    fun saveAndDetach() {
        if (closed) return
        activeKey?.let { drafts[it] = mutable.value.draft to mutable.value.mentionTokens }
        mutable.update {
            it.copy(
                showEmoji = false, editing = false,
                pendingPictures = null, pendingPreview = null,
                uploading = false, failed = false, syncToDynamic = false,
                showMentionPicker = false, inlineMentionStart = null,
            )
        }
    }

    /** 发送成功：这份草稿已经用掉，不能下次再被捞回来。 */
    private fun forgetActiveDraft() {
        activeKey?.let { drafts.remove(it) }
    }

    /**
     * 整体退出输入：草稿、图片、表情面板、编辑态一起清掉。
     * 退出后再打开不应该「记得」上一次的内容和回复对象（issue #144）。
     */
    fun reset() {
        if (closed) return
        saveAndDetach()
        drafts.clear()
        activeKey = "root"
        mutable.update { it.copy(draft = "", mentionTokens = emptyList()) }
    }

    fun dismiss(onDismissEditor: () -> Unit, onClearTarget: () -> Unit) {
        if (closed) return
        mutable.update { it.copy(showEmoji = false, editing = false, syncToDynamic = false,
            showMentionPicker = false, inlineMentionStart = null) }
        onDismissEditor()
        // 焦点/IME 的同步回调可能刚提交文本，沿用原入口在收键盘后判断草稿的时机。
        val current = mutable.value
        if (current.draft.isBlank() && current.pendingPictures == null && current.pendingPreview == null) onClearTarget()
    }

    fun selectImage(reference: String): Boolean {
        if (closed) return false
        mutable.update { it.copy(pendingPreview = reference, uploading = true, failed = false) }
        return true
    }

    suspend fun upload(reference: String) {
        if (closed) return
        try {
            val result = images.upload(reference)
            currentCoroutineContext().ensureActive()
            if (closed) return
            mutable.update { it.copy(uploading = false) }
            val pictures = (result as? Outcome.Success)?.value
            if (pictures == null) mutable.update { it.copy(pendingPreview = null, failed = true) }
            else mutable.update { it.copy(pendingPictures = pictures) }
        } finally {
            if (!closed) mutable.update { it.copy(uploading = false) }
        }
    }

    fun beginSend(sender: () -> CommentSender?): CommentSendRequest? {
        val current = mutable.value
        val value = current.draft.trim()
        if (closed || (value.isEmpty() && current.pendingPictures == null) || current.sending || current.uploading) return null
        val selected = sender()
        if (selected == null) {
            mutable.update { it.copy(failed = true) }
            return null
        }
        mutable.update { it.copy(sending = true, failed = false) }
        return CommentSendRequest(value, selected)
    }

    suspend fun send(request: CommentSendRequest): Boolean {
        if (closed) return false
        try {
            val ok = try {
                request.sender(request.text, mutable.value.pendingPictures)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                false
            }
            currentCoroutineContext().ensureActive()
            if (closed) return false
            mutable.update { it.copy(sending = false) }
            if (ok) {
                forgetActiveDraft()
                mutable.update { it.copy(draft = "", pendingPictures = null, pendingPreview = null,
                    mentionTokens = emptyList(), syncToDynamic = false, showMentionPicker = false, inlineMentionStart = null) }
            } else mutable.update { it.copy(failed = true) }
            return ok
        } finally {
            if (!closed) mutable.update { it.copy(sending = false) }
        }
    }
}
