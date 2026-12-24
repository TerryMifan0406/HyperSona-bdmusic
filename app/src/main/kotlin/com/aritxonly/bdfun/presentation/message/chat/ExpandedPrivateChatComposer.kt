package com.aritxonly.bdfun

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.ui.ComposerIcon
import com.aritxonly.bdfun.ui.ComposerIconButton
import com.aritxonly.bdfun.ui.ComposerPublishButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun PrivateChatExpandedActions(content: PrivateChatComposerContent, actions: PrivateChatComposerActions) {
    val colors = MiuixTheme.colorScheme
    val enabled = (content.draft.isNotBlank() || content.pendingImage != null) && !content.sending && !content.uploading
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        content.pendingImage?.let { uri ->
            coil.compose.AsyncImage(model = uri, contentDescription = "已选图片，点击移除",
                modifier = Modifier.size(30.dp).clickable { actions.onClearImage() })
        }
        Spacer(Modifier.weight(1f))
        ComposerIconButton(ComposerIcon.Emoji, colors.onBackgroundVariant, actions.onToggleEmoji)
        ComposerIconButton(ComposerIcon.Mention, colors.onBackgroundVariant) { actions.onDraftChange(content.draft + "@") }
        ComposerIconButton(ComposerIcon.Image, colors.onBackgroundVariant, actions.onPickImage)
        Spacer(Modifier.width(4.dp))
        ComposerPublishButton("发送", enabled, actions.onSend)
    }
}
