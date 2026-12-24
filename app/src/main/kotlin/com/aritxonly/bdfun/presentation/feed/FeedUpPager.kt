package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.presentation.common.PageClickSpec
import com.aritxonly.bdfun.ui.ReconcileVideoPager as ReconcilePager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.AppGraph
import com.aritxonly.bdfun.core.model.feed.FeedAuthor
import com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings
import com.aritxonly.teakui.chrome.TeakGrabberStripHeight
import com.aritxonly.teakui.TeakOverlayTopBarMaterial
import com.aritxonly.teakui.chrome.TeakRootLayerPage
import com.aritxonly.teakui.chrome.TeakPageSourceBox
import com.aritxonly.teakui.chrome.teakPageCapture
import com.aritxonly.teakui.chrome.teakProgressiveBarBlur
import com.aritxonly.teakui.interaction.blockTouches
import com.aritxonly.teakui.theme.TeakUiStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val FeedUpWideBreakpoint = 736

/** UP 页里「内容 + pager」的一组依赖，打包后悬浮页与两栏页都不用铺十几个参数。 */
private class FeedUpFeedContext(
    val state: FeedState,
    val navigation: FeedUpPagerHandle,
    val authors: List<FeedAuthor>,
    val actions: FeedActions,
    val media: FeedMedia,
    val liveMids: Set<Long>,
    val columns: StaggeredGridCells,
    val tabKey: String,
    val loggedIn: Boolean,
)

/** UP 页的网格配置：直播集合与列数在转场期间复用，不逐帧重算。 */
private class FeedUpGrid(val liveMids: Set<Long>, val columns: StaggeredGridCells)

private fun feedUpGrid(
    liveUsers: List<com.aritxonly.bdfun.core.model.feed.FeedLiveUser>,
    wide: Boolean,
): FeedUpGrid = FeedUpGrid(
    liveMids = liveUsers.mapTo(HashSet()) { it.mid },
    columns = if (wide) BoundedVideoStaggeredGridCells(FeedCardMinWidth.dp, FeedCardMaxWidth.dp)
    else StaggeredGridCells.Fixed(1),
)

/**
 * UP 模式的内容层：和空间页一样用真正的 [HorizontalPager] 翻页。
 *
 * 窄屏的头像行就是这一页的顶栏：悬浮在内容之上，背后是渐进模糊，卡片从下面穿过去。
 * 宽屏使用作者侧栏和 pager。
 * 相邻页保持组合（`beyondViewportPageCount = 1`）：滑到一半时下一 UP 的首屏
 * 已经就位。每个 UP 的首屏会预取到 [FeedState] 的预览缓存，真正停稳后才提交筛选。
 */
@Composable
internal fun FeedUpPagerLayout(
    state: FeedState,
    ring: FeedAvatarRingState,
    statusTop: Dp,
    /** 当前分类（all / video / pgc）：UP 页的卡片也要跟着分段过滤。 */
    tabKey: String,
    actions: FeedActions,
    media: FeedMedia,
    loggedIn: Boolean,
    /** 顶部下拉退出手势：和 Sheet 同一根拖拽条，跟手倒放一镜到底。 */
    pull: FeedUpPullController,
    onExitUp: () -> Unit,
    /**
     * 退场动画期间为 false：这一页还在淡出，但不能再改筛选 / 抢手势。
     * 否则 pager 停稳回调会把已经退出的 UP 又 filterTo 回来。
     */
    interactive: Boolean,
    entryMid: Long,
) {
    val configuration = LocalConfiguration.current
    val wide = configuration.screenWidthDp >= FeedUpWideBreakpoint
    val selfMid = AppGraph.session.value?.mid
    val authors = rememberFeedUpAuthors(state, selfMid, entryMid)
    val order = remember(selfMid, authors) { listOfNotNull(selfMid) + authors.map { it.mid } }
    val handle = rememberFeedUpPagerHandle(state, order, entryMid, interactive)
    val grid = remember(state.liveUsers, wide) { feedUpGrid(state.liveUsers, wide) }
    // 退场时整页还在淡出：吃掉点击，避免用户点到正在消失的头像/卡片。
    val rootModifier = Modifier.fillMaxSize().then(
        if (interactive) Modifier else Modifier.blockTouches(true),
    )
    if (wide) {
        val contentPadding = PaddingValues(
            start = TeakUiStyle.design.contentInset(8.dp),
            top = statusTop + 8.dp,
            end = TeakUiStyle.design.contentInset(8.dp),
            bottom = 100.dp,
        )
        Row(rootModifier) {
            FeedAuthorSidebar(
                state,
                modifier = Modifier.width(dynamicSidebarWidth(configuration.screenWidthDp.toFloat()).dp),
                topPadding = statusTop + 8.dp,
                bottomPadding = 100.dp,
                onSelectUp = handle.selectUp,
                onExitUp = onExitUp,
                upAuthors = authors,
            )
            UpPager(
                navigation = handle, state = state, actions = actions, media = media,
                liveMids = grid.liveMids, columns = grid.columns, contentPadding = contentPadding,
                tabKey = tabKey, loggedIn = loggedIn, modifier = Modifier.weight(1f),
            )
        }
    } else {
        FeedUpFloatingPage(
            ring = ring,
            feed = FeedUpFeedContext(
                state = state,
                navigation = handle,
                authors = authors,
                actions = actions,
                media = media,
                liveMids = grid.liveMids,
                columns = grid.columns,
                tabKey = tabKey,
                loggedIn = loggedIn,
            ),
            statusTop = statusTop,
            onExitUp = onExitUp,
            pull = pull,
            interactive = interactive,
            rootModifier = rootModifier,
        )
    }
}

