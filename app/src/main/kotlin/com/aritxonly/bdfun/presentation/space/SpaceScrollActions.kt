package com.aritxonly.bdfun

import com.aritxonly.bdfun.presentation.common.PageClickSpec
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

internal class SpaceScrollActions(content: SpaceScreenContent, scroll: SpaceScrollContext, private val scope: kotlinx.coroutines.CoroutineScope) {
    private val ui = content.ui
    private val pagerState = content.pagerState
    private val wideSpace = scroll.layout.wideSpace
    private val statusBarTop = scroll.layout.statusBarTop
    private val tabListStates = scroll.layout.tabListStates
    private val listState = scroll.listState
    private val header = scroll.layout.header
    private val headerMaxCollapsePx = scroll.layout.headerMaxCollapsePx
    private val blurDensity = scroll.density
    // 正值表示向上滚动；返回实际消费量供标准滚动和抛掷物理判断边界。
    fun applyPageDrag(delta: Float): Float {
        if (delta > 0f) {
            val collapse = delta.coerceAtMost((headerMaxCollapsePx - header.collapsePx).coerceAtLeast(0f))
            header.collapsePx += collapse
            return collapse + listState.dispatchRawDelta(delta - collapse)
        }
        val listConsumed = listState.dispatchRawDelta(delta)
        val expand = (delta - listConsumed).coerceAtLeast(-header.collapsePx)
        header.collapsePx += expand
        return listConsumed + expand
    }

    suspend fun retainPinnedHeader(target: Int) {
        if (wideSpace || target == ui.selectedTab || target !in tabListStates.indices) return
        val pinY = with(blurDensity) { (statusBarTop + 56.dp).roundToPx() }
        val current = tabListStates[ui.selectedTab]
        val marker = current.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "space-tabs" }
        val wasPinned = current.firstVisibleItemIndex > 0 || (marker != null && marker.offset <= pinY)
        val next = tabListStates[target]
        // Preserve each tab's content position, but do not reopen the profile when changing pinned tabs.
        if (wasPinned && next.firstVisibleItemIndex == 0) {
            next.scrollToItem(1, -pinY)
        }
    }

    fun selectTab(index: Int) {
        if (index !in 0..3 || index == ui.selectedTab) return
        scope.launch {
            retainPinnedHeader(index)
            ui.selectedTab = index
            pagerState.animateScrollToPage(index, animationSpec = PageClickSpec)
        }
    }

}
