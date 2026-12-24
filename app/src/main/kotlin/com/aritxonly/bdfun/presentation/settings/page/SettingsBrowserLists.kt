package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.theme.TeakUiStyle

import androidx.compose.foundation.background
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.model.settings.*
import com.aritxonly.bdfun.feature.settings.application.*
import com.aritxonly.teakui.chrome.*
import com.aritxonly.teakui.teakPinnedTitleBarHeight
import top.yukonga.miuix.kmp.basic.Text
import com.aritxonly.teakui.settings.TeakSettingsGroupCard
import com.aritxonly.teakui.settings.TeakNavigationPreference
import com.aritxonly.teakui.settings.TeakSettingsSwitchRow
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal data class SettingsBrowserSession(
    val browser: SettingsBrowserStateHolder,
    val navigation: SettingsBrowserState,
    val selected: SettingsCategory?,
    val wide: Boolean,
    val categories: List<SettingsCategory>,
    val footers: List<SettingsCategory> = emptyList(),
    val seperation: List<SettingsSeperation> = emptyList(),
)

@Composable
internal fun SettingsCategoryList(session: SettingsBrowserSession, modifier: Modifier, runtime: SettingsPageRuntime) {
    val list = rememberLazyListState()
    val chrome = LocalTeakPageScrollState.current
    // 卡片自身在非经典样式下带12dp顶距，补足到16dp，避免叠成28dp。
    val cardGap = if (TeakUiStyle.isClassic) 16.dp else 4.dp
    if (!session.navigation.searching) TrackTeakPageScroll(list, chrome)
    LazyColumn(modifier, state = list, contentPadding = settingsListPadding()) {
        item { TeakLargeTitle("设置", pageState = chrome) }
        session.seperation.forEach { group ->
            val entries = group.entries.mapNotNull { entry ->
                session.categories.firstOrNull { it.route == entry.route }?.let { entry to it }
            }
            if (entries.isNotEmpty()) item(key = group.id) {
                if (group != session.seperation.first()) Spacer(Modifier.height(cardGap))
                TeakSettingsGroupCard {
                    entries.forEach { (entry, category) ->
                        item(category.route) {
                            val selected = session.wide && session.selected?.route == category.route
                            TeakNavigationPreference(title = category.name, selected = selected, startAction = { SettingsCategoryIcon(entry) },
                                onClick = { session.browser.open(category.route) })
                        }
                        if (entry.route == "settings/about") {
                            item("donation") {
                                TeakNavigationPreference(title = "捐赠",
                                    startAction = { SettingsCategoryIcon(iconName = "BankCards", color = "#FF6A3D") },
                                    onClick = { runtime.navigation.onAbout(SettingsDestination.Donation) })
                            }
                        }
                    }
                }
            }
        }
        session.footers.forEach { footer ->
            item(key = footer.route) {
                Spacer(Modifier.height(cardGap))
                TeakSettingsGroupCard {
                    footer.groups.flatMap { it.settings }.forEach { setting ->
                        item(setting.prefName) { IndexedActionComponent(setting, runtime) }
                    }
                }
            }
        }
        if (session.categories.isEmpty()) item { Text("暂无设置", Modifier.padding(24.dp)) }
        item(key = "settings-bounce-tail") { Spacer(Modifier.height(1.dp)) }
    }
}

@Composable
internal fun SettingsCategoryContent(session: SettingsBrowserSession, values: Map<String, SettingValue>,
    runtime: SettingsPageRuntime, controller: IndexedSettingsStateHolder, modifier: Modifier) {
    val category = session.selected ?: return
    val list = key(category.route) { rememberLazyListState() }
    if (category.layout != "about" && !session.navigation.searching) TrackTeakPageScroll(list)
    LaunchedEffect(category.route, session.navigation.highlight) {
        val key = session.navigation.highlight ?: return@LaunchedEffect
        val group = category.groups.indexOfFirst { g -> g.settings.any { it.prefName == key } }
        if (group >= 0) list.animateScrollToItem(group + 1)
    }
    if (category.layout == "about") {
        SettingsAboutContent(session, values, runtime, controller, modifier)
        return
    }
    LazyColumn(modifier, state = list, contentPadding = settingsListPadding()) {
        item { TeakLargeTitle(category.name) }
        items(category.groups) { group -> SettingsIndexedGroup(group, session, values, runtime, controller) }
        // 首页频道不再单开一页：在本分类里用一个小标题直接展开开关和顺序。
        if (category.route == "settings/feeds") {
            item(key = "home-channels-inline") { HomeChannelsSettingsSection(runtime.settings) }
            item(key = "dynamic-tabs-inline") { DynamicTabsSettingsSection(runtime.settings) }
        } else if (category.route == "settings/mine") {
            item(key = "mine-section-order") {
                MineSectionOrder(runtime, (values["sent_history_entry"] as? SettingValue.Flag)?.value ?: true)
            }
        }
    }
}

