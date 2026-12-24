package com.aritxonly.bdfun

import com.aritxonly.teakui.chrome.TeakPageChrome

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect

@Composable
internal fun MainShellEffects(shell: MainShellState) {
    val ui = shell.ui
    val tabPagerState = shell.navigation.pager
    val selected = tabPagerState.currentPage
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    androidx.activity.compose.BackHandler(enabled = selected != 0 && !ui.showSearch && !shell.bottom.showBottomSearch) {
        ui.dynamicTabRequested = false
        ui.animateTab(scope, tabPagerState, 0)
    }
    // 首页根返回由 MainActivity 的 OnBackPressedCallback 统一处理（收到后台而不是 finish）；
    // 这里只保留更靠内的返回逻辑：搜索与底栏搜索。后注册者优先，所以它们会先消费。
    androidx.activity.compose.BackHandler(enabled = ui.showSearch) {
        shell.searchInput(bottomSearch = false).goBack()
    }
    androidx.activity.compose.BackHandler(enabled = shell.bottom.showBottomSearch) {
        shell.searchInput(bottomSearch = true).goBack()
    }

    // 当前页面标识：用于页面过渡动画 + 返回键状态复位
    val pageKey = if (ui.showSearch) "search" else "tab$selected"
    LaunchedEffect(pageKey) { TeakPageChrome.reset() }

}
