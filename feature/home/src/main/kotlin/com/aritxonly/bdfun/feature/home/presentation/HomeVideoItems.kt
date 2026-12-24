package com.aritxonly.bdfun.feature.home.presentation

import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.teakui.navigation.TeakMorphMenuState

internal fun androidx.compose.foundation.lazy.grid.LazyGridScope.homeVideoItems(
    state: HomeFeedState, largeCards: Boolean, autoPlay: HomeLargeCardAutoPlay,
    ui: HomePresentationStateHolder, onOpenVideo: (VideoItem) -> Unit, host: HomePresentationHost,
    videos: List<VideoItem>,
) {
    items(items = videos, key = { it.bvid }, contentType = { largeCards }) { video ->
        // 每张卡片独立锚点：Miuix 的 anchor 只记录最后一次 bounds。
        val cardMenu = remember(video.bvid) { TeakMorphMenuState() }
        // 长按：从手指位置长出来，不画省略号副本；省略号：从图标长出来。
        val openLongPress = remember(state, ui, video) {
            { point: androidx.compose.ui.geometry.Rect ->
                state.menuVideo = video
                state.menuState = ui.pointMenuState
                ui.pressPoint = androidx.compose.ui.geometry.Offset(point.left, point.top)
                ui.openPointMenu = true
            }
        }
        val openVideo = remember(state, video, onOpenVideo) {
            { state.open(video); onOpenVideo(video) }
        }
        val openMenu = remember(state, video, cardMenu) {
            {
                state.menuVideo = video
                state.menuState = cardMenu
            }
        }
        // derivedStateOf 只在“这张卡是否正在播放”翻转时触发重组，选中项变化不会让整格一起重绘。
        val playing by remember(autoPlay.enabled, autoPlay.quality, ui.autoPlayId, video.bvid) {
            derivedStateOf { autoPlay.enabled && ui.autoPlayId.value == video.bvid }
        }
        host.card(
            video, largeCards,
            autoPlay.copy(playing = playing),
            openVideo,
            openLongPress,
            openLongPress,
            cardMenu,
            openMenu,
        )
    }
}
