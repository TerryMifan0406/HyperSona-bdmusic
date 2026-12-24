package com.aritxonly.bdfun.ui

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.State
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.unit.Density
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.LayerBackdrop

/** 主搜索页录制的整页底片；顶部搜索框与窄屏 Popup 分段共用。 */
internal val LocalSearchPageBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/**
 * 跨 Popup 的采样层不会随主窗口内容自动失效，在绘制时订阅滚动和显隐动画。
 *
 * Popup 有自己的窗口原点，而 [LayerBackdrop] 的跨窗口回退用窗口内坐标定位；
 * [screenSpace] 时改用屏幕坐标，让 Popup 里的玻璃和主窗口顶栏看到同一块底片。
 */
internal class SearchLiveBackdrop(
    private val source: Backdrop,
    private val tabsAway: State<Float>,
    private val pager: PagerState,
    private val lists: List<LazyGridState>,
    private val screenSpace: Boolean = false,
) : Backdrop by source {
    // Popup 与录制层不在同一个窗口：交给主题的边界裁剪会按窗口内坐标算错，跳过即可。
    override val backdropCoordinates: LayoutCoordinates?
        get() = if (screenSpace) null else source.backdropCoordinates

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
        downscaleFactor: Float,
    ) {
        tabsAway.value
        pager.currentPageOffsetFraction
        lists.forEach { it.firstVisibleItemIndex; it.firstVisibleItemScrollOffset }
        val layer = source as? LayerBackdrop
        val consumer = coordinates?.takeIf { it.isAttached }
        val origin = layer?.backdropCoordinates?.takeIf { it.isAttached }
        if (screenSpace && layer != null && consumer != null && origin != null && layerBlock == null) {
            val offset = consumer.positionOnScreen() - origin.positionOnScreen()
            val inverse = 1f / downscaleFactor.coerceAtLeast(1f)
            withTransform({
                translate(-offset.x * inverse, -offset.y * inverse)
                scale(inverse, inverse, androidx.compose.ui.geometry.Offset.Zero)
            }) { drawLayer(layer.graphicsLayer) }
        } else {
            with(source) { drawBackdrop(density, coordinates, layerBlock, downscaleFactor) }
        }
    }
}