/**
 * 窄屏 UP 页：全屏内容 + 悬浮头像顶栏。
 *
 * 顶栏背后是这一页自己的 backdrop 采样出的渐进模糊（和首页顶栏同一套材质参数），
 * 所以卡片会从模糊下面穿过去；顶栏高度用测量值决定列表的顶部留白，不写死。
 */
@Composable
private fun FeedUpFloatingPage(
    feed: FeedUpFeedContext,
    ring: FeedAvatarRingState,
    statusTop: Dp,
    onExitUp: () -> Unit,
    pull: FeedUpPullController,
    interactive: Boolean,
    rootModifier: Modifier,
) {
    val density = LocalDensity.current
    var barHeightPx by remember { mutableIntStateOf(0) }
    val barContentTop = with(density) { barHeightPx.toDp() } + 8.dp
    val atTop by rememberFeedUpAtTop(feed.state)
    val headerProgress = rememberFeedUpHeaderProgress(atTop, LocalSettingsBindings.current.animationsEnabled)
    val pageBackground = MiuixTheme.colorScheme.background
    val backdrop = rememberLayerBackdrop {
        drawRect(pageBackground)
        drawContent()
    }
    val materialVisible by remember(headerProgress) {
        androidx.compose.runtime.derivedStateOf { headerProgress.value > 0f }
    }
    TeakRootLayerPage(rootModifier, backdrop) {
        val capture = if (materialVisible) Modifier.layerBackdrop(backdrop) else Modifier
        TeakPageSourceBox(Modifier.fillMaxSize().teakPageCapture().then(capture)) {
            UpPager(
                navigation = feed.navigation, state = feed.state, actions = feed.actions,
                media = feed.media, liveMids = feed.liveMids, columns = feed.columns,
                contentPadding = PaddingValues(
                    start = TeakUiStyle.design.contentInset(8.dp),
                    // 拖拽条固定在顶栏下沿，占一行高度，列表内容从它下面开始。
                    top = barContentTop + TeakGrabberStripHeight,
                    end = TeakUiStyle.design.contentInset(8.dp),
                    bottom = 100.dp,
                ),
                tabKey = feed.tabKey, loggedIn = feed.loggedIn,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            Modifier.fillMaxWidth().align(Alignment.TopCenter).onSizeChanged { barHeightPx = it.height },
        ) {
            CompositionLocalProvider(LocalFeedAvatarScrollProgress provides headerProgress) {
                TeakOverlayTopBarMaterial(scrollProgress = headerProgress.value, fallback = {
                    if (materialVisible) {
                        Box(Modifier.matchParentSize().teakProgressiveBarBlur(
                            backdropOverride = backdrop, materialProgress = headerProgress,
                        ))
                    }
                }) {
                    FeedAvatarRow(
                        state = feed.state,
                        ring = ring,
                        selectedMid = feed.navigation.avatarMid,
                        onSelectUp = feed.navigation.selectUp,
                        upAuthors = feed.authors,
                        onExitUp = onExitUp,
                        includeLive = false,
                        modifier = Modifier.padding(
                            top = statusTop + 4.dp,
                            bottom = 4.dp,
                        ),
                        contentPadding = PaddingValues(
                            horizontal = TeakUiStyle.design.contentInset(8.dp) + 2.dp,
                            vertical = 6.dp,
                        ),
                        // 环进场直接套在当前 UP 上，之后切换（左右滑 / 点头像）才播环绕动画。
                        snapRingOnEnter = true,
                    )
                }
            }
        }
        // 拖拽条挂在顶栏下沿，属于这一页的固定顶栏而不是某个 UP 的列表：
        // 切换 UP 时它原地不动，也不会跟着旧页离开；整页退场时随一镜到底一起下移。
        if (interactive) {
            FeedUpExitGrabber(
                pull = pull,
                headerProgress = headerProgress,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = barContentTop)
                    .height(TeakGrabberStripHeight),
            )
        }
    }
}

private class FeedUpPagerHandle(
    val pager: PagerState,
    val order: List<Long>,
    val avatarMid: Long,
    val interactive: Boolean,
    val selectUp: (Long) -> Unit,
)

