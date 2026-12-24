package com.aritxonly.bdfun.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.AppGraph
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.lazy.rememberLazyListState
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun FeedAuthorSidebar(
    state: FeedState,
    modifier: Modifier = Modifier,
    topPadding: androidx.compose.ui.unit.Dp = 0.dp,
    bottomPadding: androidx.compose.ui.unit.Dp = 0.dp,
    /** UP 模式下由 pager 接管选页；为 null 时沿用直接改筛选的旧行为。 */
    onSelectUp: ((Long) -> Unit)? = null,
    onExitUp: (() -> Unit)? = null,
    upAuthors: List<com.aritxonly.bdfun.core.model.feed.FeedAuthor>? = null,
) {
    val colors = MiuixTheme.colorScheme
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val authorState = rememberLazyListState()
    LaunchedEffect(state, authorState) {
        snapshotFlow {
            authorState.layoutInfo.visibleItemsInfo.lastOrNull()?.index to authorState.layoutInfo.totalItemsCount
        }.collect { (last, count) ->
            if (count > 0 && last != null && last >= count - 3 && state.authorsError == null) state.loadMoreAuthors()
        }
    }
    LazyColumn(state = authorState, modifier = modifier,
        // 用列表内边距而不是外层 padding：初始位置不变，但滚动时可以自然滑到
        // 顶栏/底栏下面，由屏幕边缘裁切，而不是被一个固定视口范围切断。
        contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = topPadding, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item(key = "all") {
            FeedAuthorRow("全部动态", "", state.filterMid == null, false) {
                if (onExitUp != null) onExitUp() else scope.launch { state.clearFilter() }
            }
        }
        // 正在直播一行已按产品要求整体移除，侧栏只保留全部动态 / 我 / 关注的 UP。
        AppGraph.session.value?.let { me ->
            item(key = "me") {
                FeedAuthorRow("我", me.face, state.filterMid == me.mid, false) {
                    if (onSelectUp != null) onSelectUp(me.mid) else scope.launch { state.filterTo(me.mid) }
                }
            }
        }
        items(upAuthors ?: state.authors, key = { "author-${it.mid}" }) { author ->
            val selected = state.filterMid == author.mid
            FeedAuthorRow(author.name, author.face, selected, author.hasUpdate && !selected) {
                if (onSelectUp != null) onSelectUp(author.mid) else scope.launch { state.filterTo(author.mid) }
            }
        }
        if (state.authorsLoading) item { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TeakLoading(size = 28.dp) } }
        if (state.authorsError != null || state.authorsHasMore) item {
            Text(if (state.authorsError != null) "加载失败，点击重试" else "更多 UP", color = colors.primary, fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth().clickable { scope.launch {
                    if (state.authorsHasMore) state.loadMoreAuthors() else state.refreshAuthors()
                } }.padding(12.dp))
        }
    }
}
