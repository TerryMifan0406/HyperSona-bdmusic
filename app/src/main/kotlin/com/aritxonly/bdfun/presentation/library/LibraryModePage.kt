package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.feature.library.application.*
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import com.aritxonly.teakui.chrome.TeakLargeTitle
import com.aritxonly.teakui.chrome.TrackTeakPageScroll
import com.aritxonly.teakui.motion.TeakParticleBurstLayer
import com.aritxonly.teakui.motion.TeakParticleBurstState
import com.aritxonly.teakui.motion.TeakParticleRemovalSync
import com.aritxonly.teakui.motion.rememberTeakParticleBurstState
import com.aritxonly.teakui.navigation.TeakPagerTabs
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun LibraryModePage(content: LibraryModeContent, layout: LibraryModeLayout, actions: LibraryModeActions) {
    val gridState = rememberLazyGridState()
    RegisterScrollTop(gridState, "library")
    if (layout.isActive) TrackTeakPageScroll(gridState)
    LibraryModeEffects(gridState, layout, actions)
    // 收藏/历史/稍后再看共用一份删除爆炸：删卡片时在卡片原位置炸一簇粒子，
    // 列表本身仍按原来的顺序瞬间重排（懒网格不重排就没有动画可言）。
    val particle = rememberTeakParticleBurstState()
    Box(modifier = Modifier.fillMaxSize()) {
        LibraryGrid(content, layout, actions, gridState, particle)
        TeakParticleBurstLayer(particle)
    }
}

@Composable
private fun LibraryGrid(content: LibraryModeContent, layout: LibraryModeLayout, actions: LibraryModeActions,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    particle: TeakParticleBurstState,
) {
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // 和热门页/搜索结果完全同一套：一列视频行，宽屏用有界网格；
        // 骨架、分页尾巴也直接复用那两份实现，不再单独维护一套卡片。
        val wide = maxWidth >= 600.dp
        LibraryGridBody(content, layout, actions, gridState, wide, statusBarTop, particle)
    }
}

/** 网格主体：标签状态、内容切换过渡和列表本身，拆出来是为了守住单函数行数门槛。 */
@Composable
private fun LibraryGridBody(
    content: LibraryModeContent, layout: LibraryModeLayout, actions: LibraryModeActions,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState, wide: Boolean,
    statusBarTop: androidx.compose.ui.unit.Dp,
    particle: TeakParticleBurstState,
) {
    var historyCategory by rememberSaveable { mutableStateOf(HistoryCategory.All) }
    LaunchedEffect(actions.owner, historyCategory) { if (layout.mode == 1) actions.onHistoryCategory(historyCategory) }
    // 收藏夹/历史分类切换的滑动方向：按标签索引差给出，内容从切换那一侧滑进来。
    var switchDirection by remember { mutableStateOf(1) }
    val switch = rememberContentSwitch(
        Triple(layout.mode, content.folderIndex, historyCategory), switchDirection,
    )
    val selectCategory: (HistoryCategory) -> Unit = { category ->
        if (category != historyCategory) {
            switchDirection = if (category.ordinal > historyCategory.ordinal) 1 else -1
            actions.onHistoryCategory(category)
            historyCategory = category
            gridState.requestScrollToItem(0)
        }
    }
    val selectFolder: (Int) -> Unit = { index ->
        if (index != content.folderIndex) {
            switchDirection = if (index > content.folderIndex) 1 else -1
            actions.onFolderSelect(index)
            gridState.requestScrollToItem(0)
        }
    }
    val rows = rememberLibraryRows(content, layout.mode, historyCategory)
    // 稍后再看进视频时用完整列表建队列，历史/收藏仍按当前可见结果。
    val queueRows = if (layout.mode == 2 && content.allWatchLater.isNotEmpty()) content.allWatchLater else rows
    // 只对「用户手动删除」炸：切页签/收藏夹/历史分类是整页换内容，generation 一变只重置基线。
    val rowKeys = remember(rows) { rows.map { it.bvid } }
    // 用重新布局前的可见项筛选，排除预载及此前滚出屏幕的旧锚点。
    val visibleRemovals = remember(layout.removal?.seq, layout.mode) {
        val removal = layout.removal
        if (removal == null || removal.seq == 0 || !layout.isActive) emptySet() else {
            val prefix = "library-${layout.mode}-"
            gridState.layoutInfo.visibleItemsInfo.mapNotNull { item ->
                val key = item.key as? String ?: return@mapNotNull null
                if (!key.startsWith(prefix)) return@mapNotNull null
                key.removePrefix(prefix).substringBeforeLast('#').takeIf { it in removal.keys }
            }.toSet()
        }
    }
    TeakParticleRemovalSync(
        state = particle,
        generation = Triple(layout.mode, content.folderIndex, historyCategory),
        keys = rowKeys,
        expectedRemovals = visibleRemovals,
    )
    androidx.compose.runtime.CompositionLocalProvider(LocalContentSwitch provides switch) {
        // 组合期取好：LazyGrid 的 scope 不是 @Composable，不能在里面读 CompositionLocal。
        val switchItem = Modifier.contentSwitchItem()
        LazyVerticalGrid(
            state = gridState,
            modifier = libraryTabSwipe(content, layout, historyCategory, selectCategory, selectFolder),
            columns = if (wide) BoundedVideoGridCells(280.dp, 420.dp) else GridCells.Fixed(1),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp,
                top = statusBarTop + TeakChromeDefaults.ContentTopPadding,
                bottom = if (content.batchMode) 92.dp else TeakChromeDefaults.ContentBottomPadding),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            libraryGridHeader(content, layout, actions, historyCategory, selectCategory, selectFolder)
            libraryModeGridItems(content, layout, actions, historyCategory, rows, queueRows, switchItem, particle)
        }
    }
}