@Composable
private fun rememberFeedUpAuthors(state: FeedState, selfMid: Long?, entryMid: Long): List<FeedAuthor> {
    val entryAuthor = remember(entryMid) {
        state.authors.firstOrNull { it.mid == entryMid }
            ?: state.liveUsers.firstOrNull { it.mid == entryMid }?.let { FeedAuthor(it.mid, it.name, it.face) }
            ?: FeedAuthor(entryMid, "UP 主", "")
    }
    val incoming = remember(state.authors, selfMid, entryAuthor) {
        val authors = state.authors.filterNot { it.mid == selfMid }
        if (entryMid != selfMid && authors.none { it.mid == entryMid }) listOf(entryAuthor) + authors else authors
    }
    var roster by remember(state, selfMid, entryMid) { mutableStateOf(incoming) }
    val updated = remember(roster, incoming) { mergeFeedUpAuthors(roster, incoming) }
    SideEffect { roster = updated }
    return updated
}

@Composable
private fun rememberFeedUpPagerHandle(
    state: FeedState,
    order: List<Long>,
    entryMid: Long,
    interactive: Boolean,
): FeedUpPagerHandle {
    val pager = rememberPagerState(initialPage = order.indexOf(entryMid)) { order.size }
    val scope = rememberCoroutineScope()
    var selectedMid by remember { mutableStateOf(entryMid) }
    var clickJob by remember { mutableStateOf<Job?>(null) }
    ReconcilePager(pager)
    LaunchedEffect(pager, interactive, order) {
        if (interactive) androidx.compose.runtime.snapshotFlow { pager.settledPage }.collect { page ->
            order.getOrNull(page)?.let { selectedMid = it }
        }
    }
    LaunchedEffect(selectedMid, interactive) {
        if (interactive && selectedMid != state.filterMid) {
            state.filterMid?.let { state.seedPreview(it, state.items) }
            state.selectUpPage(selectedMid)
        }
    }
    LaunchedEffect(interactive) {
        if (!interactive) {
            clickJob?.cancel()
            pager.scrollToPage(order.indexOf(selectedMid))
        }
    }
    val selectUp: (Long) -> Unit = { mid ->
        val index = order.indexOf(mid)
        if (interactive && index >= 0 && (!pager.isScrollInProgress || clickJob?.isActive == true)) {
            clickJob?.cancel()
            if (mid == selectedMid && pager.currentPage == index && pager.currentPageOffsetFraction == 0f) {
                scope.launch { state.selectUpPage(mid, refresh = true) }
            } else {
                clickJob = scope.launch {
                    pager.animateScrollToPage(index, animationSpec = PageClickSpec)
                }
            }
        }
    }
    // 头像环跟随拖动或点选的候选页；筛选仍在页面停稳后提交。
    val avatarMid = if (interactive && pager.isScrollInProgress) order.getOrNull(pager.targetPage) else null
    return FeedUpPagerHandle(pager, order, avatarMid ?: selectedMid, interactive, selectUp)
}

/** pager 本体：当前页用常驻列表状态，邻页用首屏预览 + 独立滚动状态。 */
@Composable
private fun UpPager(
    navigation: FeedUpPagerHandle,
    state: FeedState,
    actions: FeedActions,
    media: FeedMedia,
    liveMids: Set<Long>,
    columns: StaggeredGridCells,
    contentPadding: PaddingValues,
    tabKey: String,
    loggedIn: Boolean,
    modifier: Modifier,
) {
    val previewMedia = remember(media) { media.copy(autoPlay = false) }
    HorizontalPager(
        state = navigation.pager,
        key = { navigation.order[it] },
        modifier = modifier.fillMaxSize(),
        userScrollEnabled = navigation.interactive,
        beyondViewportPageCount = 1,
        overscrollEffect = null,
    ) { page ->
        val mid = navigation.order[page]
        val live = mid == state.filterMid
        val rawItems = if (live) state.items else state.previewItems(mid).orEmpty()
        // 分段是「视频」时这一页只留视频动态，是「番剧」时只留 PGC 卡片。
        val items = remember(tabKey, rawItems) { feedItemsForTab(tabKey, items = rawItems) }
        val gridState = if (live) {
            state.listState
        } else {
            remember(mid) { LazyStaggeredGridState() }
        }
        if (!live) {
            LaunchedEffect(mid, loggedIn) { state.prefetchUp(mid, loggedIn) }
        }
        val loading = live && state.loading
        Box(Modifier.fillMaxSize()) {
            FeedCardsGrid(
                state = state,
                items = items,
                actions = actions,
                media = if (live) media else previewMedia,
                liveMids = liveMids,
                listState = gridState,
                columns = columns,
                contentPadding = contentPadding,
                modifier = Modifier.fillMaxSize(),
                showSkeleton = rawItems.isEmpty() && (loading || !live),
                showFooter = live,
            )
            val emptyText = tabEmptyText(tabKey)
            if (!loading && emptyText != null && items.isEmpty() && rawItems.isNotEmpty()) {
                androidx.compose.material3.Text(
                    text = emptyText,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = contentPadding.calculateTopPadding() + 32.dp),
                )
            }
        }
    }
}
