package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.presentation.common.PageClickSpec
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.AppGraph
import com.aritxonly.bdfun.core.common.messageOr
import com.aritxonly.bdfun.core.domain.DynamicTabPolicy
import com.aritxonly.bdfun.core.model.feed.FeedItem
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * 动态页：和首页完全同一套结构——顶栏胶囊 + HorizontalPager。
 *
 * 每个分类拥有独立 [FeedState]（列表/滚动/分页/下拉互不影响），
 * 手指左右滑动与顶栏点选共用同一个 pager 状态，选中态写回 shell 供顶栏使用。
 *
 * 选中某个 UP 后进入「UP 模式」：顶部 pager 锁住，横向滑动改为切换上一个/下一个 UP，
 * 返回键、点顶部分段、点「全部动态」都会退出。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FeedScreen(
    loggedIn: Boolean, onNeedLogin: () -> Unit,
    onOpenVideo: (VideoItem) -> Unit, onOpenFeed: (FeedItem) -> Unit, refreshTick: Int = 0,
    initialTab: String = "all",
    tabClickTick: Int = 0,
    onTabChange: (String) -> Unit = {},
    onTabPositionChange: (Float) -> Unit = {},
    /** UP 页一镜到底进度：主壳顶部「全部/视频/番剧」分段要跟同一条时间线淡出。 */
    onUpProgress: (Float) -> Unit = {},
    sessionLoading: Boolean = false,
    visibleInShell: Boolean = true,
) {
    val settings = LocalSettingsBindings.current
    val tabs = remember(settings.dynamicFeedTabs, settings.dynamicFeedTabOrder) {
        DynamicTabPolicy.ordered(settings.dynamicFeedTabs, settings.dynamicFeedTabOrder)
    }
    if (tabs.isEmpty()) return
    val initialIndex = tabs.indexOfFirst { it.key == initialTab }.coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = initialIndex, pageCount = { tabs.size })
    // 横划途中 currentPage 会在半程切换；锁手势只由已落定的分类决定。
    val currentKey = tabs.getOrNull(pager.settledPage)?.key ?: tabs.first().key
    val upFocus = AppGraph.dynamicFeedStateFor(currentKey).filterMid != null
    FeedPagerSync(pager, tabs, initialTab, tabClickTick, loggedIn, onTabChange, onTabPositionChange)
    // 相邻分类只预取数据，不启动自动播放、回顶或刷新动画。
    LaunchedEffect(pager, tabs, visibleInShell, loggedIn, upFocus) {
        if (!visibleInShell || !loggedIn || upFocus) return@LaunchedEffect
        snapshotFlow { pager.settledPage }.collectLatest { index ->
            kotlinx.coroutines.delay(180)
            for (neighbor in listOf(index + 1, index - 1)) {
                val tab = tabs.getOrNull(neighbor) ?: continue
                AppGraph.dynamicFeedStateFor(tab.key).ensureLoaded(true)
            }
        }
    }
    HorizontalPager(
        state = pager,
        modifier = Modifier.fillMaxSize(),
        beyondViewportPageCount = 1,
        // UP 模式下横向滑动归头像栏（切上一个/下一个 UP），不再切顶部分类。
        userScrollEnabled = !upFocus,
        overscrollEffect = null,
    ) { page ->
        val tab = tabs.getOrNull(page) ?: return@HorizontalPager
        androidx.compose.runtime.key(tab.key) {
            FeedTabPage(
                tabKey = tab.key,
                state = AppGraph.dynamicFeedStateFor(tab.key),
                loggedIn = loggedIn,
                sessionLoading = sessionLoading,
                onNeedLogin = onNeedLogin,
                onOpenVideo = onOpenVideo,
                onOpenFeed = onOpenFeed,
                refreshTick = refreshTick,
                onUpProgress = onUpProgress,
                active = visibleInShell && pager.settledPage == page,
            )
        }
    }
}

