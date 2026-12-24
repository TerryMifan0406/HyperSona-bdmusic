package com.aritxonly.bdfun

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.foundation.layout.*
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.feature.feed.application.FeedDetailUiState
import com.aritxonly.bdfun.ui.DetailActionBar
import com.aritxonly.bdfun.ui.DetailBarAction
import com.aritxonly.bdfun.ui.TeakIcon
import com.aritxonly.bdfun.ui.formatCount
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.modal.MiuixBottomSheet

@Composable
internal fun FeedDetailActionBar(snapshot: FeedDetailUiState, actions: FeedDetailActions, onComment: () -> Unit) {
    var showRepost by rememberSaveable { mutableStateOf(false) }
    val iconSize = 20.dp
    DetailActionBar {
        DetailBarAction(if (snapshot.liked) "取消点赞" else "点赞", formatCount(snapshot.likeCount.coerceAtLeast(0).toLong()), selected = snapshot.liked,
            icon = { AppGlyph(teakIcons.drawables.like(snapshot.liked), it, size = iconSize - 1.dp) }, onClick = actions::like)
        DetailBarAction("评论", formatCount(snapshot.detail.comment.toLong()), icon = { tint ->
            AppGlyph(teakIcons.Reply, tint, size = iconSize)
        }, onClick = onComment)
        val favoriteLabel = if (snapshot.favorited) "已收藏" else "收藏"
        DetailBarAction(if (snapshot.favorited) "取消收藏" else "收藏",
            snapshot.favoriteCount?.let { formatCount(it.toLong()) } ?: favoriteLabel, selected = snapshot.favorited,
            enabled = !snapshot.favoriteBusy,
            icon = { AppGlyph(if (snapshot.favorited) teakIcons.drawables.StarFilled else teakIcons.drawables.Star, it, size = iconSize) },
            onClick = actions::favorite)
        DetailBarAction("转发", formatCount(snapshot.repostCount.toLong()), icon = {
            AppGlyph(teakIcons.Share, it, size = iconSize)
        }, onClick = { showRepost = true })
    }
    FeedRepostSheet(showRepost, snapshot.repostBusy, onDismiss = { showRepost = false }) { message ->
        actions.repost(message) { showRepost = false }
    }
}

@Composable
private fun FeedRepostSheet(show: Boolean, busy: Boolean, onDismiss: () -> Unit, onSend: (String) -> Unit) {
    var message by rememberSaveable { mutableStateOf("") }
    MiuixBottomSheet(
        show = show,
        title = "转发动态",
        onDismissRequest = onDismiss,
        allowDismiss = !busy,
        maxBodyHeight = 244.dp,
        endAction = {
            TextButton(enabled = !busy, onClick = { onSend(message.trim()) }) {
                Text(if (busy) "转发中" else "转发")
            }
        },
    ) { padding ->
        val fieldModifier = Modifier.fillMaxWidth().padding(padding).padding(horizontal = 20.dp)
        if (com.aritxonly.teakui.LocalTeakThemeMode.current == com.aritxonly.teakui.ThemeMode.Origin) {
            com.aritxonly.teakui.TeakPlainTextField(message, { message = it }, "说点什么", fieldModifier,
                singleLine = false, minLines = 3)
        } else OutlinedTextField(
            value = message,
            onValueChange = { message = it },
            modifier = fieldModifier,
            minLines = 3,
            placeholder = { Text("说点什么") },
        )
    }
}
