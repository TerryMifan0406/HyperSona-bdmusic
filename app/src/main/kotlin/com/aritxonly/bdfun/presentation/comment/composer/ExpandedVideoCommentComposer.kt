package com.aritxonly.bdfun.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.aritxonly.teakui.settings.TeakCheckbox
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.BrandPink
import com.kyant.shapes.Capsule
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun ExpandedCommentActions(content: CommentComposerContent, actions: CommentComposerActions, showSyncToDynamic: Boolean) {
    val colors = MiuixTheme.colorScheme
    val foreground = colors.onBackgroundVariant
    val enabled = (content.snapshot.draft.isNotBlank() || content.snapshot.pendingPictures != null) &&
        !content.snapshot.sending && !content.snapshot.uploading
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (showSyncToDynamic) Row(verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.toggleable(value = content.snapshot.syncToDynamic, role = Role.Checkbox,
                interactionSource = null, indication = null, onValueChange = { actions.toggleSyncToDynamic() })) {
            TeakCheckbox(state = if (content.snapshot.syncToDynamic) ToggleableState.On else ToggleableState.Off,
                onClick = null, enabled = true, modifier = Modifier.graphicsLayer { scaleX = 0.6f; scaleY = 0.6f }.clearAndSetSemantics {})
            Text("转到动态", color = foreground, fontSize = 12.sp)
        }
        Spacer(Modifier.weight(1f))
        ComposerIconButton(ComposerIcon.Mention, foreground, actions::insertMention)
        ComposerIconButton(ComposerIcon.Emoji, foreground, actions::toggleVideoEmoji)
        ComposerIconButton(ComposerIcon.Image, foreground, actions.pickImage)
        Spacer(Modifier.width(4.dp))
        ComposerPublishButton("发布", enabled, actions::send)
    }
    content.pendingPreview?.let { preview ->
        coil.compose.AsyncImage(model = preview, contentDescription = "已选图片", modifier = Modifier.size(30.dp).clip(RoundedCornerShape(6.dp)))
    }
}
