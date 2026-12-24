package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.domain.SearchFilterState
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.material.LocalTeakBackdrop
import com.aritxonly.teakui.material.TeakGlassIconButton
import com.aritxonly.teakui.navigation.AdaptiveScrollableTabs
import com.aritxonly.teakui.navigation.TeakMorphMenuAnchor
import com.aritxonly.teakui.navigation.TeakPagerTabs
import com.aritxonly.teakui.theme.TeakUiStyle
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 筛选按钮直径与分段同高（首页顶栏的分段行高也是 40dp）。 */
private val ResultsHeaderHeight: Dp
    @Composable get() = TeakChromeDefaults.currentTopBarButtonSize
private val ResultsHeaderGap: Dp = 8.dp
private val ResultsHeaderInset: Dp = 12.dp
private val ResultsTabLabels = listOf("视频", "番剧", "影视", "用户")

@Composable
internal fun ResultsTabHeader(
    tab: Int,
    onTabChange: (Int) -> Unit,
    position: androidx.compose.runtime.State<Float>,
    filterMenu: SearchFilterMenuController,
    filters: SearchFilterState,
    onFiltersChange: (SearchFilterState) -> Unit,
    onApplyFilters: (SearchFilterState) -> Unit,
    modifier: Modifier = Modifier,
) {
    val wide = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 600
    // 窄屏（哔哩哔哩 / 现代，经典除外）统一拉满整行：只在右侧给筛选让位。
    val fullRow = !wide && !TeakUiStyle.isClassic
    if (fullRow) {
        Row(
            modifier = modifier.fillMaxWidth().height(ResultsHeaderHeight).padding(horizontal = ResultsHeaderInset),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ResultsHeaderGap),
        ) {
            // 完全沿用哔哩哔哩布局首页的分段：同一个组件、同一套玻璃和阴影。
            AdaptiveScrollableTabs(
                options = ResultsTabLabels,
                selected = tab,
                onSelect = onTabChange,
                modifier = Modifier.weight(1f),
                position = position,
                fullWidth = true,
            )
            FilterAnchor(filterMenu, Modifier)
        }
        return
    }
    Box(
        modifier = modifier.height(ResultsHeaderHeight),
    ) {
        TeakPagerTabs(
            options = ResultsTabLabels,
            selected = tab,
            onSelect = onTabChange,
            itemWidth = 58.dp,
            position = position,
            modifier = Modifier.align(if (wide) Alignment.CenterEnd else Alignment.Center)
                .padding(end = if (wide) 64.dp else 0.dp),
        )
        // 漏斗：和收藏页同款的玻璃形变菜单，从按钮自身矩形长成筛选面板。
        FilterAnchor(
            filterMenu,
            // 顶栏清空按钮的右边距也是 12dp，这里正好对齐。
            Modifier.align(Alignment.CenterEnd).padding(end = ResultsHeaderInset),
        )
    }
}

@Composable
private fun FilterAnchor(filterMenu: SearchFilterMenuController, modifier: Modifier) {
    TeakMorphMenuAnchor(
        state = filterMenu.state,
        modifier = modifier,
        onClick = filterMenu::requestOpen,
        // 打开交给外部状态 effect：宿主窗口要先组合好，形变起点才有效。
        autoOpen = false,
    ) { onClick ->
        TeakGlassIconButton(
            topBarTool = true,
            flatBackgroundAlpha = com.aritxonly.teakui.material.TeakGlassDefaults.flatBackgroundAlpha(),
            onClick = onClick,
            size = ResultsHeaderHeight,
            backdrop = LocalTeakBackdrop.current,
        ) {
            FunnelGlyph()
        }
    }
}

@Composable
internal fun FunnelGlyph() {
    AppGlyph(teakIcons.Filter, MiuixTheme.colorScheme.onBackground,
        size = TeakChromeDefaults.currentTopBarIconSize, contentDescription = "筛选")
}
