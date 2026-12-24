package com.aritxonly.bdfun

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.ui.HomeTopBarHeight
import com.aritxonly.bdfun.ui.homeTopBarHeight

@Composable
internal fun androidx.compose.foundation.layout.BoxScope.MainHomeChrome(
    settings: SettingsBindings,
    shell: MainShellState,
    pageFloat: () -> Float,
) {
    val ui = shell.ui
    // 推荐 / 直播 / 热门 / 番剧 / 影视 各自一份滚动进度，但顶栏和搜索过渡是同一份实现。
    val activeChrome = when (ui.homeSection) {
        1 -> shell.chrome.live
        2 -> shell.chrome.popular
        3 -> shell.chrome.bangumi
        4 -> shell.chrome.cinema
        else -> shell.chrome.home
    }
    // 哔哩哔哩布局：分段条随手指方向收起/露出；HyperOS 4 的底栏搜索页不适用。
    val tabsAway = androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (settings.interfaceStyle == 0 && !ui.showSearch) activeChrome.scrollAway else 0f,
        animationSpec = androidx.compose.animation.core.tween(220),
        label = "homeTabsAway",
    )
    // 哔哩哔哩/经典布局把分段条另起一行，顶栏内容比单行高 40dp；渐进模糊仍按单行铺，
    // 否则首页的模糊/染色会比 HyperOS 4（以及其他页面）多往下糊一截。
    if (!(ui.showSearch && (ui.searchSubmitted != null || ui.searchReturnTarget != null) && com.aritxonly.bdfun.ui.useSingleRowSearchResults())) MainTopBarChrome(
        shell = shell,
        pageIndex = 0,
        pageFloat = pageFloat,
        surface = activeChrome,
        materialContentHeightLimit = homeBarMaterialHeightLimit(settings),
    ) {
        MainHomeBarContent(
            settings, shell,
            tabsCollapseProgress = { tabsAway.value },
        )
    }
    PlatformSwitchMenu(shell.ui.platformMenu) { shell.ui.platformSwitchTick++ }


}

/**
 * 分段条另起一行的布局（哔哩哔哩/经典竖屏）只按单行顶栏给渐进模糊定高：
 * 否则 104dp 的顶栏会把模糊和染色一起拉长，比 HyperOS 4 和其他页面多糊一截。
 */
@Composable
private fun homeBarMaterialHeightLimit(settings: SettingsBindings): androidx.compose.ui.unit.Dp? {
    if (homeTopBarHeight(settings.interfaceStyle) <= HomeTopBarHeight) return null
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    return HomeTopBarHeight + statusBarTop
}
