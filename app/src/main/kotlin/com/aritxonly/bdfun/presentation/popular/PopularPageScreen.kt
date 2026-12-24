package com.aritxonly.bdfun.presentation.popular

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.AppGraph
import com.aritxonly.bdfun.navigateToVideo
import com.aritxonly.bdfun.ui.BoundedVideoGridCells
import com.aritxonly.bdfun.ui.HomeTopBarHeight
import com.aritxonly.bdfun.ui.LocalVideoCardMorphMenu
import com.aritxonly.bdfun.ui.rememberVideoCardMorphMenuHandler
import com.aritxonly.bdfun.ui.videoResultFooter
import com.aritxonly.bdfun.ui.videoResultRows
import com.aritxonly.bdfun.ui.videoResultSkeleton
import com.aritxonly.teakui.chrome.TeakScrollContainer
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 首页第二段「热门」。
 *
 * 列表外观复用搜索结果的视频行，下拉刷新使用原生 Miuix 组件。
 */
@Composable
internal fun PopularPage(
    state: PopularPageStateHolder,
    topBarHeight: Dp = HomeTopBarHeight,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // 省略号 / 长按统一走 Activity 根部的形变菜单，和首页同一套动画；菜单内容与首页一致，只是没有发布日期。
    val morphMenu = rememberVideoCardMorphMenuHandler(rememberPopularVideoMorphItems(state))
    val colors = MiuixTheme.colorScheme
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    val gridState = state.gridState
    val videos = state.videos
    val loading = state.loading
    val error = state.error
    val loadingMore = state.loadingMore
    val end = state.end
    val loadedOnce = state.loadedOnce
    PopularPageEffects(state)

    androidx.compose.runtime.CompositionLocalProvider(LocalVideoCardMorphMenu provides morphMenu) {
        com.aritxonly.bdfun.feature.home.presentation.AppPullToRefresh(
            isRefreshing = state.refreshing,
            onRefresh = { scope.launch { state.refresh() } },
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = statusBarTop + topBarHeight),
        ) {
            TeakScrollContainer(gridState, Modifier.fillMaxSize()) {
                LazyVerticalGrid(
                    columns = if (wide) BoundedVideoGridCells(280.dp, 420.dp) else GridCells.Fixed(1),
                    state = gridState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 12.dp,
                        end = 12.dp,
                        top = statusBarTop + topBarHeight + 6.dp,
                        bottom = 100.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (loading && videos.isEmpty()) {
                        videoResultSkeleton(keyPrefix = "popular-skeleton")
                    }
                    error?.let { message ->
                        if (videos.isEmpty()) {
                            item(key = "popular-error", span = { GridItemSpan(maxLineSpan) }) {
                                PopularStatus("$message · 点击重试", colors.onBackgroundVariant) {
                                    scope.launch { state.retry() }
                                }
                            }
                        }
                    }
                    videoResultRows(
                        videos, "popular-",
                        onOpenVideo = { navigateToVideo(context, it) },
                    )
                    if (loadedOnce && !loading && videos.isEmpty() && error == null) {
                        item(key = "popular-empty", span = { GridItemSpan(maxLineSpan) }) {
                            PopularStatus("暂时没有热门内容", colors.onBackgroundVariant)
                        }
                    }
                    videoResultFooter(loadingMore = loadingMore, end = end, colors = colors)
                }
            }
        }
    }
}

@Composable
private fun PopularStatus(
    text: String,
    color: androidx.compose.ui.graphics.Color,
    onClick: (() -> Unit)? = null,
) {
    Text(
        text = text,
        color = color,
        fontSize = 13.sp,
        modifier = Modifier
            .padding(top = 24.dp)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
    )
}

@Composable
private fun PopularPageEffects(state: PopularPageStateHolder) {
    LaunchedEffect(state) { state.ensureLoaded() }
    com.aritxonly.bdfun.feature.home.presentation.NativeRefreshToTopEffect(
        request = state.refreshRequest,
        isBusy = { state.refreshing || state.loading },
        scrollToTop = { state.gridState.animateScrollToItem(0) },
        refresh = { state.refresh() },
    )
    // 滑到底部预取下一页；用 rememberUpdatedState 读最新数量，避免 effect 停在首屏。
    val size by rememberUpdatedState(state.videos.size)
    val canLoadMore by rememberUpdatedState(!state.end && !state.loadingMore && !state.loading)
    LaunchedEffect(state.gridState) {
        snapshotFlow { state.gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            .drop(1)
            .collect { last ->
                if (canLoadMore && size > 0 && last >= size - 4) state.loadMore()
            }
    }
}

/**
 * 「热门」卡片的更多菜单：和推荐页同步（BV 复制、稍后再看、不感兴趣），
 * 但不显示发布日期；热门接口没有反馈原因，不感兴趣只从本次列表移除。
 */
@Composable
private fun rememberPopularVideoMorphItems(
    state: PopularPageStateHolder,
): (com.aritxonly.bdfun.core.model.video.VideoItem) -> List<com.aritxonly.teakui.navigation.TeakMorphMenuItem> {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return remember(context, scope, state) {
        { video ->
            listOf(
                com.aritxonly.teakui.navigation.TeakMorphMenuItem(text = video.bvid) {
                    val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
                    clipboard?.setPrimaryClip(
                        android.content.ClipData.newPlainText("BV 号", video.bvid),
                    )
                    android.widget.Toast.makeText(context, "已复制 BV 号", android.widget.Toast.LENGTH_SHORT).show()
                },
                com.aritxonly.teakui.navigation.TeakMorphMenuItem(text = "添加至稍后再看") {
                    scope.launch {
                        val result = com.aritxonly.bdfun.AppGraph.videoActions.watchLater(video.aid)
                        val message = if (result is com.aritxonly.bdfun.core.common.Outcome.Failure) {
                            "添加失败，请稍后重试"
                        } else {
                            "已添加至稍后再看"
                        }
                        android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
                    }
                },
                com.aritxonly.teakui.navigation.TeakMorphMenuItem(
                    text = "拉黑 ${video.ownerName}",
                    enabled = video.ownerMid > 0L,
                    danger = true,
                ) {
                    scope.launch {
                        val result = com.aritxonly.bdfun.AppGraph.blockUser(video.ownerMid)
                        val message = if (result is com.aritxonly.bdfun.core.common.Outcome.Failure) {
                            "拉黑失败，请稍后重试"
                        } else {
                            "已拉黑 ${video.ownerName}"
                        }
                        android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
                    }
                },
                com.aritxonly.teakui.navigation.TeakMorphMenuItem(text = "举报", enabled = video.aid > 0, danger = true) {
                    com.aritxonly.bdfun.ui.openVideoReport(context, video.aid)
                },
            )
        }
    }
}