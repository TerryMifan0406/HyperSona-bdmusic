package com.aritxonly.bdfun.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.chrome.TeakGrabberBar

/** 拖到一半就当作已经收起，不再响应手势，避免看不见的条抢走滑动。 */
private const val GrabberHiddenThreshold = 0.5f

/**
 * UP 页顶部的下拉退出条。
 *
 * 视觉与 Sheet 拖拽条完全同源：45dp × 4dp，按压缩到 55dp / 1.15 倍。
 * 只有这根条接手势，列表本身不用下拉刷新，也不会和滚动抢事件。
 *
 * [headerProgress] 与头像名称、顶栏模糊共用同一个进度（0=顶部、1=滑走），
 * 所以内容往下滚时它会和名称同一拍淡出，不会单独常驻在栏底。
 */
@Composable
internal fun FeedUpExitGrabber(
    pull: FeedUpPullController,
    modifier: Modifier = Modifier,
    headerProgress: State<Float>? = null,
) {
    val progress = { headerProgress?.value ?: 0f }
    val dragState = rememberDraggableState { delta ->
        if (progress() < GrabberHiddenThreshold) pull.drag(delta)
    }
    val pressed = pull.pressed
    val width by animateDpAsState(
        targetValue = if (pressed) 55.dp else 45.dp,
        animationSpec = tween(if (pressed) 100 else 150),
        label = "feedUpGrabberWidth",
    )
    Box(
        modifier = modifier
            // 绘制期读取进度：补间期间只重画，不重组整条头像栏。
            .graphicsLayer { alpha = 1f - progress() }
            .draggable(
                state = dragState,
                orientation = Orientation.Vertical,
                onDragStarted = { if (progress() < GrabberHiddenThreshold) pull.start() },
                onDragStopped = { velocity ->
                    if (progress() < GrabberHiddenThreshold) pull.end(velocity)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        TeakGrabberBar(width = width, pressed = pressed)
    }
}
