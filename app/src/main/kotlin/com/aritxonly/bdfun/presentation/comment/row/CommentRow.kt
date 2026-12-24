package com.aritxonly.bdfun.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.aritxonly.teakui.motion.teakParticleAnchor
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.model.comment.CommentItem

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CommentRow(item: CommentItem, disliked: Boolean, actions: CommentRowActions) {
    val likes = LocalVideoPageState.current.dependencies.comments.likes
    val view = androidx.compose.ui.platform.LocalView.current
    val bounds = remember(view) { CardBoundsHolder(view) }
    // 只订阅这条评论自己的点赞状态；别的行被点赞时这里不会失效。
    val liked by remember(item.rpid, item.liked) {
        derivedStateOf { likes.likedMap[item.rpid] ?: item.liked }
    }
    val like by remember(item.rpid, item.like) {
        derivedStateOf { likes.countMap[item.rpid] ?: item.like }
    }
    // combinedClickable 的 onLongClick 不给坐标，这里单独记一下按下的位置，
    // 菜单就会弹在手指按下的地方，而不是固定贴在这一行的省略号上。
    val pressPosition = remember { CardPressPoint() }
    // 每行一个锚点：省略号从图标形变展开，长按用独立锚点从手指位置展开。
    val menuState = remember(item.rpid) {
        com.aritxonly.teakui.navigation.TeakMorphMenuState()
    }
    val pointState = remember(item.rpid) {
        com.aritxonly.teakui.navigation.TeakMorphMenuState()
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .teakParticleAnchor(LocalCommentParticles.current, item.rpid, top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onBackgroundVariant)
            .onPlaced(bounds::attach)
            // 只旁听指针位置，不消费任何事件：长按由 combinedClickable 判定，
            // 我们只是把「按下的坐标」记下来，好让菜单弹在手指处。
            .pointerInput(item.rpid) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.pressed } ?: continue
                        pressPosition.value = change.position
                    }
                }
            }
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = actions.onReply,
                onLongClick = {
                    val point = bounds.value.topLeft + pressPosition.value
                    actions.onLongPress(Rect(point, point), pointState)
                },
            )
            .padding(
                horizontal = if (com.aritxonly.teakui.theme.TeakUiStyle.isClassic) 6.dp else 12.dp,
                vertical = 10.dp,
            ),
    ) {
        CommentRowBody(item, disliked && !liked, liked, like, bounds, actions, menuState)
    }
}
