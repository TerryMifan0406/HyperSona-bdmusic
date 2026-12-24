package com.aritxonly.bdfun.ui

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import com.aritxonly.bdfun.BuildConfig
import com.aritxonly.bdfun.input.DismissOnBlank
import com.aritxonly.bdfun.feature.settings.application.*

@Composable
internal fun SettingsBrowser(controller: IndexedSettingsStateHolder, runtime: SettingsPageRuntime, loggedIn: Boolean, browser: SettingsBrowserStateHolder) {
    val navigation by browser.state.collectAsState()
    val settings by controller.state.collectAsState()
    val (categories, footers) = remember(controller.index, settings.values, settings.exposure, loggedIn, runtime.extensions.keys) {
        visibleSettingsIndex(controller.index, settings.values, loggedIn, BuildConfig.DEBUG, runtime.extensions.keys, settings.exposure)
            .partition { it.layout != "root_footer" }
    }
    val configuration = LocalConfiguration.current
    val wide = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE && configuration.screenWidthDp >= 600
    val selected = categories.firstOrNull { it.route == navigation.route } ?: categories.firstOrNull().takeIf { wide }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    BackHandler { if (!browser.back()) runtime.navigation.onBack() }
    LaunchedEffect(navigation.searching) { if (!navigation.searching) { focus.clearFocus(); keyboard?.hide() } }
    LaunchedEffect(navigation.highlight) {
        navigation.highlight?.let { kotlinx.coroutines.delay(1800); browser.clearHighlight(it) }
    }
    val session = SettingsBrowserSession(browser, navigation, selected, wide, categories, footers, controller.seperation)
    if (wide) SettingsSplitLayout(session, settings.values, runtime, controller)
    else SettingsPaneNavigation(session, settings.values, runtime, controller, SettingsPane.Single, Modifier.fillMaxSize())
    // 搜索是页面上的覆盖层；必须先消费返回，不能让NavDisplay启动二级页面的预测返回。
    BackHandler(enabled = navigation.searching || navigation.confirmLogout) { browser.back() }
    DismissOnBlank(navigation.searching && !navigation.confirmLogout) { browser.back() }
}

@Composable
internal fun rememberSettingsBrowser(): SettingsBrowserStateHolder {
    val saver = remember {
        Saver<SettingsBrowserStateHolder, List<String>>(save = {
            val s = it.state.value
            listOf(s.route.orEmpty(), s.searching.toString(), s.searchRoute.orEmpty(), s.query, s.detail.orEmpty(), s.confirmLogout.toString())
        }, restore = {
            SettingsBrowserStateHolder(SettingsBrowserState(it[0].ifEmpty { null }, it[1].toBoolean(),
                it[2].ifEmpty { null }, it[3], detail = it.getOrNull(4)?.takeIf { name -> name in setOf("Help", "Changelog", "Credits", "UserNotice", "Donation") },
                confirmLogout = it.getOrNull(5)?.toBoolean() ?: false))
        })
    }
    return rememberSaveable(saver = saver) { SettingsBrowserStateHolder() }
}
