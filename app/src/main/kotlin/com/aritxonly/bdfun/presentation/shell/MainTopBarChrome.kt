package com.aritxonly.bdfun

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import com.aritxonly.teakui.chrome.ProgressiveTopBarMaterial
import com.aritxonly.teakui.chrome.TeakPageMaterialFrom
import com.aritxonly.teakui.chrome.TeakPageScrollState
import com.aritxonly.teakui.material.LocalTeakBackdrop
import kotlin.math.abs

/**
 * 主壳顶栏的搜索过渡：首页三段（推荐 / 直播 / 番剧）和动态页共用这一份实现。
 *
 * 以前首页和动态页各写一份，参数慢慢就漂了——「推荐修好了、直播/番剧/动态还是撕裂」
 * 这类问题基本都是两份实现不同步造成的。这里只保留一条规则：
 *
 * 1. 材质层（渐进模糊 + 玻璃）只做**淡出**，不缩放；
 * 2. 缩放 / 横移交给内容层，否则模糊采样矩形跟着缩到 0.9，动画里会切出一条清晰/模糊的硬边；
 * 3. 一镜到底时顶栏采样正文已经上移和模糊后的输出；
 * 4. 搜索页打开时采样源切到搜索页自己的 backdrop，进度切到搜索页的滚动进度。
 */
@Composable
internal fun BoxScope.MainTopBarChrome(
    shell: MainShellState,
    /** 这个顶栏属于 pager 的第几页：首页三段都是 0，动态页是 1。 */
    pageIndex: Int,
    pageFloat: () -> Float,
    /** 该页自己的滚动进度（直播/番剧用各自的 chrome）。 */
    surface: TeakPageScrollState,
    /** 本页没有搜索框时（动态页），搜索页盖上来要把顶栏一起淡掉，而不是硬切。 */
    fadesWhenSearchOpens: Boolean = false,
    /**
     * 额外的整体透明度：动态页进入 UP 页时，整条分类顶栏要让位给头像顶栏，
     * 由调用方按自己的时间线淡出，避免在这里再开一套动画。
     */
    extraAlpha: () -> Float = { 1f },
    /** 多行顶栏只让背景材质按单行高度铺；null 表示按内容高度（默认）。 */
    materialContentHeightLimit: androidx.compose.ui.unit.Dp? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val ui = shell.ui
    val bottom = shell.bottom
    val visible by remember(pageFloat, pageIndex) {
        androidx.compose.runtime.derivedStateOf { 1f - abs(pageFloat() - pageIndex) > 0.01f }
    }

    TeakPageMaterialFrom(shell.backdrops.search.takeIf { ui.showSearch }) {
        CompositionLocalProvider(
            // 搜索页打开后顶栏改采样搜索页自己的 backdrop，否则边缘会露出底下的首页。
            LocalTeakBackdrop provides if (ui.showSearch) shell.backdrops.search else LocalTeakBackdrop.current,
        ) {
            // 半透明层要撑到材质实际高度：材质比顶栏高三分之一，用它收尾底部模糊；
            // 只按顶栏高度裁剪会把那段尾巴切断，快速滚动和淡出时就是一条硬边。
            val density = LocalDensity.current
            var materialHeightPx by remember { mutableIntStateOf(0) }
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .placeVisibleChrome { visible }
                    .then(
                        if (materialHeightPx > 0) {
                            Modifier.height(with(density) { materialHeightPx.toDp() })
                        } else {
                            Modifier
                        },
                    )
                    .graphicsLayer {
                        val pageAlpha = (1f - abs(pageFloat() - pageIndex)).coerceIn(0f, 1f)
                        val searchFade = if (fadesWhenSearchOpens && ui.showSearch) {
                            (1f - shell.searchReveal).coerceIn(0f, 1f)
                        } else 1f
                        alpha = pageAlpha * (1f - bottom.bottomTopBarAlpha.value) * searchFade *
                            extraAlpha().coerceIn(0f, 1f)
                    },
            ) {
                ProgressiveTopBarMaterial(
                    scrollProgress = if (ui.showSearch) shell.chrome.search.materialProgress else surface.materialProgress,
                    onMaterialHeightPx = { px -> if (px != materialHeightPx) materialHeightPx = px },
                    materialContentHeightLimit = materialContentHeightLimit,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        modifier = Modifier.graphicsLayer {
                            val searchScale = 1f - 0.1f * bottom.bottomSearchProgress.value
                            scaleX = searchScale
                            scaleY = searchScale
                            translationX = -(pageFloat() - pageIndex) * size.width * 0.92f
                        },
                    ) {
                        content()
                    }
                }
            }
        }
    }
}
