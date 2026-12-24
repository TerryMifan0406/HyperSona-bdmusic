package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.unit.Dp
import com.aritxonly.bdfun.AppGraph
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

private const val FeedAutoPlayDelayMs = 1_500L

/** 动态卡片的自动播放/静音投影；普通列表和 UP pager 共用同一份。 */
@Composable
internal fun rememberFeedMedia(state: FeedState, active: Boolean): FeedMedia {
    // 只在滚动停下来后判断：离屏幕中心最近的那条如果是视频，就静音自动播放。
    val ui = remember { FeedAutoPlayStateHolder() }
    val dynamicAutoPlay = active && AppGraph.settings.dynamicAutoPlay &&
        androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
    val autoPlayMuted = AppGraph.settings.dynamicAutoPlayMuted
    LaunchedEffect(state, state.filterMid, dynamicAutoPlay) {
        ui.select(null)
        if (!dynamicAutoPlay) return@LaunchedEffect
        snapshotFlow {
            val list = state.listState
            if (list.isScrollInProgress) return@snapshotFlow null
            val info = list.layoutInfo
            val center = (info.viewportStartOffset + info.viewportEndOffset) / 2f
            val nearest = info.visibleItemsInfo.minByOrNull {
                kotlin.math.abs(it.offset.y + it.size.height / 2f - center)
            } ?: return@snapshotFlow null
            val key = nearest.key as? String ?: return@snapshotFlow null
            val items = state.items
            // 普通列表最多在首部插一张头像卡；过滤过的 UP 页仍按真实 key 回查。
            val item = items.getOrNull(nearest.index)?.takeIf { it.id == key }
                ?: items.getOrNull(nearest.index - 1)?.takeIf { it.id == key }
                ?: items.firstOrNull { it.id == key }
            item?.takeIf { it.video != null || it.orig?.video != null }?.id
        }.collectLatest { candidate ->
            ui.select(null)
            if (candidate != null) {
                delay(FeedAutoPlayDelayMs)
                ui.select(candidate)
            }
        }
    }

    // onToggleMute 必须是稳定引用：它一变，动态卡片的 cardActions remember 就会整排失效、
    // 所有可见卡片一起重组。用 rememberUpdatedState 读最新值，lambda 只建一次。
    val mutedState = rememberUpdatedState(autoPlayMuted)
    val onToggleMute = remember {
        { AppGraph.settings.dynamicAutoPlayMuted = !mutedState.value }
    }
    return remember(dynamicAutoPlay, ui, autoPlayMuted) {
        FeedMedia(dynamicAutoPlay, ui.autoPlayId, autoPlayMuted, onToggleMute)
    }
}

@Composable
internal fun FeedContent(
    state: FeedState, statusTop: Dp,
    actions: FeedActions,
    media: FeedMedia,
    ring: FeedAvatarRingState,
    onSelectUp: (Long) -> Unit,
    onExitUp: () -> Unit,
    items: List<com.aritxonly.bdfun.core.model.feed.FeedItem> = state.items,
    listState: androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState = state.listState,
) {
    FeedGrid(state, statusTop, actions, media, ring, onSelectUp, onExitUp,
        items, listState)
}
