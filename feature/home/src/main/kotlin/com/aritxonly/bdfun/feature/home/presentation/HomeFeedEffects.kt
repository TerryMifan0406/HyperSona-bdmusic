package com.aritxonly.bdfun.feature.home.presentation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.drop

@Composable
internal fun HomeFeedEffects(state: HomeFeedState) {
    LaunchedEffect(state) { state.ensureLoaded() }
    NativeRefreshToTopEffect(
        request = state.refreshRequest,
        isBusy = { state.refreshing || state.loading },
        scrollToTop = { state.gridState.animateScrollToItem(0) },
        refresh = { state.refresh() },
    )

    // 滚到接近底部就预取下一页
    LaunchedEffect(state) {
        snapshotFlow { state.gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            // 进入页面/从视频页返回时首次布局会重发一次当前索引，不能把它当成用户滑到底。
            .drop(1)
            .collect { last ->
                if (state.videos.isNotEmpty() && last >= state.videos.size + (if (state.refreshBoundary == null) 0 else 1) - (if (state.optimizationEnabled)
                    maxOf(2, state.gridState.layoutInfo.visibleItemsInfo.size * 2) else 2)) state.loadMore()
            }
    }

}
