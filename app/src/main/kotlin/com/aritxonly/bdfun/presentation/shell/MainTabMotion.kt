package com.aritxonly.bdfun

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.layout
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics

/** 底栏仅支持点击切页。连续位移只供图层读取，业务页不跟随途经的中间页面切换。 */
@Stable
internal class MainTabMotion(val pageCount: Int, initial: Int = 0) {
    private val offset = Animatable(initial.toFloat())
    val position get() = offset.value
    var settledPage by mutableIntStateOf(initial)
        private set
    val currentPage get() = settledPage
    var targetPage by mutableIntStateOf(initial)
        private set
    val isScrollInProgress get() = offset.isRunning || settledPage != targetPage

    suspend fun animateScrollToPage(index: Int) {
        targetPage = index
        // 这里的单位是页，原来按像素设置的 1f 阈值会让短距离切页直接跳到终点。
        offset.animateTo(index.toFloat(), spring(stiffness = 343f, visibilityThreshold = .0008f))
        settledPage = index
    }

    suspend fun scrollToPage(index: Int) {
        targetPage = index
        offset.snapTo(index.toFloat())
        settledPage = index
    }

    companion object {
        fun saver(count: Int) = Saver<MainTabMotion, Int>(
            save = { it.settledPage }, restore = { MainTabMotion(count, it.coerceIn(0, count - 1)) },
        )
    }
}

@Composable
internal fun MainTabLayers(pager: MainTabMotion, retained: Int, content: @Composable (Int) -> Unit) {
    val direction = if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Ltr) 1 else -1
    // 整条内容带在绘制阶段只平移一次。逐页更新 translationX 会在每帧重新分发
    // 所有卡片的全局坐标，引起图片、菜单锚点和玻璃采样范围的重复计算。
    Box(Modifier.fillMaxSize().clipToBounds().drawWithContent {
        val shift = (pager.settledPage - pager.position) * size.width * direction
        translate(left = shift) { this@drawWithContent.drawContent() }
    }) {
        repeat(pager.pageCount) { page ->
            if (page <= retained || page == pager.settledPage || page == pager.targetPage) key(page) {
                val semantics = if (page == pager.settledPage) Modifier else Modifier.clearAndSetSemantics {}
                // 静止时只放置当前页。隐藏页保留状态和测量结果，不接收动态页的边缘手势。
                Box(Modifier.fillMaxSize().then(semantics).layout { measurable, constraints ->
                    val child = measurable.measure(constraints)
                    layout(child.width, child.height) {
                        val delta = page - pager.settledPage
                        if (delta == 0 || pager.isScrollInProgress) {
                            child.placeWithLayer(delta * child.width * direction, 0) {
                                clip = true
                                // 移动时复用页面纹理，避免顶栏、底栏反复采样时重绘整屏卡片。
                                compositingStrategy = if (pager.isScrollInProgress) CompositingStrategy.Offscreen
                                    else CompositingStrategy.Auto
                            }
                        }
                    }
                }) { content(page) }
            }
        }
        // 过渡中内容的布局坐标仍属于起始页，避免误点；顶栏和底栏仍可重新选页。
        if (pager.isScrollInProgress) {
            Box(Modifier.fillMaxSize().pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                }
            })
        }
    }
}

/** 预先测量顶栏，隐藏时不放置、不参与点击和玻璃采样，切页无需重建整组按钮。 */
internal fun Modifier.placeVisibleChrome(visible: () -> Boolean) = layout { measurable, constraints ->
    val bar = measurable.measure(constraints)
    layout(bar.width, bar.height) { if (visible()) bar.placeRelative(0, 0) }
}
