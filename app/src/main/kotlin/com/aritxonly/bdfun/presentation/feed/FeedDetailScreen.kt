package com.aritxonly.bdfun

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.feature.feed.application.FeedDetailUiState
import com.aritxonly.bdfun.ui.CommentScreen
import com.aritxonly.bdfun.ui.CommentScreenRequest
import com.aritxonly.bdfun.ui.CommentScreenLayout

@Composable
internal fun FeedDetailScreen(
    snapshot: FeedDetailUiState, actions: FeedDetailActions, onBack: () -> Unit,
    commentRoot: Long = 0L, commentTarget: Long = 0L, commentScrollRequest: Int = 0,
) {
    val detail = snapshot.detail
    BackHandler(onBack = onBack)
    CommentScreen(
            request = CommentScreenRequest(
                aid = detail.id.toLongOrNull() ?: 0L,
                // 动态作者就是评论区的 UP 主：和视频页一样按 mid 打 UP 标识。
                upMid = detail.mid,
                title = detail.name,
                bvid = "",
                commentOid = detail.commentOid.ifBlank { detail.id },
                commentType = detail.commentType,
                // 消息中心点动态评论的点赞/回复：进来直接滚到那一楼并闪灰。
                focusRootRpid = commentRoot,
                focusTargetRpid = commentTarget,
            ),
            onBack = onBack,
            showCommentCount = false,
            commentSectionIndex = 2,
            scrollToSectionRequest = commentScrollRequest,
            // 和视频页评论区完全同一套：平铺、无圆角卡片、同样的间距和骨架屏。
            layout = CommentScreenLayout(
                bare = true,
                topInset = 4.dp,
                bottomPadding = 96.dp,
                trackBackProgress = true,
                flatList = true,
                compactHeaderSpacing = true,
                scrollTop = true,
                // 动态详情要沉浸：列表滚到状态栏下面，不留下一条挡住内容的空白。
                immersiveStatusBar = true,
            ),
            header = { dynamicDetailHeader(snapshot, actions) },
        )
}