@Composable
private fun rememberLibraryRows(content: LibraryModeContent, mode: Int, category: HistoryCategory) =
    remember(content.folderVideos, content.historyEntries, content.watchLaterEntries, mode, category) {
        when (mode) {
            0 -> content.folderVideos
            1 -> content.historyEntries
                .filter { category == HistoryCategory.All || it.historyCategory() == category }
                .map { it.toVideoItem() }
            else -> content.watchLaterEntries.map { it.toVideoItem() }
        }
    }

/** 空列表提示：放在内容区中间，而不是缩在左上角。 */
internal fun androidx.compose.foundation.lazy.grid.LazyGridScope.libraryEmptyItem(
    mode: Int, historyCategory: HistoryCategory,
) {
    item(key = "library-empty", span = { GridItemSpan(maxLineSpan) }) {
        androidx.compose.foundation.layout.Box(
            modifier = Modifier.fillMaxWidth().height(320.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = when {
                    mode == 0 -> "这个收藏夹还没有视频"
                    mode == 1 && historyCategory != HistoryCategory.All -> "该分类下暂无观看记录"
                    else -> "暂时没有内容"
                },
                color = MiuixTheme.colorScheme.onBackgroundVariant,
                fontSize = 13.sp,
            )
        }
    }
}

@Composable
internal fun LibraryModeEffects(
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState, layout: LibraryModeLayout, actions: LibraryModeActions,
) {
    if (layout.isActive) {
        LaunchedEffect(gridState, actions.owner) {
            snapshotFlow { gridState.layoutInfo.totalItemsCount to gridState.canScrollForward }.collect { (total, canScroll) ->
                if (total > 0 && !canScroll) actions.onLoadMore()
            }
        }
    }
    val ui = remember { LibraryGridPresentationStateHolder(layout.scrollTopTick) }
    LaunchedEffect(layout.scrollTopTick, layout.isActive) {
        if (!layout.isActive) { ui.seenScrollTop = layout.scrollTopTick; return@LaunchedEffect }
        if (layout.scrollTopTick == ui.seenScrollTop) return@LaunchedEffect
        ui.seenScrollTop = layout.scrollTopTick
        if (layout.scrollTopTick > 0) gridState.animateScrollToItem(0)
    }
}

internal fun androidx.compose.foundation.lazy.grid.LazyGridScope.libraryGridHeader(
    content: LibraryModeContent, layout: LibraryModeLayout, actions: LibraryModeActions,
    historyCategory: HistoryCategory = HistoryCategory.All,
    onHistoryCategory: (HistoryCategory) -> Unit = {},
    onFolderSelect: ((Int) -> Unit)? = null,
) {
    val title = layout.title; val mode = layout.mode; val showModeTabs = layout.showModeTabs
    val modeProgress = layout.modeProgress; val folders = content.folders; val foldersReady = content.foldersReady
    val folderIndex = content.folderIndex; val onSelectMode = actions.onSelectMode
    val selectFolder = onFolderSelect ?: actions.onFolderSelect
    item(key = "title", span = { GridItemSpan(maxLineSpan) }) {
        TeakLargeTitle(
            title = title,
            modifier = Modifier.padding(bottom = 10.dp),
        )
    }
    if (showModeTabs) {
        item(key = "modes", span = { GridItemSpan(maxLineSpan) }) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                TeakPagerTabs(
                    options = MODES,
                    selected = mode,
                    onSelect = onSelectMode,
                    itemWidth = 96.dp,
                    backdrop = null,
                    plain = true,
                    position = modeProgress,
                )
            }
        }
    }

    if (mode == 1) {
        item(key = "history-categories", span = { GridItemSpan(maxLineSpan) }) {
            LibraryHistoryCategoryBar(historyCategory, onHistoryCategory)
        }
    }

    if (mode == 0 && folders.isNotEmpty() && foldersReady) {
        item(key = "folders", span = { GridItemSpan(maxLineSpan) }) {
            // 首次加载完成后再出现；之后切换收藏夹、重载列表时保持原位，不重播动画。
            LibraryFolderBar(
                folders = folders,
                selectedIndex = folderIndex,
                onSelect = selectFolder,
            )
        }
    }


}

internal fun androidx.compose.foundation.lazy.grid.LazyGridScope.libraryGridFooter(
    content: LibraryModeContent, layout: LibraryModeLayout, actions: LibraryModeActions,
) {
    val mode = layout.mode; val canLoadMore = content.canLoadMore
    val folderVideos = content.folderVideos; val historyEntries = content.historyEntries; val watchLaterEntries = content.watchLaterEntries
    val error = content.error; val onLoadMore = actions.onLoadMore
    if (canLoadMore) {
        item(key = "load-more", span = { GridItemSpan(maxLineSpan) }) {
            // 滑到底时这个哨兵会被组合，随即请求下一页；用列表长度做 key，
            // 新数据到达后如果还没到底，会再次触发。
            val dataSize = if (mode == 0) folderVideos.size else if (mode == 1) {
                historyEntries.size
            } else {
                watchLaterEntries.size
            }
            LaunchedEffect(actions.owner, dataSize) {
                com.aritxonly.bdfun.data.LogCollector.record(
                    "HISTORY",
                    "bottom sentinel mode=$mode size=$dataSize canLoadMore=$canLoadMore",
                )
                onLoadMore()
            }
            Spacer(Modifier.height(1.dp))
        }
    }

    error?.let { message ->
        item(key = "error", span = { GridItemSpan(maxLineSpan) }) {
            Text(
                text = message,
                modifier = Modifier.padding(vertical = 20.dp),
                color = MiuixTheme.colorScheme.onBackgroundVariant,
                fontSize = 13.sp,
            )
        }
    }
}
