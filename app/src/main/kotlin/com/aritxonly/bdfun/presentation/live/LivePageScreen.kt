package com.aritxonly.bdfun.presentation.live

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.presentation.live.LivePageStateHolder
import com.aritxonly.bdfun.navigateToLiveRoom
import com.aritxonly.bdfun.ui.HomeTopBarHeight
import com.aritxonly.bdfun.ui.LocalContentSwitch
import com.aritxonly.bdfun.ui.contentSwitchItem
import com.aritxonly.bdfun.ui.rememberContentSwitch
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * 首页第一段「直播」。
 * 与推荐页共用同一套外壳：TrackTeakPageScroll 驱动顶栏渐进模糊/玻璃，
 * 下拉刷新由 Miuix 组件处理，本页提供刷新状态与内容。
 */
@Composable
internal fun LivePage(
    state: LivePageStateHolder,
    loggedIn: Boolean,
    topBarHeight: androidx.compose.ui.unit.Dp = HomeTopBarHeight,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val gridState = state.gridState
    LivePageEffects(state)
    // 切分区时只有下面的卡片滑进来，关注行和分区标签留在原地。
    val contentSwitch = rememberContentSwitch(state.selectedKey, state.contentDirection)

    androidx.compose.runtime.CompositionLocalProvider(LocalContentSwitch provides contentSwitch) {
        com.aritxonly.bdfun.feature.home.presentation.AppPullToRefresh(
            isRefreshing = state.refreshing,
            onRefresh = { scope.launch { state.refresh() } },
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = statusBarTop + topBarHeight),
        ) {
            LazyVerticalGrid(
                columns = if (LocalConfiguration.current.screenWidthDp >= 600) {
                    com.aritxonly.bdfun.ui.BoundedVideoGridCells(
                        com.aritxonly.bdfun.ui.RecommendedCardMinWidth.dp,
                        com.aritxonly.bdfun.ui.RecommendedCardMaxWidth.dp,
                    )
                } else {
                    GridCells.Fixed(2)
                },
                state = gridState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 12.dp,
                    end = 12.dp,
                    top = topBarHeight + statusBarTop + 6.dp,
                    bottom = 104.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                liveFollowSection(state) { navigateToLiveRoom(context, it) }
                liveAreaSection(state, scope)
                items(state.cards, key = { it.roomId }) { live ->
                    LiveGridCard(live, modifier = Modifier.contentSwitchItem()) {
                        navigateToLiveRoom(context, live.roomId)
                    }
                }
                livePageStateItems(state, scope, loggedIn)
            }
        }
    }
}

@Composable
private fun LivePageEffects(state: LivePageStateHolder) {
    LaunchedEffect(state) { state.ensureLoaded() }
    com.aritxonly.bdfun.feature.home.presentation.NativeRefreshToTopEffect(
        request = state.refreshRequest,
        isBusy = { state.refreshing || state.loading },
        scrollToTop = { state.gridState.animateScrollToItem(0) },
        refresh = { state.refresh() },
    )
    // 滚到底部预取下一页：与推荐页同一套（drop(1) 忽略首次布局，按卡片数比较）
    LaunchedEffect(state) {
        snapshotFlow { state.gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            .drop(1)
            .collect { last ->
                if (state.cards.isNotEmpty() && last >= state.cards.size - 2) state.loadMore()
            }
    }
}
