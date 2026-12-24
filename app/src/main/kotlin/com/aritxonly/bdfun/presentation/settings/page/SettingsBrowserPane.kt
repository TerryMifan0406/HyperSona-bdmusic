package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.chrome.TeakRootLayerPage
import com.aritxonly.teakui.chrome.TeakPageSourceBox
import com.aritxonly.teakui.chrome.teakPageCapture

import android.content.res.Configuration
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.model.settings.SettingValue
import com.aritxonly.bdfun.feature.settings.application.*
import com.aritxonly.teakui.chrome.TeakLargeTitleSearchUnderlay
import com.aritxonly.teakui.chrome.TeakRootBar
import com.aritxonly.teakui.chrome.TeakRootBarSlots
import com.aritxonly.teakui.chrome.TeakRootOverlays
import com.aritxonly.teakui.chrome.TeakRootPage
import com.aritxonly.teakui.chrome.TeakRootTransition
import com.aritxonly.teakui.chrome.centeredListWidth
import com.aritxonly.teakui.chrome.rememberTeakPageScrollState
import com.aritxonly.teakui.interaction.blockTouches
import com.aritxonly.teakui.material.LocalTeakBackdrop
import com.aritxonly.teakui.search.TeakSearchTransitionDefaults
import com.aritxonly.teakui.search.teakSearchUnderlay
import com.aritxonly.teakui.TeakOverlayHost
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal enum class SettingsPane { Single, Categories, Details }

@Composable
internal fun SettingsBrowserPane(session: SettingsBrowserSession, values: Map<String, SettingValue>,
    runtime: SettingsPageRuntime, controller: IndexedSettingsStateHolder, pane: SettingsPane, modifier: Modifier) {
    BoxWithConstraints(modifier.clipToBounds()) {
        val parent = LocalWindowInfo.current
        val size = IntSize(constraints.maxWidth, constraints.maxHeight)
        val window = remember(parent, size) { object : WindowInfo by parent { override val containerSize = size } }
        val original = LocalConfiguration.current
        val configuration = remember(original, maxWidth, maxHeight) {
            Configuration(original).apply {
                screenWidthDp = maxWidth.value.toInt()
                screenHeightDp = maxHeight.value.toInt()
                smallestScreenWidthDp = minOf(screenWidthDp, screenHeightDp)
                orientation = if (screenWidthDp > screenHeightDp) Configuration.ORIENTATION_LANDSCAPE else Configuration.ORIENTATION_PORTRAIT
            }
        }
        val searching = session.navigation.searching && (pane == SettingsPane.Single ||
            (session.navigation.searchRoute == null) == (pane == SettingsPane.Categories))
        val local = session.copy(navigation = session.navigation.copy(searching = searching))
        val search = rememberSettingsSearchMotion(searching, runtime.settings.animationsEnabled)
        val categories = pane == SettingsPane.Categories || pane == SettingsPane.Single && session.selected == null
        val detail = session.navigation.detail?.takeIf { pane != SettingsPane.Categories }?.let { SettingsDestination.valueOf(it) }
        val title = if (detail != null) settingsDetailTitle(detail) else if (categories) "设置" else session.selected?.name ?: "设置"
        val dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
        val back = {
            if (pane == SettingsPane.Categories) {
                if (searching) session.browser.closeSearch() else runtime.navigation.onBack()
            } else if (detail == SettingsDestination.Update && dispatcher != null) {
                dispatcher.onBackPressed()
            } else if (!session.browser.back()) runtime.navigation.onBack()
        }
        CompositionLocalProvider(LocalWindowInfo provides window, LocalConfiguration provides configuration,
            com.aritxonly.teakui.chrome.LocalWideFoldTopBarOverride provides if (session.wide) true else null) {
            val navigation = runtime.navigation
            val embedded = SettingsNavigation(navigation.onBack, session.browser::requestLogout, { destination ->
                if (destination in settingsEmbeddedDestinations) session.browser.openDetail(destination.name)
                else navigation.onAbout(destination)
            }, navigation.onDeveloper, navigation.onNotify)
            val localRuntime = SettingsPageRuntime(runtime.settings, runtime.cdn, runtime.cdnState, embedded, runtime.scope,
                runtime.onPickWallpaper, runtime.mineLayout, runtime.extensions)
            SettingsPaneScaffold(runtime, pane, title, back, detail != null,
                fullWidth = session.selected?.layout == "about",
                search = if (!session.wide && detail == null && !categories && !searching && session.selected != null) ({ session.browser.search(session.selected.route) }) else null,
                // 搜索页不出现唱片；设置一级页的唱片与动态详情同一位置（右下、抬到搜索框上方）。
                disc = ActivityDiscOptions(
                    showBackgroundDisc = !searching,
                    discLift = if (categories) BackgroundDiscDockLift else 0.dp,
                    discEndPadding = if (categories) 0.dp else null,
                ),
                // 搜索的退让由 SettingsPaneBody 只作用在列表上（底部搜索框和结果面板都得留在原地），
                // 外壳这里只接标题交叉淡出；把 progress 也交给外壳会把整页内容一起抬走。
                motion = search,
            ) {
                if (detail != null) {
                    // 宽屏右栏可能远宽于 680dp；详情页仍按阅读宽度居中，和独立 Activity 保持一致。
                    Box(Modifier.fillMaxSize().centeredListWidth(maxWidth = 680.dp)) {
                        SettingsDetailContent(detail, back)
                    }
                } else SettingsPaneBody(local, values, localRuntime, controller, categories, search)
                if (categories) SettingsLogoutDialog(session.browser, runtime.navigation.onLogout)
            }
        }
    }
}

