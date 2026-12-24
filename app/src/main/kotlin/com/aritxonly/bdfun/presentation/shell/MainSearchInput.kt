package com.aritxonly.bdfun

import kotlinx.coroutines.launch

/** 入口只提供会话输入；搜索栏和正文始终由相同组件绘制。 */
internal data class MainSearchInput(
    val active: Boolean, val query: String, val submitted: String?, val reveal: Float, val hadResults: Boolean,
    val returnTarget: Pair<String, String>?, val returnToResults: (Boolean) -> Unit, val setReturnTarget: (Pair<String, String>?) -> Unit,
    val changeQuery: (String) -> Unit, val changeSubmitted: (String?) -> Unit, private val close: () -> Unit,
) {
    fun goBack() {
        if (submitted != null) {
            returnToResults(false)
            changeQuery("")
            changeSubmitted(null)
        } else if (returnTarget != null) {
            returnToResults(true)
            changeQuery(returnTarget.first)
            changeSubmitted(returnTarget.second)
        } else {
            close()
        }
    }
}
internal fun MainShellState.searchInput(bottomSearch: Boolean): MainSearchInput = if (bottomSearch) {
    MainSearchInput(bottom.showBottomSearch, bottom.bottomQuery, bottom.bottomSubmitted, 1f, bottom.searchHadResults, bottom.searchReturnTarget,
        { animate -> bottom.searchEditTransition.move(navigation.scope, false, animate && com.aritxonly.teakui.chrome.TeakMotion.enabled) },
        { bottom.searchReturnTarget = it },
        { bottom.bottomQuery = it }, { if (it != null && bottom.searchEditTransition.editing) bottom.searchEditTransition.move(navigation.scope, false, false); bottom.bottomSubmitted = it; if (it != null) { bottom.searchHadResults = true; bottom.searchReturnTarget = null; bottom.searchFocusRequested = false } }, { bottom.close() })
} else {
    MainSearchInput(ui.showSearch, ui.searchQuery, ui.searchSubmitted, searchReveal, ui.searchHadResults, ui.searchReturnTarget,
        { animate -> ui.searchEditTransition.move(navigation.scope, false, animate && com.aritxonly.teakui.chrome.TeakMotion.enabled) },
        { ui.searchReturnTarget = it },
        { ui.searchQuery = it }, { if (it != null && ui.searchEditTransition.editing) ui.searchEditTransition.move(navigation.scope, false, false); ui.searchSubmitted = it; if (it != null) { ui.searchHadResults = true; ui.searchReturnTarget = null; ui.searchFocusRequested = false } }, { ui.closeSearch() })
}

internal fun openSearchEditor(shell: MainShellState, bottomSearch: Boolean, input: MainSearchInput, animate: Boolean) {
    val transition = if (bottomSearch) shell.bottom.searchEditTransition else shell.ui.searchEditTransition
    val current = shell.searchInput(bottomSearch)
    if (!current.active || current.submitted != input.submitted || input.submitted == null) return
    input.setReturnTarget(input.query to input.submitted)
    transition.move(shell.navigation.scope, true, animate)
    if (bottomSearch) shell.bottom.searchFocusRequested = true else shell.ui.searchFocusRequested = true
    input.changeSubmitted(null)
}
