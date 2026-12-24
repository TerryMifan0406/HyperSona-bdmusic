package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.aritxonly.teakui.TeakSearchDock
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import com.aritxonly.teakui.material.TeakGlassIconButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun SettingsCategorySearchButton(onSearch: () -> Unit) {
    // 和页面左上角返回键同尺寸的圆形钮；经典样式由 TeakGlassIconButton 自动退化为平面圆底。
    TeakGlassIconButton(topBarTool = true, onClick = onSearch, size = TeakChromeDefaults.currentTopBarButtonSize) {
        Icon(teakIcons.Search, "搜索当前分类", tint = MiuixTheme.colorScheme.onSurface, modifier = Modifier.size(TeakChromeDefaults.currentTopBarIconSize))
    }
}

@Composable
internal fun BoxScope.SettingsSearchDock(session: SettingsBrowserSession) {
    TeakSearchDock(
        query = session.navigation.query,
        active = session.navigation.searching,
        placeholder = "搜索设置",
        activePlaceholder = if (session.navigation.searchRoute == null) "搜索全部设置" else "搜索当前分类",
        onActivate = { session.browser.search() },
        onQueryChange = session.browser::query,
        modifier = Modifier.align(Alignment.BottomStart),
    )
}