/** 设置页搜索的一条时间线：列表、吸顶大标题和顶栏 chrome 共用。 */
private class SettingsSearchMotion(
    val progress: State<Float>,
    val alpha: State<Float>,
    val searching: Boolean,
) {
    val hasSearchTitle by derivedStateOf { searching || alpha.value > 0.001f }
    val titleProgress by derivedStateOf {
        if (!searching) progress.value else if (progress.value >= 0.999f) 1f else 0f
    }
}

@Composable
private fun rememberSettingsSearchMotion(searching: Boolean, animationsEnabled: Boolean): SettingsSearchMotion {
    val progress = animateFloatAsState(if (searching) 1f else 0f,
        if (animationsEnabled) TeakSearchTransitionDefaults.spec() else tween(0),
        label = "settingsSearchMotion")
    val alpha = animateFloatAsState(if (searching) 0f else 1f,
        tween(if (animationsEnabled) TeakSearchTransitionDefaults.UnderlayAlphaMs else 0),
        label = "settingsSearchAlpha")
    return remember(progress, alpha, searching) { SettingsSearchMotion(progress, alpha, searching) }
}

@Composable
private fun SettingsPaneScaffold(runtime: SettingsPageRuntime, pane: SettingsPane, title: String,
    back: () -> Unit, detail: Boolean, fullWidth: Boolean, search: (() -> Unit)?,
    disc: ActivityDiscOptions, motion: SettingsSearchMotion,
    content: @Composable () -> Unit) {
    val searchTitle = if (motion.hasSearchTitle) "" else null
    val searchTitleProgress = motion.titleProgress
    if (pane == SettingsPane.Single) {
        TeakActivityScaffold(runtime.settings, back,
            options = ActivityPageOptions(title = title, limitContentWidth = !fullWidth,
                underlay = PageUnderlayOptions(
                    searchTitle = searchTitle,
                    searchTitleProgress = searchTitleProgress,
                )),
            disc = disc,
            slots = ActivityPageSlots(topBarActions = { if (search != null) SettingsCategorySearchButton(search) }), content = content)
    } else PageChromeScope {
        // 两栏共用主题，但外壳、滚动、弹层和玻璃采样各自持有，不能再套整页内容宽度限制。
        TeakRootPage(
            bar = TeakRootBar(title, back, showBack = pane == SettingsPane.Categories || detail,
                slots = TeakRootBarSlots(actions = { if (search != null) SettingsCategorySearchButton(search) })),
            transition = TeakRootTransition(searchTitle = searchTitle, searchTitleProgress = searchTitleProgress),
            overlays = TeakRootOverlays(content = { ScrollTopButton(runtime.settings) }),
            limitContentWidth = false, pageState = rememberTeakPageScrollState(),
            backgroundColor = MiuixTheme.colorScheme.surface,
            contentModifier = Modifier.background(MiuixTheme.colorScheme.surface).smartRefresh(runtime.settings.smartRefresh),
            content = content,
        )
    }
}

