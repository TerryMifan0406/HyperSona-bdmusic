package com.aritxonly.bdfun.ui

import android.net.Uri
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.unit.dp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import com.aritxonly.teakui.material.*
import kotlinx.coroutines.launch

@Composable
fun CommentReplyBar(
    modifier: Modifier = Modifier,
    expandedVideoStyle: Boolean = false,
    showSyncToDynamic: Boolean = true,
    collapsedAction: (@Composable () -> Unit)? = null,
) {
    val page = LocalVideoPageState.current
    val runtime = rememberCommentComposerRuntime(page)
    val controller = runtime.controller
    val snapshot by key(controller) { controller.state.collectAsState() }
    SideEffect { page.replyAuxiliary = snapshot.showEmoji || snapshot.showMentionPicker }
    DisposableEffect(page) { onDispose { page.replyAuxiliary = false } }
    val presentation = remember(controller) { CommentComposerPresentationStateHolder() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val imagePicker = key(controller) {
        rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            val owner = presentation.pickerOwner
            presentation.pickerOwner = null
            if (uri != null && owner === controller && controller.selectImage(uri.toString())) {
                if (expandedVideoStyle) { controller.setEditing(true); page.replyEditing = true }
                runtime.scope.launch { controller.upload(uri.toString()) }
            }
        }
    }
    val actions = CommentComposerActions(controller, page, runtime.scope, presentation.focusRequester, focusManager, keyboard, expandedVideoStyle) {
        presentation.pickerOwner = controller
        imagePicker.launch("image/*")
    }
    CommentComposerEffects(page, controller, actions, presentation.pickerOwner === controller)
    if (snapshot.showMentionPicker && !expandedVideoStyle) {
        CommentMentionPicker(page.dependencies.comments.searchUsers, actions::selectMention, actions::closeMentionPicker)
    }
    val material = CommentComposerMaterial(
        TeakGlassRecipes.floatingNavigation(LocalTeakMaterialSpec.current.fineTuning), LocalTeakBackdrop.current)
    key(controller) {
        val preview = remember(snapshot.pendingPreview) { snapshot.pendingPreview?.let(Uri::parse) }
        val content = CommentComposerContent(snapshot, preview, page.replyTarget.name, page.replyTarget.message, presentation.focusRequester)
        val latestContent = rememberUpdatedState(content)
        val latestActions = rememberUpdatedState(actions)
        val field: @Composable (Boolean) -> Unit = { expanded ->
            if (expandedVideoStyle) Box(Modifier.fillMaxWidth().heightIn(min = 116.dp, max = 160.dp)) {
                CommentComposerTextField(latestContent.value, latestActions.value, expanded)
                LaunchedEffect(snapshot.editing, snapshot.showEmoji) {
                    if (snapshot.editing && !snapshot.showEmoji) {
                        // 字段挂载并完成一次布局后才能建立输入连接。
                        withFrameNanos { }
                        presentation.focusRequester.requestFocus()
                        keyboard?.show()
                    }
                }
            }
            else CommentComposerTextField(latestContent.value, latestActions.value, expanded)
        }
        Box(modifier = if (expandedVideoStyle) modifier else modifier.animateContentSize(alignment = Alignment.BottomStart)) {
            CommentComposerBody(content, actions, material, Modifier, expandedVideoStyle, showSyncToDynamic, collapsedAction, field)
        }
    }
}
