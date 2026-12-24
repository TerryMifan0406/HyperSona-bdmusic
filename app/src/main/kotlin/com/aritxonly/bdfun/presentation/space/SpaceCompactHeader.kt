package com.aritxonly.bdfun

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged

@Composable
internal fun SpaceCompactHeader(
    content: SpaceScreenContent, layout: SpaceScreenLayout, actions: SpaceScreenActions,
) {
    val header = layout.header
    val drag = rememberUpdatedState(actions.onPageDrag)
    val scrollState = rememberScrollableState { delta -> -drag.value(-delta) }
    // 竖屏旧逻辑：资料头部（含分段栏）在 Pager 之外，
    // 切分段时只有下方内容横向移动，头部不动。
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .collapseHeaderContainer(header.heightPx, header.collapsePx, 0)
            .scrollable(state = scrollState, orientation = Orientation.Vertical),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { header.heightPx = it.height }
                .graphicsLayer { translationY = -header.collapsePx },
        ) {
            SpaceCompactProfile(content, actions)
        }
    }
}