/** pager 与顶栏、shell 之间的双向同步；单独拆出来避免主函数超过尺寸门槛。 */
@Composable
private fun FeedPagerSync(
    pager: PagerState,
    tabs: List<com.aritxonly.bdfun.core.domain.DynamicFeedTab>,
    initialTab: String,
    tabClickTick: Int,
    loggedIn: Boolean,
    onTabChange: (String) -> Unit,
    onPositionChange: (Float) -> Unit,
) {
    // 顶栏点选：只改 shell 状态，这里统一负责动画过去。
    var programmatic by remember { mutableStateOf(false) }
    val latestTabs by rememberUpdatedState(tabs)
    LaunchedEffect(initialTab, tabs) {
        val target = latestTabs.indexOfFirst { it.key == initialTab }.coerceAtLeast(0)
        // 换分段前先退出上一段的 UP 模式，回来时是干净的列表。
        val leaving = latestTabs.getOrNull(pager.currentPage)?.key
        if (leaving != null && leaving != initialTab) {
            AppGraph.dynamicFeedStateFor(leaving).exitUpFocus(leaving, loggedIn)
        }
        // 切顶部分类时菜单挂在主壳上，不会跟着列表离开，先收掉。
        leaving?.let { AppGraph.dynamicFeedStateFor(it).dismissMenu() }
        // 落页写回 shell 后，用户可能已开始下一次横划；目标已落在该页时
        // 不因拖动偏移再启动动画，避免打断新的手势。
        if (pager.settledPage != target ||
            (!pager.isScrollInProgress && pager.currentPageOffsetFraction != 0f)) {
            programmatic = true
            try {
                pager.animateScrollToPage(
                    target,
                    animationSpec = PageClickSpec,
                )
            } finally {
                programmatic = false
            }
        }
    }
    // 点顶部分段（包括已经选中的那一段）= 退出 UP 模式。
    var lastTabClick by remember { mutableIntStateOf(tabClickTick) }
    LaunchedEffect(tabClickTick) {
        if (tabClickTick == lastTabClick) return@LaunchedEffect
        lastTabClick = tabClickTick
        val key = latestTabs.getOrNull(pager.currentPage)?.key ?: return@LaunchedEffect
        AppGraph.dynamicFeedStateFor(key).exitUpFocus(key, loggedIn)
    }
    // 手指划到哪一页，就把分类写回 shell（顶栏、回到顶部、刷新入口都读它）。
    val latestOnTabChange by rememberUpdatedState(onTabChange)
    LaunchedEffect(pager, tabs) {
        snapshotFlow { pager.settledPage }.collect { page ->
            val tab = latestTabs.getOrNull(page) ?: return@collect
            if (!programmatic) latestOnTabChange(tab.key)
        }
    }
    val latestOnPositionChange by rememberUpdatedState(onPositionChange)
    LaunchedEffect(pager, tabs) {
        snapshotFlow {
            (pager.currentPage + pager.currentPageOffsetFraction)
                .coerceIn(0f, latestTabs.lastIndex.toFloat())
        }.collect { latestOnPositionChange(it) }
    }
}

@Composable
private fun FeedTabPage(
    tabKey: String,
    state: FeedState, loggedIn: Boolean, onNeedLogin: () -> Unit,
    onOpenVideo: (VideoItem) -> Unit, onOpenFeed: (FeedItem) -> Unit, refreshTick: Int,
    onUpProgress: (Float) -> Unit,
    active: Boolean,
    sessionLoading: Boolean,
) {
    val scope = rememberFeedTaskScope(state)
    val context = LocalContext.current
    val emotes = LocalRichTextDependencies.current.emotes
    LaunchedEffect(Unit) { emotes.ensure() }
    val showRefresh = remember(state) { mutableStateOf(false) }
    FeedRefreshEffect(state, loggedIn, refreshTick, active, showRefresh)
    val statusTop = rememberStatusBarTop()
    FeedPaginationEffects(state, loggedIn, active)
    // 省略号/长按共用一份页面级菜单锚点；宿主挂在主壳采样树外的 MainFeedChrome。
    val menuUi = remember(state) { FeedCardMenuUi() }
    val actions = rememberFeedActions(
        state, scope, context, loggedIn, menuUi, onOpenVideo, onOpenFeed,
    )
    val media = rememberFeedMedia(state, active && loggedIn)
    val up = rememberFeedUpTransition(state, tabKey, loggedIn, scope, onUpProgress)
    Box(Modifier.fillMaxSize()) {
        FeedCardMenuAnchorHost(menuUi)
        if (!loggedIn && !sessionLoading) {
            EmptyHint(
                title = "动态",
                subtitle = "登录后可查看关注 UP 主的动态",
                action = "登录",
                onAction = onNeedLogin,
            )
        } else if (loggedIn) {
            // 底层列表 + UP 页两层的转场（退让 / 上移 / 淡入）都在 FeedUpTransition.kt。
            LivePulseHost(active) {
                FeedUpLayers(state, statusTop, actions, media, up, loggedIn, showRefresh)
            }
            FeedIndicators(state, statusTop)
        }
        FeedReportHost(state, scope, context)
    }
}

/** 长按锚点先组合一帧，再让形变面板从手指位置展开（和首页同一时序）。 */
@Composable
private fun FeedCardMenuAnchorHost(menuUi: FeedCardMenuUi) {
    if (menuUi.point != androidx.compose.ui.geometry.Offset.Zero) {
        com.aritxonly.teakui.navigation.TeakMorphPointAnchor(
            menuUi.pointMenu,
            menuUi.point,
        )
    }
    LaunchedEffect(menuUi.pendingOpen) {
        if (menuUi.pendingOpen) {
            withFrameNanos { }
            withFrameNanos { }
            menuUi.pointMenu.openWithAnchorCopy(false)
            menuUi.pendingOpen = false
        }
    }
}

/** 举报弹窗：菜单收起后仍由页面持有目标，独立于菜单宿主。 */
@Composable
private fun FeedReportHost(state: FeedState, scope: CoroutineScope, context: android.content.Context) {
    val item = state.reportItem ?: return
    DynamicReportDialog(
        item = item,
        onDismiss = { state.reportItem = null },
        onSubmit = { reason ->
            scope.launch {
                when (val result = state.reportDynamic(item, reason)) {
                    is com.aritxonly.bdfun.core.common.Outcome.Success ->
                        context.showToast("举报已提交")
                    is com.aritxonly.bdfun.core.common.Outcome.Failure ->
                        context.showToast(result.error.messageOr("举报失败"))
                    null -> Unit
                }
                state.reportItem = null
            }
        },
    )
}
