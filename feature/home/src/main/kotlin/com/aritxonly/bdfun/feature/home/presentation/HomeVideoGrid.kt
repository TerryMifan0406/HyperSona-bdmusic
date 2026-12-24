package com.aritxonly.bdfun.feature.home.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.domain.homeLargeCardColumns
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.teakui.theme.TeakStyle
import com.aritxonly.teakui.theme.TeakUiStyle
import top.yukonga.miuix.kmp.utils.overScrollVertical

@Composable
internal fun HomeVideoGrid(
    state: HomeFeedState, largeCards: Boolean, autoPlay: HomeLargeCardAutoPlay,
    width: Dp, height: Dp, statusBarTop: Dp,
    ui: HomePresentationStateHolder,
    scope: kotlinx.coroutines.CoroutineScope, onOpenVideo: (VideoItem) -> Unit, host: HomePresentationHost,
) {
    // 哔哩哔哩布局的分段 Tab 和首行卡片之间再多留 5dp，和原版间距对齐。
    val sectionGap = if (TeakUiStyle.current == TeakStyle.Official) 5.dp else 0.dp
    val smallestWidthDp = LocalConfiguration.current.smallestScreenWidthDp
    // 列定义与内边距只在宽度/样式变化时重建，避免每次重组都让整张网格重新测量。
    val columns = remember(width, height, largeCards, smallestWidthDp, host) {
        when {
            // 大卡：大型设备横屏 4 列、中型横屏 2 列，竖屏和手机始终 1 列（规则见 core:domain）。
            largeCards -> GridCells.Fixed(
                homeLargeCardColumns(width.value, height.value, smallestWidthDp),
            )
            width >= 600.dp -> host.gridCells(180.dp, 260.dp)
            else -> GridCells.Fixed(2)
        }
    }
    val contentPadding = remember(host, statusBarTop, sectionGap) {
        PaddingValues(
            start = 12.dp,
            top = host.topBarHeight + statusBarTop + 6.dp + sectionGap,
            end = 12.dp,
            // 让最后一排卡片能滚出悬浮底栏
            bottom = 104.dp,
        )
    }
    LazyVerticalGrid(
        columns = columns,
        state = state.gridState,
        // 在网格的 post-fling 回调处理剩余速度，不等待外层分页或刷新结束。
        modifier = Modifier.fillMaxSize().overScrollVertical(),
        overscrollEffect = null,
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val videos = state.videos
        val boundary = state.refreshBoundary?.takeIf { it in 1 until videos.size }
        if (boundary == null) {
            homeVideoItems(state, largeCards, autoPlay, ui, onOpenVideo, host, videos)
        } else {
            homeVideoItems(state, largeCards, autoPlay, ui, onOpenVideo, host, videos.subList(0, boundary))
            item(key = "refresh-boundary", span = { GridItemSpan(maxLineSpan) }) {
                HomeRefreshBoundary(state::requestRefresh)
            }
            homeVideoItems(state, largeCards, autoPlay, ui, onOpenVideo, host, videos.subList(boundary, videos.size))
        }
        if (state.videos.isNotEmpty()) {
            item(key = "footer", span = { GridItemSpan(maxLineSpan) }) { HomeFeedFooter(state, scope) }
        }
    }

}
