package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import com.aritxonly.bdfun.core.model.comment.CommentItem

@Composable
internal fun CommentThreadReplyCard(
    reply: CommentItem, threadRoot: CommentItem, runtime: CommentPageRuntime,
    callbacks: ThreadSheetCallbacks,
) {
    val page = LocalVideoPageState.current
    val likes = page.dependencies.comments.likes
    val menuTarget = if (reply.root > 0L) reply else reply.copy(extras = reply.extras.copy(root = threadRoot.rpid))
    // 与主评论区一致：平铺评论行，没有圆角卡片；高亮从楼中楼共享目标里判断。
    // 长按/省略号也走主评论区同一个形变菜单（锚点从省略号或手指位置展开）。
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .commentFlash(reply.rpid),
    ) {
        CommentRow(
            item = reply.copy(
                liked = likes.isLiked(reply),
                like = likes.likeCount(reply),
            ),
            disliked = likes.dislikedMap[reply.rpid] == true,
            actions = CommentRowActions(
                onLike = { callbacks.onLike(reply) },
                onDislike = { runtime.toggleDislike(reply) },
                onReply = { replyToThread(page, threadRoot.rpid, reply) },
                onLongPress = { bounds, state ->
                    runtime.menu.open(menuTarget, state, Offset(bounds.left, bounds.top))
                },
                onMore = { _, state ->
                    runtime.menu.open(menuTarget, state, null)
                },
                onOpenReplies = {},
                onReplyToReply = { target -> replyToThread(page, threadRoot.rpid, target) },
                onLongPressReply = { target, bounds, state ->
                    runtime.menu.open(target, state, Offset(bounds.left, bounds.top))
                },
                onPreviewLike = { callbacks.onLike(it) },
                onSeek = page.seekAction?.let { action ->
                    { seconds: Int -> action(seconds * 1000L) }
                },
            ),
        )
    }
}
