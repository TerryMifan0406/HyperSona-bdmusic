package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 状态栏高度（dp）。
 *
 * 优先用 `statusBarsIgnoringVisibility`：全屏进出、状态栏隐藏时数值不会瞬间变 0。
 * 刚进 Activity 的头一帧 window insets 可能还没下发（读到 0），这时用系统资源
 * `android:dimen/status_bar_height` 兜底——它是每台设备自己的真实高度，不是写死的 24dp。
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun rememberStatusBarTop(): Dp {
    val fromInsets = WindowInsets.statusBarsIgnoringVisibility
        .asPaddingValues()
        .calculateTopPadding()
    if (fromInsets > 0.dp) return fromInsets
    val context = LocalContext.current
    val density = LocalDensity.current
    return remember(context, density) {
        val id = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        if (id > 0) {
            with(density) { context.resources.getDimensionPixelSize(id).toDp() }
        } else {
            0.dp
        }
    }
}

/**
 * 视频页底部 sheet 的最大高度：让浮层最高能顶到播放器下边界，不把半屏视频盖住。
 *
 * 全屏、分栏或读不到播放器底边时返回 [fallback]（保持原 MEDIUM 高度）；
 * 正常的半屏竖屏播放器会得到「窗口高度 - 播放器底边」，也就是展开到最高时
 * 面板顶边正好贴着播放器下方那条线，中间不再留固定间隙。
 */
@Composable
fun rememberVideoSheetMaxHeight(
    playerBottomPx: Float,
    fullscreen: Boolean,
    fallback: Dp = 600.dp,
): Dp {
    val density = LocalDensity.current
    val windowHeight = androidx.compose.ui.platform.LocalWindowInfo.current.containerDpSize.height
    val size = androidx.compose.ui.platform.LocalWindowInfo.current.containerDpSize
    val smallest = LocalConfiguration.current.smallestScreenWidthDp
    val split = resolveVideoPaneLayout(size.width.value, size.height.value, smallest).isSplit
    val knownBottom = if (fullscreen || split || playerBottomPx <= 0f) null else with(density) { playerBottomPx.toDp() }
    return resolveVideoSheetMaxHeight(windowHeight, knownBottom, if (split) 720.dp else fallback)
}

/**
 * 视频页 sheet 的纯高度计算：最高点 = 播放器下沿（[windowHeight] - [playerBottom]）。
 *
 * [playerBottom] 为 null（全屏/分栏/还没测出播放器底边）时保留 [fallback]；
 * 扣除 sheet 顶部 8dp 拖动条，使整个浮层顶边与播放器底边重合。
 */
internal fun resolveVideoSheetMaxHeight(
    windowHeight: Dp,
    playerBottom: Dp?,
    fallback: Dp,
): Dp = if (playerBottom == null || playerBottom <= 0.dp) {
    fallback
} else {
    (windowHeight - playerBottom - 8.dp).coerceAtLeast(0.dp)
}

/** 导航栏高度（dp）：Dialog 里 `navigationBarsPadding()` 偶尔读不到 insets，用系统资源兜底。 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun rememberNavigationBarBottom(): Dp {
    val fromInsets = WindowInsets.navigationBarsIgnoringVisibility
        .asPaddingValues()
        .calculateBottomPadding()
    if (fromInsets > 0.dp) return fromInsets
    val context = LocalContext.current
    val density = LocalDensity.current
    return remember(context, density) {
        val id = context.resources.getIdentifier("navigation_bar_height", "dimen", "android")
        if (id > 0) {
            with(density) { context.resources.getDimensionPixelSize(id).toDp() }
        } else {
            0.dp
        }
    }
}
