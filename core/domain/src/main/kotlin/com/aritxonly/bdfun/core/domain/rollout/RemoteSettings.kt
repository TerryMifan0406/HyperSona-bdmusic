package com.aritxonly.bdfun.core.domain.rollout

import com.aritxonly.bdfun.core.model.settings.Setting
import com.aritxonly.bdfun.core.model.settings.SettingValue
import com.aritxonly.bdfun.core.model.settings.SettingsCategory

const val SETTINGS_ROLLOUT_BUCKETS = 100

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

data class SettingsRollout(
    val percent: Int,
    val minVersionCode: Int,
    val rules: Map<String, SettingExposure>,
) {
    init { require(percent in 0..100 && minVersionCode >= 0) }
}

data class RemoteSettingsConfig(
    val revision: Int,
    val rules: Map<String, SettingExposure>,
    val rollout: SettingsRollout? = null,
) {
    init { require(revision > 0) }

    fun exposure(bucket: Int, versionCode: Int): SettingsExposure {
        require(bucket in 0 until SETTINGS_ROLLOUT_BUCKETS)
        val active = rollout?.takeIf { bucket < it.percent && versionCode >= it.minVersionCode }
            ?: return SettingsExposure(rules)
        return SettingsExposure(rules + active.rules.mapValues { (key, override) ->
            val base = rules[key]
            SettingExposure(override.visible ?: base?.visible, override.options ?: base?.options)
        })
    }

    fun canReplace(previous: RemoteSettingsConfig?): Boolean =
        previous == null || revision > previous.revision || this == previous
}

data class RemoteSettingsDocument(val content: String, val config: RemoteSettingsConfig)
data class CachedRemoteSettings(val content: String, val fetchedAtMillis: Long)

fun interface RemoteSettingsCodec {
    fun decode(content: String): RemoteSettingsConfig?
}

fun interface RemoteSettingsSource {
    suspend fun fetch(previous: RemoteSettingsConfig?): RemoteSettingsDocument?
}

interface RemoteSettingsStore {
    val bucket: Int
    fun read(): CachedRemoteSettings?
    fun write(value: CachedRemoteSettings)
}
