package com.aritxonly.bdfun

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import com.aritxonly.teakui.chrome.TeakPageBottomShade
import com.aritxonly.teakui.theme.TeakUiStyle
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 仅为竖屏悬浮底栏提供内容渐隐；与底栏共用显隐层，不进入玻璃采样树。 */
@Composable
internal fun BoxScope.MainBottomNavigationShade(
    settings: SettingsBindings, wideNavigation: Boolean, barAlpha: Float,
) {
    val window = LocalWindowInfo.current.containerSize
    // 经典底栏是贴边不透明栏，不需要内容渐隐（窄屏与宽屏一致）。
    if (window.height <= window.width || TeakUiStyle.isClassic) return
    PageBottomShade(settings, wideNavigation, barAlpha)
}

/**
 * 内容之上的非交互渐隐，放在浮动控件之前绘制。
 *
 * 渐变参数统一在 [TeakPageBottomShade]，这里只保留竖屏/界面风格的开关，
 * 让首页、视频页和所有二级页共用同一份高度与色标。
 */
@Composable
internal fun BoxScope.PageBottomShade(
    settings: SettingsBindings, wideNavigation: Boolean = false, alpha: Float = 1f,
    background: Color = MiuixTheme.colorScheme.background,
) {
    val window = LocalWindowInfo.current.containerSize
    if (window.height <= window.width || TeakUiStyle.isClassic) return
    val lift = if (!wideNavigation && settings.bottomBarRaise) TeakChromeDefaults.RaisedBottomBarExtra else 0.dp
    TeakPageBottomShade(alpha = { alpha }, background = background, lift = lift)
}
