package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** 楼中楼面板在页面里的矩形（px）。 */
internal data class CommentThreadPanelRect(
    val x: Int = 0,
    val y: Int = 0,
    val width: Int = 0,
    val height: Int = 0,
)

/**
 * 楼中楼面板几何：顶边贴播放器底边，底边到屏幕底；宽屏贴右，右侧让出安全区。
 *
 * 这套数值原先是写进 Dialog 窗口参数的（`ConfigureCommentThreadWindow`）。
 * 换成页面内覆盖层后必须逐值复刻：偏一档就会把播放器盖住，或者面板整块上飘。
 *
 * @param overlapPx 与播放器底边重叠的量；原来用来抵消窗口更新比播放器慢一帧的接缝。
 */
internal fun resolveCommentThreadPanelRect(
    containerWidthPx: Int,
    containerHeightPx: Int,
    playerBottomPx: Float,
    minTopPx: Float,
    paneWidthPx: Int?,
    safeRightPx: Int,
    overlapPx: Float = 0f,
): CommentThreadPanelRect {
    if (containerWidthPx <= 0 || containerHeightPx <= 0) return CommentThreadPanelRect()
    val topPx = maxOf(playerBottomPx - overlapPx, minTopPx)
        .coerceIn(0f, containerHeightPx.toFloat())
    val width = (paneWidthPx ?: containerWidthPx).coerceIn(1, containerWidthPx)
    // 分栏时面板贴右；整宽时从左边开始。
    val x = if (paneWidthPx == null) 0 else (containerWidthPx - width - safeRightPx).coerceAtLeast(0)
    // 顶边取整后按同一整数算高度，保证底边正好落在容器底（原来窗口按浮点算会少 1px）。
    val y = topPx.toInt()
    return CommentThreadPanelRect(
        x = x,
        y = y,
        width = width,
        height = (containerHeightPx - y).coerceAtLeast(1),
    )
}

/**
 * 组合期版本：容器尺寸由覆盖槽量好后传进来，播放器底边跟随页面状态。
 *
 * 视频页读页面记录的播放器底边；动态详情没有播放器，靠 `minTopPx` 把面板压到返回键下面。
 */
@Composable
internal fun rememberCommentThreadPanelRect(
    layout: ThreadSheetLayout,
    containerWidthPx: Int,
    containerHeightPx: Int,
): CommentThreadPanelRect {
    val density = LocalDensity.current
    val playerBottomPx = layout.playerBottomDp?.let { with(density) { it.toPx() } }
        ?: LocalVideoPageState.current.playerBottomPx
    val safeRightPx = WindowInsets.safeDrawing.getRight(density, LayoutDirection.Ltr)
    // 与播放器底边不再重叠：半屏常显进度条就画在画面最底部 2dp，
    // 保留重叠会把那条进度条盖掉（只在边缘留一条让位，不改变面板其他几何）。
    val overlapPx = 0f
    return remember(layout, containerWidthPx, containerHeightPx, playerBottomPx, safeRightPx) {
        resolveCommentThreadPanelRect(
            containerWidthPx = containerWidthPx,
            containerHeightPx = containerHeightPx,
            playerBottomPx = playerBottomPx,
            minTopPx = layout.minTopPx,
            paneWidthPx = layout.paneWidth?.let { with(density) { it.roundToPx() } },
            safeRightPx = safeRightPx,
            overlapPx = overlapPx,
        )
    }
}
