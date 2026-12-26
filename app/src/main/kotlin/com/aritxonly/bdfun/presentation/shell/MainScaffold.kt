package com.aritxonly.bdfun

import com.aritxonly.teakui.chrome.TeakRootLayerPage
import com.aritxonly.teakui.chrome.TeakPageSourceBox
import com.aritxonly.teakui.chrome.teakPageCapture

import com.aritxonly.teakui.chrome.TeakChromeDefaults
import com.aritxonly.teakui.chrome.isWideFoldTopBar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.aritxonly.bdfun.ui.ScrollTopButton
import com.aritxonly.bdfun.ui.showToast
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import com.aritxonly.teakui.search.teakSearchUnderlay
import com.aritxonly.teakui.navigation.TeakFloatingTabBarDefaults
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import top.yukonga.miuix.kmp.blur.layerBackdrop

@Composable
internal fun MainScaffold(settings: SettingsBindings, shell: MainShellState, dark: Boolean, background: Color) {
    MainDockScrollScope(settings, shell) { modifier ->
        MainScaffoldContent(settings, shell, dark, background, modifier)
    }
}

@Composable
private fun MainScaffoldContent(settings: SettingsBindings, shell: MainShellState, dark: Boolean, background: Color, modifier: Modifier) {
    val ui = shell.ui
    val homeFeed = shell.feeds.home
    val tabPagerState = shell.navigation.pager
    val backdrop = shell.backdrops.main
    val wideNavigation = shell.backdrops.wideNavigation
    val floatingBottomSpacing = if (isWideFoldTopBar()) 0.dp else 4.dp
    val musicPlayback by com.aritxonly.bdfun.account.MusicPlayback.state.collectAsState()
    TeakRootLayerPage(
        backdrop = backdrop,
        modifier = modifier
            .fillMaxSize()
            .background(background),
    ) {
        val underlay = Modifier.mainSearchUnderlay(shell)
        Box(Modifier.fillMaxSize()) {
            // 录制正文已经上移和模糊后的画面，顶栏和屏幕正文使用同一份变换。
            TeakPageSourceBox(
                modifier = Modifier
                    .fillMaxSize()
                    .teakPageCapture().layerBackdrop(backdrop)
                    .then(underlay),
            ) {
                // 底栏只由点击切换，横滑手势留给各页内部分段。
                // 分段只在 HyperOS 4 风格下可见；切回官方/经典时强制回到推荐，
                // 否则会停在一个没有入口可以离开的空页面上。
                MainTabPager(tabPagerState, homeFeed, shell.feeds.session, settings, ui.dynamicRefreshTick,
                    shell.chrome.mineList,
                    homePageScrollState = shell.chrome.home,
                    playlistPageScrollState = shell.chrome.live,
                    localPageScrollState = shell.chrome.popular,
                    // 三种界面风格都保留首页的推荐/直播/番剧分段。
                    homeSection = ui.homeSection,
                    homeInteractive = !ui.showSearch,
                    onHomeSectionChange = { ui.homeSection = it },
                    onHomeSectionPositionChange = { ui.homeSectionPosition.floatValue = it },
                    dynamic = DynamicTabPagerBindings(
                        tab = ui.dynamicTab,
                        clickTick = ui.dynamicTabClickTick,
                        onTabChange = { ui.dynamicTab = it },
                        onPositionChange = { ui.dynamicTabPosition.floatValue = it },
                    ),
                    onDynamicUpProgress = { ui.dynamicUpProgress.floatValue = it },
                    platformSwitchTick = ui.platformSwitchTick,
                )
            }

            Box(Modifier.fillMaxSize().then(underlay)) {
                ScrollTopButton(
                    settings,
                    bottomObstruction = if (ui.showSearch || shell.bottom.showBottomSearch) 0.dp else
                    TeakFloatingTabBarDefaults.CurrentHeight + when {
                        wideNavigation -> MainWideNavigationEdgePadding
                        settings.bottomBarRaise -> floatingBottomSpacing + TeakChromeDefaults.RaisedBottomBarExtra
                        else -> floatingBottomSpacing
                    },
                )

                MainSearchLayer(settings, shell)
            }
        }
        // 点顶栏回顶：常开。画在顶栏之前（下面），搜索框 / 分段 / 图标照常优先拿到点击。
        MainStatusBarScrollToTop(shell)
        // 两个顶栏都挂在采集层之外：底栏搜索的一镜到底会把内容整体上移并模糊，
        // 顶栏只跟着缩放和淡出，不应该再跟着上下位移一次，否则会双重运动。
        val bands = HomeGlassSources(settings, shell)
        HomeChromeSource(bands?.top) { MainPagerChrome(settings, shell) }

        Box(Modifier.fillMaxSize().graphicsLayer {
                val progress = shell.bottom.bottomTabBarProgress.value
                translationY = 96.dp.toPx() * progress
                scaleX = 1f - 0.4f * progress
                scaleY = scaleX
                alpha = 1f - progress
        }) {
            HomeChromeSource(bands?.bottom) { MainShellNavigation(settings, shell, dark) }
        }
        // 宽屏底栏贴底悬浮（没有额外的 navigationBars 内边距），迷你播放器按同一基线留出安全间距，
        // 避免与宽屏胶囊底栏、右下角搜索钮或唱片贴在一起。
        val miniPlayerBottom = if (wideNavigation) {
            TeakFloatingTabBarDefaults.Height + MainWideNavigationEdgePadding + 20.dp
        } else {
            TeakFloatingTabBarDefaults.Height + 12.dp
        }
        val miniPlayerHorizontal = if (wideNavigation) MainWideNavigationEdgePadding else 14.dp
        // 宽屏悬浮底栏（非经典贴边样式）把收起态播放器嵌进底栏与搜索键之间，不再额外浮在上方。
        val embedWideMiniPlayer = wideNavigation &&
            !com.aritxonly.teakui.theme.TeakUiStyle.current.layout.edgeNavigation
        val miniPlayerVisible = tabPagerState.settledPage == 0 && !ui.showSearch && !shell.bottom.showBottomSearch &&
            shell.ui.homeSection in 0..2 && musicPlayback.current != null
        AnimatedVisibility(
            visible = miniPlayerVisible && !embedWideMiniPlayer,
            modifier = Modifier.align(Alignment.BottomCenter)
                .then(if (wideNavigation) Modifier else Modifier.navigationBarsPadding())
                .padding(horizontal = miniPlayerHorizontal)
                .padding(bottom = miniPlayerBottom),
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            MusicMiniPlayer()
        }
        MainBottomSearchLayer(settings, shell)
        // 菜单独立于玻璃采样层，绘制在底栏之上。
        val menuContext = androidx.compose.ui.platform.LocalContext.current
        com.aritxonly.bdfun.feature.home.presentation.HomeVideoMorphHost(homeFeed, onOpenWeb = { com.aritxonly.bdfun.openInAppWebPage(menuContext, it) }) {
            menuContext.showToast(it)
        }
    }
}

