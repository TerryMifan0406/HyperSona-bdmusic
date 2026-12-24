package com.aritxonly.bdfun

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.model.comment.CommentExtras
import com.aritxonly.bdfun.core.model.comment.CommentItem
import com.aritxonly.bdfun.core.model.message.ChatMessage
import com.aritxonly.bdfun.ui.CommentRowMessage
import com.aritxonly.bdfun.ui.PhotoViewerRoot
import com.aritxonly.bdfun.ui.TeakBareTheme

/** 复用评论行和私信气泡的真实点击回调，图片随测试生成，不依赖登录或网络。 */
internal fun showPhotoTestRows(activity: SettingsActivity, image: String, threadFullscreen: Boolean? = null) {
    activity.setContent {
        val settings = AppGraph.settings
        PhotoViewerRoot(settings.animationsEnabled) {
            TeakBareTheme(settings) { _, _ ->
                Column(Modifier.fillMaxWidth().padding(top = 100.dp)) {
                    val item = remember(image) { CommentItem(1, "bdFun", "", "评论", 0, 0, 1, 0, false, false,
                        extras = CommentExtras(pictures = listOf(image))) }
                    if (threadFullscreen != null) {
                        com.aritxonly.bdfun.ui.CommentThreadPhotoHost(threadFullscreen, settings.animationsEnabled) {
                            CommentRowMessage(item)
                        }
                    } else CommentRowMessage(item)
                    var opened by remember { mutableStateOf<String?>(null) }
                    CompositionLocalProvider(LocalChatImageOpen provides { opened = it }) {
                        ChatBubble(
                            message = ChatMessage(2, 1, 0, "", imageUrl = image, isMine = true),
                            previews = remember { ChatVideoPreviews(AppGraph.videoRepository) },
                            otherAvatar = "",
                            myAvatar = "",
                        )
                    }
                    ChatImageDialog(opened) { opened = null }
                }
            }
        }
    }
}
