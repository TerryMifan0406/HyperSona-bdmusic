package com.aritxonly.bdfun.feature.home.presentation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs

/** 和动态页一致的停手延迟：滚动停稳 2s 后再开始预览，避免快速划过时反复起播。 */
private const val HomeLargeCardAutoPlayDelayMs = 2_000L

/**
 * 首页大卡的自动播放选择：只在滚动停稳、且大卡自动播放开启时，
 * 挑离视口中心最近的视频卡片播放；离开/被“不感兴趣”/切换到别的页面都会立刻清空。
 */
@Composable
internal fun HomeLargeCardAutoPlayEffect(
    state: HomeFeedState,
    ui: HomePresentationStateHolder,
    enabled: Boolean,
) {
    LaunchedEffect(state, ui, enabled) {
        ui.selectAutoPlay(null)
        if (!enabled) return@LaunchedEffect
        snapshotFlow { nearestAutoPlayCandidate(state) }.collectLatest { candidate ->
            ui.selectAutoPlay(null)
            if (candidate != null) {
                delay(HomeLargeCardAutoPlayDelayMs)
                ui.selectAutoPlay(candidate)
            }
        }
    }
}

/** 滚动中不选；取可见项里中心距离最小的视频，跳过骨架、页脚和已模糊的卡片。 */
private fun nearestAutoPlayCandidate(state: HomeFeedState): String? {
    val grid = state.gridState
    if (grid.isScrollInProgress) return null
    val layout = grid.layoutInfo
    if (layout.visibleItemsInfo.isEmpty()) return null
    val center = (layout.viewportStartOffset + layout.viewportEndOffset) / 2f
    val nearest = layout.visibleItemsInfo.minByOrNull { item ->
        abs(item.offset.y + item.size.height / 2f - center)
    } ?: return null
    val key = nearest.key as? String ?: return null
    val videos = state.videos
    val video = videos.getOrNull(nearest.index)?.takeIf { it.bvid == key }
        ?: videos.getOrNull(nearest.index - 1)?.takeIf { it.bvid == key }
        ?: videos.firstOrNull { it.bvid == key } ?: return null
    if (video.recommendationEpisodeId > 0L || video.bvid in state.blurredBvids) return null
    return video.bvid
}
