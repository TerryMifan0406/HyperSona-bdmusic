package com.aritxonly.bdfun.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow

/** 菜单打开时才读取卡片矩形。跨窗口菜单按原坐标约定加上宿主 View 的屏幕偏移。 */
internal class CardBoundsHolder(private val screenView: android.view.View? = null) {
    private var coordinates: LayoutCoordinates? = null

    val value: Rect
        get() {
            val bounds = coordinates?.takeIf { it.isAttached }?.boundsInWindow() ?: return Rect.Zero
            val view = screenView ?: return bounds
            val location = IntArray(2)
            view.getLocationOnScreen(location)
            return bounds.translate(location[0].toFloat(), location[1].toFloat())
        }

    /** 只记录本次布局坐标；滚动期间不做任何分配。 */
    fun attach(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates
    }
}

/** 长按起点（卡片内坐标）。只在指针事件与长按回调里读写，同样不需要 Compose State。 */
internal class CardPressPoint {
    var value: Offset = Offset.Zero
}
