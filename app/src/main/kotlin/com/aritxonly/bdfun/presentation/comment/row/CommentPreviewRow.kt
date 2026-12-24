package com.aritxonly.bdfun.ui

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.layout.onPlaced
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import com.aritxonly.teakui.motion.teakParticleAnchor
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.model.comment.CommentItem
import androidx.compose.runtime.getValue

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun CommentPreviewRow(reply: CommentItem, actions: CommentPreviewActions) {
    val requester = remember(reply.rpid) { BringIntoViewRequester() }
    val target = LocalCommentFlashTarget.current
    LaunchedEffect(target?.rpid, target?.seq) {
        if (target != null && target.seq > 0 && target.rpid == reply.rpid) requester.bringIntoView()
    }
    val likes = LocalVideoPageState.current.dependencies.comments.likes
    val view = androidx.compose.ui.platform.LocalView.current
    val bounds = remember(view) { CardBoundsHolder(view) }
    val pressPosition = remember(reply.rpid) { CardPressPoint() }
    val pointState = remember(reply.rpid) {
        com.aritxonly.teakui.navigation.TeakMorphMenuState()
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .teakParticleAnchor(LocalCommentParticles.current, reply.rpid, top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onBackgroundVariant)
            .bringIntoViewRequester(requester)
            .onPlaced(bounds::attach)
            .clip(RoundedCornerShape(8.dp))
            .commentFlash(reply.rpid, RoundedCornerShape(8.dp))
            .pointerInput(reply.rpid) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.pressed } ?: continue
                        pressPosition.value = change.position
                    }
                }
            }
            .combinedClickable(
                interactionSource = null,
                indication = null,
                onClick = { actions.onReplyToReply(reply) },
                onLongClick = {
                    val point = bounds.value.topLeft + pressPosition.value
                    actions.onLongPressReply(reply, Rect(point, point), pointState)
                },
            )
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.Top,
    ) {
        // 同样只订阅这条折叠回复自己的值。
        val liked by remember(reply.rpid, reply.liked) {
            derivedStateOf { likes.likedMap[reply.rpid] ?: reply.liked }
        }
        val likeCount by remember(reply.rpid, reply.like) {
            derivedStateOf { likes.countMap[reply.rpid] ?: reply.like }
        }
        CommentPreviewText(reply, liked, likeCount, actions)
    }
}