@Composable
private fun Modifier.mainSearchUnderlay(shell: MainShellState): Modifier = teakSearchUnderlay(
    progress = { shell.bottom.bottomSearchProgress.value },
    alpha = { shell.bottom.bottomUnderlayAlpha.value },
    blurProgress = { shell.bottom.bottomBlurProgress.value },
)

@Composable
private fun androidx.compose.foundation.layout.BoxScope.MainPagerChrome(
    settings: SettingsBindings,
    shell: MainShellState,
) {
    val pager = shell.navigation.pager
    val pageFloat = remember(pager) {
        { (pager.position).coerceAtLeast(0f) }
    }
    MainHomeChrome(settings, shell, pageFloat)
    val minePageIndex = shell.navigation.destinations.indexOfFirst { it.key == "mine" }
    if (minePageIndex >= 0) MainMineChrome(shell, pageFloat, minePageIndex)
    // 动态页从主底栏移除后，不能继续在同一页码上绘制动态顶栏，
    // 否则它会盖住“我的”页的原生设置入口。
    if (shell.navigation.destinations.any { it.key == "dynamics" }) {
        MainFeedChrome(shell, pageFloat)
    }
}

/**
 * 点顶栏回顶：取当前可见页自己的滚动容器（搜索页用搜索列表的状态）。
 * 只铺状态栏 + 顶栏高度，并且画在顶栏按钮之前，点击优先级不变。
 */
@Composable
private fun MainStatusBarScrollToTop(shell: MainShellState) {
    val ui = shell.ui
    val page = shell.navigation.pager.currentPage
    // 动态页进入 UP 页后，原分类顶栏已经让位，肩膀以下就是头像行：
    // 回顶的点击区只能留在状态栏里，不然会把头像的点击吃掉。
    val upPage = page == 1 && AppGraph.dynamicFeedStateFor(ui.dynamicTab).filterMid != null
    com.aritxonly.teakui.chrome.TeakStatusBarScrollToTop(
        pageState = when {
            ui.showSearch -> shell.chrome.search
            page == 1 -> shell.chrome.dynamic
            page == 2 -> shell.chrome.mine
            // 首页每一段都有自己的列表：漏掉一段就会回落到首页的滚动状态，状态栏点了像没反应。
            ui.homeSection == 1 -> shell.chrome.live
            ui.homeSection == 2 -> shell.chrome.popular
            ui.homeSection == 3 -> shell.chrome.bangumi
            ui.homeSection == 4 -> shell.chrome.cinema
            else -> shell.chrome.home
        },
        belowStatusBar = if (upPage) 0.dp else TeakChromeDefaults.TopBarHeight,
    )
}
