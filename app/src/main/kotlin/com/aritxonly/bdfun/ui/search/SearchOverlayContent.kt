package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.aritxonly.bdfun.data.SearchUser
import com.aritxonly.bdfun.feature.search.application.SearchHistoryEditStateHolder
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.data.VideoItem
import com.aritxonly.teakui.search.teakSearchForeground
import com.aritxonly.teakui.chrome.LocalTeakPageScrollState
import com.aritxonly.teakui.chrome.rememberTeakPageScrollState

internal data class SearchLandingEntry(val resetKey: Int = 0, val retainedSubmitted: String? = null)

@Composable
internal fun SearchOverlayContent(
    settings: SettingsBindings, submitted: String?, query: String, ui: SearchPresentationStateHolder,
    content: com.aritxonly.bdfun.feature.search.application.SearchUiState,
    onPickKeyword: (String) -> Unit, onOpenVideo: (VideoItem) -> Unit, onOpenUser: (SearchUser) -> Unit,
    onLoadMore: () -> Unit = {},
    onLoadMoreUsers: () -> Unit = {},
    landingEntry: SearchLandingEntry = SearchLandingEntry(),
    wideResultsBar: (@Composable (@Composable () -> Unit) -> Unit)? = null,
) {
    val resultStateHolder = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val retainedResult = submitted ?: landingEntry.retainedSubmitted
    var previousResult by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(retainedResult) {
        previousResult?.takeIf { it != retainedResult }?.let(resultStateHolder::removeState)
        previousResult = retainedResult
    }
    val rememberKeyword: (String) -> Unit = { word ->
        settings.addSearchHistory(word)
        ui.history = settings.searchHistory
    }
    val transition = LocalSearchEditTransition.current
    val showSuggestions = submitted == null || (transition?.running == true && !transition.editing)
    if (retainedResult != null) {
        resultStateHolder.SaveableStateProvider(retainedResult) {
            SearchResults(content, ui, onOpenVideo, onOpenUser, onLoadMore, onLoadMoreUsers, wideResultsBar)
        }
    }
    if (showSuggestions) {
        // 编辑态（长按记录进入）跟着搜索首页一起存活：切到结果页不落盘、退回首页仍在编辑中。
        // 但真删完了要能立刻看到，所以提交后同步刷新 ui.history。
        val historyEdit = remember { SearchHistoryEditStateHolder() }
        val editState by historyEdit.state.collectAsState()
        LaunchedEffect(editState.editing) {
            // 退出编辑态（保存/取消）时草稿作废，界面回到落盘的那份列表。
            if (!editState.editing) ui.history = settings.searchHistory
        }
        val editingResults = landingEntry.retainedSubmitted != null || transition?.running == true
        val foreground = if (editingResults && transition != null) {
            Modifier.teakSearchForeground({ transition.progress.value }, { transition.foregroundAlpha.value })
        } else Modifier
        Box(foreground) {
            val suggestionsScroll = rememberTeakPageScrollState()
            SearchLanding(
                history = if (settings.showSearchHistory) ui.history else emptyList(),
                hot = if (settings.showHotSearch) content.hotKeywords else emptyList(),
                // 搜索发现有自己的开关；热搜关掉不影响它。
                discovery = if (settings.showSearchDiscovery) content.discoveryKeywords else emptyList(),
                query = query,
                suggestions = if (settings.showSearchSuggestions) content.suggestions else emptyList(),
                onPickKeyword = { word ->
                    rememberKeyword(word)
                    onPickKeyword(word)
                },
                onClearHistory = {
                    settings.clearSearchHistory()
                    ui.history = emptyList()
                },
                resetKey = landingEntry.resetKey,
                style = SearchLandingStyle(suggestionsOnly = editingResults),
                // 编辑页与结果页同时挂载，两个列表不能同时写入顶栏的材质进度。
                pageScroll = if (editingResults) suggestionsScroll else LocalTeakPageScrollState.current,
                historyEdit = if (settings.showSearchHistory) HistoryEditSlots(
                    editing = editState.editing,
                    visible = editState.visible,
                    selected = editState.selected,
                    onBegin = { historyEdit.begin(ui.history) },
                    onToggle = historyEdit::toggle,
                    onDelete = {
                        // 先落盘再退出编辑态；commit 内部会提交已勾选的词并清空草稿。
                        historyEdit.deleteSelected()
                        historyEdit.commit { removed ->
                            settings.removeSearchHistory(removed)
                            ui.history = settings.searchHistory
                        }
                    },
                    onCancel = historyEdit::cancel,
                    onCommit = {
                        historyEdit.commit { removed ->
                            settings.removeSearchHistory(removed)
                            ui.history = settings.searchHistory
                        }
                    },
                ) else null,
            )
        }
    }
}