@Composable
private fun MineSectionOrder(runtime: SettingsPageRuntime, showSentHistory: Boolean) {
    val layout by runtime.mineLayout.state.collectAsState()
    val visible = layout.visibleSections(showSentHistory)
    TeakSettingsGroupCard(title = "板块顺序") {
        layout.order.forEachIndexed { index, section ->
            item("order-" + section.key) {
                val title = when (section) {
                    MineSection.Shortcuts -> "常用功能"
                    MineSection.History -> "历史记录"
                    MineSection.Favorites -> "我的收藏"
                    MineSection.WatchLater -> "稍后再看"
                    MineSection.Sent -> "我的评论与弹幕"
                }
                OrderRow(title, section in visible, index > 0, index < layout.order.lastIndex) {
                    runtime.mineLayout.move(section, it)
                }
            }
        }
    }
}

@Composable
internal fun SettingsSearchResults(session: SettingsBrowserSession, hits: List<SettingsSearchHit>, modifier: Modifier, runtime: SettingsPageRuntime) {
    val list = rememberLazyListState()
    if (session.navigation.searching) TrackTeakPageScroll(list)
    val query = session.navigation.query
    val background = MiuixTheme.colorScheme.surface
    // 搜索页没有标题：空态（还没输入 / 没搜到）直接放在屏幕中间，
    // 不再用「搜索设置」占一个大标题的位置，顶栏只留返回键。
    if (query.isBlank() || hits.isEmpty()) {
        Box(modifier.fillMaxSize().imePadding().background(background), contentAlignment = Alignment.Center) {
            Text(
                if (query.isBlank()) "搜索名称、说明或关键词" else "没有找到相关设置",
                Modifier.padding(horizontal = 24.dp),
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        return
    }
    val insets = settingsListPadding()
    LazyColumn(
        modifier.fillMaxSize().imePadding().background(background),
        state = list,
        // 没有大标题了，列表从顶栏下面开始；否则第一条结果会被返回键压住。
        contentPadding = PaddingValues(
            start = insets.calculateLeftPadding(LocalLayoutDirection.current),
            end = insets.calculateRightPadding(LocalLayoutDirection.current),
            top = insets.calculateTopPadding() + teakPinnedTitleBarHeight(TeakChromeDefaults.TopBarHeight) - TeakChromeDefaults.ContentTopPadding,
            bottom = insets.calculateBottomPadding(),
        ),
    ) {
        items(hits, key = { it.setting.prefName }) { hit ->
            TeakSettingsGroupCard {
                item(hit.setting.prefName) {
                    if (hit.category.layout == "root_footer") IndexedActionComponent(hit.setting, runtime)
                    else TeakNavigationPreference(title = hit.setting.title, summary = "${hit.category.name} · ${hit.group.title}",
                        onClick = { session.browser.open(hit.category.route, hit.setting.prefName) })
                }
            }
        }
    }
}

@Composable
internal fun settingsListPadding(): PaddingValues {
    val horizontal = TeakUiStyle.design.contentInset(TeakChromeDefaults.ContentHorizontalPadding)
    return PaddingValues(start = horizontal, end = horizontal,
        top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + TeakChromeDefaults.ContentTopPadding,
        bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 100.dp)
}

@Composable
internal fun SettingsIndexedGroup(group: SettingsGroup, session: SettingsBrowserSession, values: Map<String, SettingValue>,
    runtime: SettingsPageRuntime, controller: IndexedSettingsStateHolder, containerAlpha: Float = 1f, topSpacing: Dp = Dp.Unspecified) {
    if (group.settings.all { it.type == "app_identity" }) {
        group.settings.forEach { SettingsAboutAppHeader(it.title) { runtime.navigation.onAbout(SettingsDestination.Update) } }
        return
    }
    TeakSettingsGroupCard(group.title, containerAlpha = containerAlpha, topSpacing = topSpacing) {
        group.settings.forEach { setting ->
            val highlight = session.navigation.highlight == setting.prefName
            if (setting.type == "page_switches") {
                scrollTopPageEntries.forEachIndexed { index, (page, label) ->
                    item(setting.prefName to page) {
                        IndexedSettingHighlight(highlight, scrollTo = highlight && index == 0) {
                            TeakSettingsSwitchRow(label, checked = runtime.settings.isScrollTopPageEnabled(page),
                                onCheckedChange = { runtime.settings.setScrollTopPageEnabled(page, it) })
                        }
                    }
                }
            } else {
                item(setting.prefName) {
                    IndexedSettingHighlight(highlight) {
                        IndexedSettingComponent(setting, values[setting.prefName], runtime, controller)
                    }
                }
            }
        }
    }
}

@Composable
private fun IndexedSettingHighlight(highlight: Boolean, scrollTo: Boolean = highlight, content: @Composable () -> Unit) {
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(scrollTo) { if (scrollTo) { withFrameNanos { }; requester.bringIntoView() } }
    Column(Modifier.bringIntoViewRequester(requester).then(
        if (highlight) Modifier.background(MiuixTheme.colorScheme.primary.copy(alpha = .1f)) else Modifier)) {
        content()
    }
}
