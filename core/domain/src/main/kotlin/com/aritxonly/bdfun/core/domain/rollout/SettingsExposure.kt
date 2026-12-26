package com.aritxonly.bdfun.core.domain.rollout

import com.aritxonly.bdfun.core.model.settings.Setting
import com.aritxonly.bdfun.core.model.settings.SettingValue
import com.aritxonly.bdfun.core.model.settings.SettingsCategory

data class SettingExposure(val visible: Boolean? = null, val options: Set<SettingValue>? = null)

data class SettingsExposure(val rules: Map<String, SettingExposure> = emptyMap()) {
    fun explicitlyVisible(prefName: String) = rules[prefName]?.visible == true

    fun project(setting: Setting): Setting? {
        val rule = rules[setting.prefName]
        if (rule?.visible == false || setting.cloudManaged && rule?.visible != true) return null
        val allowed = rule?.options ?: return setting
        if (setting.options.isEmpty()) return setting
        val options = setting.options.filter { it.value in allowed }
        val first = options.firstOrNull() ?: return null
        val default = setting.default.takeIf { value -> options.any { it.value == value } } ?: first.value
        return setting.copy(options = options, default = default)
    }

    fun project(categories: List<SettingsCategory>): List<SettingsCategory> = categories.mapNotNull { category ->
        val groups = category.groups.mapNotNull { group ->
            group.settings.mapNotNull(::project).takeIf { it.isNotEmpty() }?.let { group.copy(settings = it) }
        }
        groups.takeIf { it.isNotEmpty() }?.let { category.copy(groups = it) }
    }
}
