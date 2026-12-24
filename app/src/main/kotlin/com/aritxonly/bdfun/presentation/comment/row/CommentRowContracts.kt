package com.aritxonly.bdfun.ui

import androidx.compose.runtime.mutableStateOf
import com.aritxonly.bdfun.core.model.comment.CommentItem
import com.aritxonly.teakui.navigation.TeakMorphMenuState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

internal data class CommentRowActions(
    val onLike: () -> Unit, val onDislike: () -> Unit, val onReply: () -> Unit,
    val onLongPress: (androidx.compose.ui.geometry.Rect, TeakMorphMenuState) -> Unit,
    val onMore: (androidx.compose.ui.geometry.Rect, TeakMorphMenuState) -> Unit,
    val onOpenReplies: () -> Unit, val onReplyToReply: (CommentItem) -> Unit,
    val onLongPressReply: (CommentItem, androidx.compose.ui.geometry.Rect, TeakMorphMenuState) -> Unit,
    val onPreviewLike: (CommentItem) -> Unit,
    /** 评论里的 `13:10` 等时间点：跳到视频对应进度（秒）。 */
    val onSeek: ((Int) -> Unit)? = null,
    /** 回复预览的折叠状态由评论区总开关控制。 */
    val repliesCollapsed: Boolean = false,
)
internal data class CommentPreviewActions(
    val onOpen: () -> Unit, val onReplyToReply: (CommentItem) -> Unit,
    val onLongPressReply: (CommentItem, androidx.compose.ui.geometry.Rect, TeakMorphMenuState) -> Unit,
    val onPreviewLike: (CommentItem) -> Unit,
    val onSeek: ((Int) -> Unit)? = null,
    val repliesCollapsed: Boolean = false,
)
