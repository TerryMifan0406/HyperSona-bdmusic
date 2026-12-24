package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.presentation.common.PageClickSpec
import com.aritxonly.teakui.chrome.TrackTeakPageScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal data class SearchResultsPresentation(
    val pager: androidx.compose.foundation.pager.PagerState, val position: androidx.compose.runtime.State<Float>,
    val videos: androidx.compose.foundation.lazy.grid.LazyGridState,
    val bangumi: androidx.compose.foundation.lazy.grid.LazyGridState,
    val films: androidx.compose.foundation.lazy.grid.LazyGridState,
    val users: androidx.compose.foundation.lazy.grid.LazyGridState,
    /**
     * 每个 Tab 一份页面滚动状态。以前四个列表共用一个状态、只跟踪当前页，
     * 切 Tab 时新列表的位置会和上一条列表的 lastScrollPosition 相比，被误判成
     * 「向上滚」→ scrollAway=1，分段整条收起（切回视频就看不到 Tab 了）。
     */
    val scrollStates: List<com.aritxonly.teakui.chrome.TeakPageScrollState>,
    val backdrop: top.yukonga.miuix.kmp.blur.LayerBackdrop,
) {
    /** Tab 顺序：视频 / 番剧 / 影视 / 用户。 */
    val listStates get() = listOf(videos, bangumi, films, users)
    fun scrollState(tab: Int) = scrollStates[tab.coerceIn(0, scrollStates.lastIndex)]
}

@Composable
internal fun rememberSearchResultsPresentation(tab: Int, onTabChange: (Int) -> Unit): SearchResultsPresentation {
    val pagerState = rememberPagerState(pageCount = { 4 })
    LaunchedEffect(tab) {
        if (pagerState.currentPage != tab) pagerState.animateScrollToPage(tab, animationSpec = PageClickSpec)
    }
    // 只认稳定落页，避免从「视频」快速点到「用户」时，把动画中间页写回 tab 造成两页各露一半。
    // 不能在 effect 启动时拿当前 settledPage 和 tab 比较：点 Tab 的瞬间两者必然不同，
    // 会把刚设置的 tab 立刻改回去，动画还没开始就被取消了。
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect(onTabChange)
    }
    // 指示器跟随手指：左右滑时不是等松手才跳过去。
    val position = remember {
        derivedStateOf { pagerState.currentPage + pagerState.currentPageOffsetFraction }
    }
    val videoListState = rememberLazyGridState()
    val bangumiListState = rememberLazyGridState()
    val filmsListState = rememberLazyGridState()
    val userListState = rememberLazyGridState()
    val states = listOf(videoListState, bangumiListState, filmsListState, userListState)
    // 每个列表各自跟踪自己的滚动状态：切 Tab 时不会把上一页的滚动位置当成方向变化，
    // 也就不会再出现「切回视频整条分段被收起」。
    val scrollStates = remember { List(4) { com.aritxonly.teakui.chrome.TeakPageScrollState() } }
    states.forEachIndexed { index, state -> TrackTeakPageScroll(state, scrollStates[index]) }
    // 顶栏的渐进模糊 / 大标题折叠仍然读页面级滚动状态：只喂当前页那一条。
    // 不能只保留上面按 Tab 的状态，否则页面级材质进度永远是 0，模糊就消失了。
    TrackTeakPageScroll(states[pagerState.currentPage.coerceIn(0, states.lastIndex)])
    // 给结果内容单独录一层：Tab 栏是它的兄弟节点，不在录制范围内，
    // 因此 Tab 的玻璃可以安全采样，不会形成自引用。
    val colors = MiuixTheme.colorScheme
    val tabBackdrop = rememberLayerBackdrop {
        drawRect(colors.background)
        drawContent()
    }

    return SearchResultsPresentation(
        pagerState, position, videoListState, bangumiListState, filmsListState, userListState, scrollStates, tabBackdrop,
    )
}
