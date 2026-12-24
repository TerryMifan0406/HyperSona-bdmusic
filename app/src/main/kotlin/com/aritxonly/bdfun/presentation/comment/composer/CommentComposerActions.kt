package com.aritxonly.bdfun.ui

import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.aritxonly.bdfun.feature.comment.application.CommentComposerStateHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal class CommentComposerActions(
    private val controller: CommentComposerStateHolder,
    private val page: VideoPagePresentationState,
    private val scope: CoroutineScope,
    private val focusRequester: FocusRequester,
    private val focusManager: FocusManager,
    private val keyboard: SoftwareKeyboardController?,
    private val expandedVideoStyle: Boolean = false,
    val pickImage: () -> Unit,
) {
    fun editDraft(previous: TextFieldValue, proposed: TextFieldValue): TextFieldValue {
        if (previous.text == proposed.text) return proposed
        val correctedCursor = controller.setDraft(proposed.text, previous.selection.min, proposed.selection.end)
            ?: return proposed
        return TextFieldValue(controller.state.value.draft, selection = TextRange(correctedCursor))
    }
    fun toggleSyncToDynamic() = controller.toggleSyncToDynamic()
    fun pickEmoji(value: String) = controller.appendEmoji(value)
    fun insertMention() {
        if (expandedVideoStyle && controller.state.value.showEmoji) controller.toggleEmoji()
        if (expandedVideoStyle) controller.beginInlineMention() else controller.showMentionPicker(true)
        if (expandedVideoStyle) { focusReply(); keyboard?.show() }
    }
    fun closeMentionPicker() {
        controller.showMentionPicker(false)
        if (expandedVideoStyle) { focusReply(); keyboard?.show() }
    }
    fun selectMention(name: String, mid: Long) {
        controller.selectMention(name, mid, replaceQuery = expandedVideoStyle)
        scope.launch {
            kotlinx.coroutines.delay(80)
            focusReply()
            keyboard?.show()
        }
    }
    fun focusChanged(focused: Boolean) {
        if (focused) {
            controller.setEditing(true); page.replyEditing = true
        } else if (!expandedVideoStyle && !controller.state.value.showEmoji) {
            controller.setEditing(false); page.replyEditing = false
        }
    }
    fun focusReply() {
        if (!expandedVideoStyle) runCatching { focusRequester.requestFocus() }
        controller.setEditing(true); page.replyEditing = true
    }
    fun openEditor() {
        focusReply()
        if (!expandedVideoStyle) keyboard?.show()
    }
    fun toggleEmoji() {
        controller.toggleEmoji()
        page.replyEditing = true
        if (!expandedVideoStyle) runCatching { focusRequester.requestFocus() }
    }
    fun toggleEmojiFromBar() {
        if (expandedVideoStyle) toggleVideoEmoji() else toggleEmoji()
    }
    fun toggleVideoEmoji() {
        toggleEmoji()
        if (controller.state.value.showEmoji) keyboard?.hide() else keyboard?.show()
    }
    fun dismiss() {
        controller.dismiss({
            focusManager.clearFocus()
            keyboard?.hide()
            page.replyEditing = false
        }, { page.replyTarget.clear() })
    }

    fun exit() {
        if (expandedVideoStyle && controller.state.value.editing) {
            dismiss()
            return
        }
        controller.saveAndDetach()
        focusManager.clearFocus()
        keyboard?.hide()
        page.replyEditing = false
        page.replyTarget.clear()
    }
    fun send() {
        val snapshot = controller.state.value
        val sync = snapshot.syncToDynamic
        val mentions = snapshot.mentions
        val request = controller.beginSend {
            page.commentSender?.let { sender -> { text, pictures -> sender(text, pictures, sync, mentions) } }
        } ?: return
        scope.launch { if (controller.send(request)) dismiss() }
    }
}
