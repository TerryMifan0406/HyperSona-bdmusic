package com.aritxonly.bdfun.feature.settings.application

import com.aritxonly.bdfun.core.domain.SettingsPreferences
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/**
 * 默认清晰度的三份存储：旧单档、无线、移动。
 *
 * 单独放一个文件，避免 PlaybackSettingsStateHolder 继续变长（尺寸审计有 400 行门槛）。
 * 旧 `quality` 键仍读写，供旧备份回滚与兼容读；新 UI 只写后两档。
 */
internal class PlaybackQualitySettings(
    prefs: SettingsPreferences,
    cell: (String, Int) -> SettingsCell<Int>,
) {
    private val legacyCell = cell("qualityState", prefs.getInt("quality", 0))
    private val wifiCell = cell("wifiQualityState", prefs.getInt("wifi_quality", 0))
    private val cellularCell = cell("cellularQualityState", prefs.getInt("cellular_quality", 0))

    val legacy: ReadWriteProperty<Any?, Int> = cellProperty(prefs, "quality", legacyCell)
    val wifi: ReadWriteProperty<Any?, Int> = cellProperty(prefs, "wifi_quality", wifiCell)
    val cellular: ReadWriteProperty<Any?, Int> = cellProperty(prefs, "cellular_quality", cellularCell)

    private fun cellProperty(
        prefs: SettingsPreferences,
        key: String,
        cell: SettingsCell<Int>,
    ) = object : ReadWriteProperty<Any?, Int> {
        override fun getValue(thisRef: Any?, property: KProperty<*>): Int = normalize(cell.value)

        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Int) {
            val normalized = normalize(value)
            cell.value = normalized
            prefs.edit().putInt(key, normalized).apply()
        }
    }

    /** 0 = 自动；其余最低 720P(64)，避免别处写进 480P 以下。 */
    private fun normalize(value: Int) = if (value in 1..63) 64 else value
}
