package com.aritxonly.bdfun

import com.aritxonly.teakui.theme.TeakStyle


import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.navigation.TeakFloatingTabBarDefaults
import com.aritxonly.teakui.theme.TeakUiStyle
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.ui.UiSwapDurationMs
import com.aritxonly.bdfun.ui.rememberManualProgress
import com.aritxonly.bdfun.ui.rememberSpringFloat
import com.aritxonly.bdfun.ui.BackgroundPlayback
import com.aritxonly.bdfun.ui.rememberDiscPlacement

internal data class MainBottomNavigationVisual(
    val tabBarCovered: Boolean, val tabBarAlpha: Float, val barSelectedColor: Color,
    val discSlot: Float, val discShift: androidx.compose.ui.unit.Dp,
    val discEndPadding: androidx.compose.ui.unit.Dp, val discBottomOffset: androidx.compose.ui.unit.Dp,
    /** 宽屏下唱片画在右下角搜索键的位置（B 站布局）或搜索键上方（HyperOS 4）。 */
    val discWide: Boolean,
)

@Composable
internal fun rememberMainBottomNavigationVisual(
    settings: SettingsBindings, dark: Boolean, wideNavigation: Boolean, searchVisible: Boolean, itemCount: Int,
): MainBottomNavigationVisual {
    // 视频详情页隐藏底栏，避免遮挡播放器控件
    val tabBarCovered = searchVisible
    val tabBarAlpha = rememberManualProgress(
        if (tabBarCovered) 0f else 1f,
        UiSwapDurationMs,
    )
    val barSelectedColor = if (com.aritxonly.teakui.LocalTeakThemeMode.current == com.aritxonly.teakui.ThemeMode.Origin) {
        top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.primary
    } else if (settings.colorStyle == 1) {
        if (dark) Color.White else Color(0xFF1B1C1F)
    } else {
        BrandPink
    }

    // 搜索页不能出现唱片；搜索覆盖层打开时和底栏一起立即隐藏。
    // 宽屏：B 站布局（0）唱片占右下角搜索键的位置，HyperOS 4（2）压在搜索键上方；
    // 经典布局宽屏走贴边底栏，不参与这套。
    val discWide = wideNavigation && !TeakUiStyle.current.layout.edgeNavigation &&
        (settings.interfaceStyle == 0 || settings.interfaceStyle == 2)
    // 播放控件选「画中画」时由系统小窗接管，底栏不再多停一张唱片。
    val discVisible = !searchVisible && settings.showDiscAfterVideo && settings.exitVideoControl == 1 &&
        BackgroundPlayback.active && (!wideNavigation || discWide)
    val discSlot = rememberSpringFloat(
        target = if (discVisible) 1f else 0f,
        stiffness = 300f,
        damping = 26f,
    )
    // 底部唱片出现时，底栏本身的高度和宽度完全不动，只是给唱片腾地方。
    //
    // 浮动胶囊样式：底栏不是满屏宽（宽度受主题的单格上限约束）。
    // 有唱片时，底栏 + 8dp 缝隙 + 唱片作为“一组”整体居中，
    // 底栏离屏幕左边的距离 = 唱片离屏幕右边的距离，所以整条栏左移半个唱片位。
    // 经典样式：底栏是整条贴边，平移会把最左的 Tab 推出屏幕、右侧露底，
    // 因此整条栏一像素都不挪；唱片改由 DiscPlacement 抬到栏上方（bottomOffset 为负）。
    val windowWidthDp = LocalConfiguration.current.screenWidthDp.dp
    val tabBarWidth = minOf(
        TeakFloatingTabBarDefaults.maximumDockWidth(itemCount),
        (windowWidthDp - 32.dp).coerceAtLeast(0.dp),
    )
    val discWidth = TeakFloatingTabBarDefaults.Height
    val discPlacement = rememberDiscPlacement(settings, itemCount)
    val discGap = 8.dp
    // 整组居中后的左留白。
    val groupLeft = ((windowWidthDp - tabBarWidth - discGap - discWidth) / 2)
        .coerceAtLeast(0.dp)
    val edgeNavigation = TeakUiStyle.current.layout.edgeNavigation
    val discShift = when {
        TeakStyle.fromStoredValue(settings.interfaceStyle).layout.hasBottomSearch -> 0.dp
        edgeNavigation -> 0.dp
        // 底栏从“自己居中”变成“跟着唱片一起居中”，只往左让半个唱片位。
        else -> (windowWidthDp - tabBarWidth) / 2 - groupLeft
    }
    // 所有页面的唱片位置统一由 rememberDiscPlacement 计算，保证和首页一致。
    val discEndPadding = if (wideNavigation) 16.dp else discPlacement.endPadding
    val discBottomOffset = discPlacement.bottomOffset

    return MainBottomNavigationVisual(
        tabBarCovered, tabBarAlpha, barSelectedColor, discSlot, discShift, discEndPadding, discBottomOffset,
        discWide = discWide,
    )
}