@Composable
private fun SettingsPaneBody(session: SettingsBrowserSession, values: Map<String, SettingValue>, runtime: SettingsPageRuntime,
    controller: IndexedSettingsStateHolder, categories: Boolean, motion: SettingsSearchMotion) {
    val background = MiuixTheme.colorScheme.surface
    val backdrop = rememberLayerBackdrop { drawRect(background); drawContent() }
    CompositionLocalProvider(LocalTeakBackdrop provides backdrop) {
        TeakOverlayHost(Color.Transparent) {
            TeakRootLayerPage(Modifier.fillMaxSize().background(background), backdrop = backdrop) {
                TeakPageSourceBox(Modifier.fillMaxSize().teakPageCapture().layerBackdrop(backdrop)) {
                    Box(Modifier.fillMaxSize().settingsUnderlay(session.navigation.searching, motion)) {
                        if (categories) SettingsCategoryList(session, Modifier.fillMaxSize(), runtime)
                        else SettingsCategoryContent(session, values, runtime, controller, Modifier.fillMaxSize())
                    }
                    AnimatedContent(targetState = session.navigation.takeIf { it.searching },
                        modifier = Modifier.fillMaxSize(), contentKey = { it != null },
                        transitionSpec = {
                            val enter = if (runtime.settings.animationsEnabled) fadeIn(tween(200, delayMillis = 50)) +
                                slideInVertically(androidx.compose.animation.core.spring(
                                    dampingRatio = TeakSearchTransitionDefaults.SpringDampingRatio,
                                    stiffness = TeakSearchTransitionDefaults.SpringStiffness)) { it / 12 } else EnterTransition.None
                            val exit = if (runtime.settings.animationsEnabled) fadeOut(tween(150)) else ExitTransition.None
                            (enter togetherWith exit).using(SizeTransform(clip = false))
                        }, label = "settingsSearchPanel") { snapshot ->
                        if (snapshot != null) {
                            val search = session.copy(navigation = snapshot.copy(searching = session.navigation.searching))
                            val entries = remember(session.categories, session.footers) { session.categories + session.footers }
                            val hits = remember(controller.index, entries, snapshot.query, snapshot.searchRoute) {
                                controller.index.search(snapshot.query, snapshot.searchRoute, entries)
                            }
                            SettingsSearchResults(search, hits, Modifier.fillMaxSize().blockTouches(!session.navigation.searching), runtime)
                        } else Box(Modifier.fillMaxSize())
                    }
                }
                if (categories || session.navigation.searching) SettingsSearchDock(session)
            }
        }
    }
}

@Composable
private fun Modifier.settingsUnderlay(hidden: Boolean, motion: SettingsSearchMotion): Modifier {
    // 底部搜索框和搜索面板都不在退让层里，吸顶大标题却画在页面顶栏前景：
    // 这里把同一份退让参数登记给页面外壳，标题才会和列表一起上移 / 淡出 / 模糊。
    RegisterSettingsTitleMotion(motion)
    return blockTouches(hidden).then(if (hidden) Modifier.clearAndSetSemantics { } else Modifier).teakSearchUnderlay({ motion.progress.value }, { motion.alpha.value })
}

@Composable
private fun RegisterSettingsTitleMotion(motion: SettingsSearchMotion) {
    TeakLargeTitleSearchUnderlay(motion.progress.value, motion.alpha.value, motion.progress.value)
}
