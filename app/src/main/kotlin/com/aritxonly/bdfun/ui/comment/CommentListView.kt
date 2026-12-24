package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.data.CommentItem
import com.aritxonly.bdfun.feature.home.presentation.AppPullToRefresh
import com.aritxonly.teakui.chrome.TeakListDivider
import com.kyant.shapes.Capsule
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.runtime.getValue

internal data class CommentListViewState(
    val comments: List<CommentItem>, val total: Int, val loading: Boolean, val loadingMore: Boolean,
    val end: Boolean, val error: String?, val sortHot: Boolean, val highlightRpid: Long,
    val disliked: Map<Long, Boolean>,
    /** 每次定位/发送成功都会 +1，让同一条评论能重复闪灰。 */
    val flashSeq: Int = 0,
)
internal data class CommentListViewLayout(
    val bare: Boolean, val title: String, val topInset: androidx.compose.ui.unit.Dp,
    val bottomPadding: androidx.compose.ui.unit.Dp, val showLoading: Boolean,
    val header: (androidx.compose.foundation.lazy.LazyListScope.() -> Unit)?,
    val flatList: Boolean = false,
    /** 视频详情竖屏主评论区用更紧的标题上下留白。 */
    val compactHeaderSpacing: Boolean = false,
    /** 沉浸页：状态栏高度并入列表 contentPadding，内容可以滚到状态栏下面。 */
    val immersiveStatusBar: Boolean = false,
    val showCommentCount: Boolean = true,
)
internal class CommentListViewActions(
    val onSort: () -> Unit, val onLike: (CommentItem) -> Unit, val onDislike: (CommentItem) -> Unit,
    val onReply: (CommentItem) -> Unit,
    val onMenu: (CommentItem, com.aritxonly.teakui.navigation.TeakMorphMenuState, androidx.compose.ui.geometry.Offset?) -> Unit,
    val onOpenReplies: (CommentItem, Long) -> Unit,
    /** 点评论里的时间点：秒数；null 表示无播放器（例如动态详情）。 */
    val onSeek: ((Int) -> Unit)? = null,
    /** 折叠回复总开关，默认展开。 */
    val repliesCollapsed: () -> Boolean = { false },
    val onToggleAllReplies: () -> Unit = {},
    /** 半屏视频评论区等可下拉刷新入口；全屏覆盖层不启用，避免抢转场手势。 */
    val pullRefreshEnabled: Boolean = false,
    val refreshing: Boolean = false,
    val onRefresh: () -> Unit = {},
)

@Composable
internal fun CommentListView(
    state: CommentListViewState, layout: CommentListViewLayout, actions: CommentListViewActions,
    listState: androidx.compose.foundation.lazy.LazyListState,
) {
    val total = state.total
    val bare = layout.bare
    val title = layout.title
    val topInset = layout.topInset
    val immersive = layout.immersiveStatusBar
    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(if (immersive) Modifier else Modifier.statusBarsPadding()),
    ) {
        CommentListTitle(bare, title, total)

        Box(modifier = Modifier.fillMaxSize()) {
            if (actions.pullRefreshEnabled) {
                AppPullToRefresh(
                    isRefreshing = actions.refreshing,
                    onRefresh = actions.onRefresh,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = topInset),
                ) {
                    CommentListBody(state, layout, actions, listState)
                }
            } else {
                CommentListBody(state, layout, actions, listState)
            }
        }
    }

}

@Composable
private fun CommentListBody(
    state: CommentListViewState, layout: CommentListViewLayout, actions: CommentListViewActions,
    listState: androidx.compose.foundation.lazy.LazyListState,
) {
    val colors = MiuixTheme.colorScheme
    val horizontalPadding = commentListHorizontalPadding(layout.flatList)
    val statusInset = if (layout.immersiveStatusBar) {
        androidx.compose.foundation.layout.WindowInsets.statusBars
            .asPaddingValues().calculateTopPadding()
    } else 0.dp
    // 高亮目标只发布一次：主评论行、折叠回复行都从同一份状态里判断自己要不要闪。
    androidx.compose.runtime.CompositionLocalProvider(
        LocalCommentFlashTarget provides CommentFlashTarget(state.highlightRpid, state.flashSeq),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier,
            contentPadding = PaddingValues(
                start = horizontalPadding,
                end = horizontalPadding,
                top = statusInset + 4.dp + layout.topInset,
                bottom = layout.bottomPadding,
            ),
        ) {
            layout.header?.invoke(this)
            item(key = "comment-count") {
                CommentSortRow(
                    total = state.total.takeIf { layout.showCommentCount },
                    sortHot = state.sortHot,
                    onSort = actions.onSort,
                    flatList = layout.flatList,
                    compactSpacing = layout.compactHeaderSpacing,
                    repliesCollapsed = actions.repliesCollapsed(),
                    onToggleReplies = actions.onToggleAllReplies,
                )
            }

            // 视频详情平铺评论，其余入口保留原分组样式。
            if (state.loading && state.comments.isEmpty() && layout.showLoading) {
                commentSkeletonItems()
            }
            itemsIndexed(state.comments, key = { _, item -> item.rpid }) { index, item ->
                val placement = if (com.aritxonly.teakui.chrome.TeakMotion.enabled) {
                    Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null)
                } else Modifier
                Column(placement) {
                    CommentListCard(index, state.comments.lastIndex, item, state, actions, layout.flatList)
                    if (layout.flatList && index < state.comments.lastIndex) {
                        TeakListDivider(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalInset = 12.dp,
                        )
                    }
                }
            }

            commentListFooter(state, layout.showLoading, colors.onBackgroundVariant)
        }
    }
}
