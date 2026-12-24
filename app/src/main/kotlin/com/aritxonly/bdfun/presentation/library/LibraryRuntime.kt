package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.presentation.common.PageClickSpec
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.aritxonly.bdfun.core.model.library.FavoriteFolder
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.feature.library.application.*
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first

internal class LibraryRuntime(
    val data: LibraryStateHolder, val interaction: LibraryInteractionStateHolder,
    val pager: androidx.compose.foundation.pager.PagerState,
    val chrome: PageChromePresentationState, val presentation: LibraryPresentationStateHolder,
    val scope: kotlinx.coroutines.CoroutineScope, val context: android.content.Context,
    val dependencies: LibraryDependencies, val navigation: LibraryNavigation, val request: LibraryScreenRequest,
) {
    val currentMode get() = request.fixedMode ?: pager.currentPage
    suspend fun loadWatchLater() { data.loadWatchLater(); interaction.resetWatchLaterCount() }
    fun loadMore(mode: Int) {
        when(mode) {
            0 -> scope.launch { data.loadMoreFolders() }
            1 -> scope.launch { data.loadMoreHistory() }
            2 -> interaction.showMoreWatchLater(data.state.value.watchLater.size)
        }
    }
    fun selectMode(target: Int) {
        interaction.pageChanged()
        scope.launch {
            pager.animateScrollToPage(
                target,
                animationSpec = PageClickSpec,
            )
        }
    }
    fun selectFolder(index: Int) { interaction.selectFolder(); scope.launch { data.loadFolder(index) } }
    fun completeFavoritePlaylist(bvid: String, title: String) {
        val queue = dependencies.playbackQueue
        val generation = queue.generation()
        val revision = data.state.value.favorites.revision
        queue.setLoadingMore(generation, data.state.value.favorites.hasMore)
        val job = scope.launch {
            data.completeFavoritePlaylist(revision) { items ->
                if (!queue.replaceItems(generation, items)) false
                else {
                    dependencies.localCollection.set(bvid, items, title)
                    true
                }
            }
        }
        job.invokeOnCompletion { queue.setLoadingMore(generation, false) }
    }
    fun batchAction(key: String) {
        if (key == "all") {
            // 只全选已经加载出来的那一部分：以前这里会先把所有分页翻完再全选，
            // 历史/收藏几千条时会长时间卡住，删除还会把没看过的整页也一起清掉。
            interaction.batchAction("all", currentMode, data.state.value)
            return
        }
        val selected = interaction.batchAction(key, currentMode, data.state.value) ?: return
        val folderId = data.state.value.favorites.let { it.folders.getOrNull(it.index)?.id }
        scope.launch {
            val message = data.deleteSelected(selected.mode, selected.ids)
            message?.let { context.showToast(it) }
            val state = data.state.value
            val sameFolder = selected.mode != 0 || state.favorites.folders.getOrNull(state.favorites.index)?.id == folderId
            if (message != null && currentMode == selected.mode && sameFolder) {
                val remaining = when (selected.mode) {
                    0 -> state.favorites.videos.map { it.bvid }
                    1 -> state.history.entries.map { it.bvid }
                    else -> state.watchLater.map { it.bvid }
                }.toSet()
                interaction.restoreFailedSelection(selected.ids intersect remaining)
            }
            // 删除会改变当前收藏夹的数量，顶部的收藏夹栏要跟着更新。
            data.refreshFolderCounts()
        }
    }
    /** 长按/省略号：打开和首页同款的锚定下拉菜单。 */
    fun openSheet(video: VideoItem, anchor: androidx.compose.ui.geometry.Rect) {
        presentation.sheetAnchor = anchor
        presentation.sheetVideo = video
    }
    fun dismissSheet() { presentation.sheetVideo = null }
    /** 面板里的选项直接复用批量管理：只选中这一条再走原来的删除/移动/复制流程。 */
    fun sheetAction(kind: String, video: VideoItem) {
        presentation.sheetVideo = null
        interaction.selectOnly(video.bvid)
        batchAction(kind)
    }
    fun transfer(kind: Int, target: FavoriteFolder) {
        val selected = interaction.beginTransfer(kind) ?: return
        scope.launch {
            data.transferSelected(selected.moving, target, selected.ids)?.let { context.showToast(it) }
            // 移动/复制后来源和目标收藏夹的数量都会变，刷新顶部收藏夹栏。
            data.refreshFolderCounts()
        }
    }
}

@Composable
internal fun rememberLibraryRuntime(
    request: LibraryScreenRequest, navigation: LibraryNavigation, dependencies: LibraryDependencies,
): LibraryRuntime {
    val chrome = LocalPageChromeState.current
    val parent = rememberCoroutineScope()
    val data = remember(dependencies, request.owner, request.loggedIn, request.sessionRevision) { dependencies.createData() }
    val scope = remember(data) { kotlinx.coroutines.CoroutineScope(parent.coroutineContext +
        kotlinx.coroutines.SupervisorJob(parent.coroutineContext[kotlinx.coroutines.Job])) }
    val interaction = remember(data) {
        dependencies.createInteraction(scope, "library_${request.fixedMode ?: 0}")
    }
    DisposableEffect(data, interaction) { onDispose { data.close(); interaction.close(); scope.cancel() } }
    val presentation = remember(chrome) { LibraryPresentationStateHolder(chrome) }
    val count = if (request.fixedMode == null) MODES.size else 1
    val pager = rememberPagerState(pageCount = { count })
    return LibraryRuntime(data, interaction, pager, chrome, presentation, scope, LocalContext.current, dependencies, navigation, request)
}
