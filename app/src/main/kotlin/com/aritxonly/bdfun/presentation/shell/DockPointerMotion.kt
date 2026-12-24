package com.aritxonly.bdfun

import androidx.compose.ui.geometry.Offset
import com.aritxonly.bdfun.feature.video.application.DiscReleaseAction
import com.aritxonly.bdfun.feature.video.application.discReleaseAction
import com.aritxonly.bdfun.ui.DiscGestureGeometry
import kotlin.math.abs

/** 搜索槽按路径长度消除误触；唱片沿用独立手势的净位移、方向及长按规则。 */
internal class DockPointerMotion(
    val ownsDisc: Boolean,
    private val stackSlop: Float,
    private val disc: DiscGestureGeometry,
) {
    private var path = 0f
    var dragging = false
        private set

    fun move(offset: Offset, delta: Offset) {
        if (dragging) return
        path += delta.getDistance()
        dragging = if (ownsDisc) offset.getDistance() > disc.touchSlop else path > stackSlop
    }

    fun isHorizontal(offset: Offset): Boolean =
        if (ownsDisc) abs(offset.x) >= abs(offset.y) else abs(offset.x) > abs(offset.y)

    fun discAction(offset: Offset, held: Boolean): DiscReleaseAction =
        if (ownsDisc) discReleaseAction(offset.x, offset.y, offset.getDistance(), held, disc.swipeThreshold, disc.touchSlop)
        else DiscReleaseAction.None
}

/** 弧形拖动按唱片松手时的主方向提交，未达到唱片阈值则继续走底栏自己的甩动。 */
internal fun DockGesture.onDiscRelease(action: DiscReleaseAction): DockGesture = when (action) {
    DiscReleaseAction.Next, DiscReleaseAction.Previous -> DockGesture.Horizontal
    DiscReleaseAction.Exit -> DockGesture.Dismiss
    DiscReleaseAction.TogglePlayback -> DockGesture.Switch
    DiscReleaseAction.Open, DiscReleaseAction.None -> this
}
