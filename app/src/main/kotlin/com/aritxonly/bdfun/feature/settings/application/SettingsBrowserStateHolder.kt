package com.aritxonly.bdfun.feature.settings.application

import com.aritxonly.bdfun.core.domain.SettingsIndex
import com.aritxonly.bdfun.core.model.settings.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal data class SettingsBrowserState(
    val route: String? = null,
    val searching: Boolean = false,
    val searchRoute: String? = null,
    val query: String = "",
    val highlight: String? = null,
    val detail: String? = null,
    val confirmLogout: Boolean = false,
)

/** 页面拥有自己的搜索和导航；旋转只改变布局，不另建一份选择状态。 */
internal class SettingsBrowserStateHolder(initial: SettingsBrowserState = SettingsBrowserState()) {
    private val mutable = MutableStateFlow(initial)
    val state = mutable.asStateFlow()

    fun open(route: String, prefName: String? = null) {
        mutable.update { it.copy(route = route, searching = false, searchRoute = null, query = "", highlight = prefName, detail = null) }
    }
    fun search(route: String? = null) {
        mutable.update { it.copy(searching = true, searchRoute = route, query = "", highlight = null) }
    }
    fun openDetail(destination: String) { mutable.update { it.copy(detail = destination, searching = false, searchRoute = null, query = "") } }
    fun requestLogout() { mutable.update { it.copy(confirmLogout = true) } }
    fun cancelLogout() { mutable.update { it.copy(confirmLogout = false) } }
    fun query(value: String) { mutable.update { it.copy(query = value) } }
    fun closeSearch() { mutable.update { it.copy(searching = false, query = "", searchRoute = null) } }
    fun clearHighlight(key: String) { mutable.update { if (it.highlight == key) it.copy(highlight = null) else it } }
    fun back(): Boolean = when {
        state.value.confirmLogout -> { cancelLogout(); true }
        state.value.searching -> { closeSearch(); true }
        state.value.detail != null -> { mutable.update { it.copy(detail = null) }; true }
        state.value.route != null -> { mutable.value = SettingsBrowserState(); true }
        else -> false
    }
}

internal fun settingsVisible(setting: Setting, values: Map<String, SettingValue>, loggedIn: Boolean, debug: Boolean, extensions: Set<String> = emptySet()): Boolean =
    when (val condition = setting.visibleWhen) {
        null -> true
        "logged_in" -> loggedIn
        "debug" -> debug
        else -> if (condition.startsWith("extension:")) condition.removePrefix("extension:") in extensions
        else com.aritxonly.bdfun.core.domain.SettingsVisibility.matches(condition, values)
    }

internal fun visibleSettingsIndex(
    index: SettingsIndex, values: Map<String, SettingValue>, loggedIn: Boolean, debug: Boolean,
    extensions: Set<String> = emptySet(),
    exposure: com.aritxonly.bdfun.core.domain.rollout.SettingsExposure = com.aritxonly.bdfun.core.domain.rollout.SettingsExposure(),
) = exposure.project(index.categories).filterNot { it.route == "settings/about" }.mapNotNull { category ->
        val groups = category.groups.mapNotNull { group ->
            group.settings.filter { settingsVisible(it, values, loggedIn, debug, extensions) }.takeIf { it.isNotEmpty() }
                ?.let { group.copy(settings = it) }
        }
        groups.takeIf { it.isNotEmpty() }?.let { category.copy(groups = it) }
    }

/** 旧倍速dropdown按0.01容差定位，不能因JSON接入改成浮点完全相等。 */
internal fun indexedOptionIndex(setting: Setting, value: SettingValue, fallback: Int = 0): Int = setting.options.indexOfFirst { option ->
    val candidate = option.value
    if (candidate is SettingValue.Decimal && value is SettingValue.Decimal) kotlin.math.abs(candidate.value - value.value) < .01f
    else candidate == value
}.let { if (it < 0) fallback else it }
