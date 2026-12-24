package com.aritxonly.bdfun.feature.settings.application

import com.aritxonly.bdfun.core.domain.SettingsIndex
import com.aritxonly.bdfun.core.domain.SettingsRepository
import com.aritxonly.bdfun.core.domain.rollout.SettingsExposure
import com.aritxonly.bdfun.core.model.settings.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

internal data class IndexedSettingsState(
    val values: Map<String, SettingValue> = emptyMap(),
    val query: String = "",
    val route: String? = null,
    val hits: List<SettingsSearchHit> = emptyList(),
    val exposure: SettingsExposure = SettingsExposure(),
)
internal sealed interface SettingUpdate {
    data object Updated : SettingUpdate
    data class Rejected(val reason: String) : SettingUpdate
}

internal class IndexedSettingsStateHolder(
    val index: SettingsIndex,
    repository: SettingsRepository,
    changes: StateFlow<SettingsUiState>,
    scope: CoroutineScope,
    val seperation: List<SettingsSeperation> = emptyList(),
    private val cloud: StateFlow<SettingsExposure>? = null,
) {
    private val bindings = indexedSettingBindings(repository)
    private val stored = index.settings.filterValues { it.storage == "settings" }
    private val mutable = MutableStateFlow(IndexedSettingsState())
    val state = mutable.asStateFlow()

    init {
        require(stored.keys.all { it in bindings }) { "索引包含未注册的存储键" }
        refresh()
        scope.launch { changes.collect { refresh() } }
        if (cloud != null) scope.launch { cloud.collect { refresh() } }
    }

    fun search(query: String, route: String? = null) {
        mutable.update { snapshot ->
            snapshot.copy(query = query, route = route, hits = search(query, route, snapshot.exposure))
        }
    }

    fun update(prefName: String, value: SettingValue): SettingUpdate {
        val setting = index.settings[prefName] ?: return SettingUpdate.Rejected("未知设置")
        val available = exposure().project(setting) ?: return SettingUpdate.Rejected("该设置当前不可用")
        if (setting.storage != "settings") return SettingUpdate.Rejected("该组件由独立宿主处理")
        if (!index.accepts(available, value)) return SettingUpdate.Rejected("值与设置类型或选项不匹配")
        bindings.getValue(prefName).write(value)
        refresh()
        return SettingUpdate.Updated
    }

    fun reset(prefName: String): SettingUpdate {
        val setting = index.settings[prefName] ?: return SettingUpdate.Rejected("未知设置")
        val available = exposure().project(setting) ?: return SettingUpdate.Rejected("该设置当前不可用")
        return update(prefName, available.default)
    }

    private fun refresh() {
        val snapshot = stored.keys.associateWith { bindings.getValue(it).read() }
        val exposure = exposure()
        mutable.update { it.copy(values = snapshot, exposure = exposure, hits = search(it.query, it.route, exposure)) }
    }

    private fun exposure() = cloud?.value ?: SettingsExposure()

    private fun search(query: String, route: String?, exposure: SettingsExposure) =
        if (query.isBlank()) emptyList() else index.search(
            query,
            route,
            exposure.project(index.categories.filterNot { it.route == "settings/about" }),
        )
}
