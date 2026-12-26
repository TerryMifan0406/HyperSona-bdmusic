package com.aritxonly.bdfun.feature.settings.application

import com.aritxonly.bdfun.core.domain.SettingsPreferences
import com.aritxonly.bdfun.core.domain.VIP_TRACK_FILTER_PREF_KEY
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** 与其他 PlaybackSettings 字段共用 stateCell 通知；独立成文件避免主控制器超过 400 行。 */
internal class VipTrackFilterDelegate(
    private val prefs: SettingsPreferences,
    values: SettingsValuesStateHolder,
) : ReadWriteProperty<Any?, Boolean> {
    private val state = values.cell(
        "vipTrackFilterState",
        prefs.getBoolean(VIP_TRACK_FILTER_PREF_KEY, false),
    )

    override fun getValue(thisRef: Any?, property: KProperty<*>): Boolean = state.value

    override fun setValue(thisRef: Any?, property: KProperty<*>, value: Boolean) {
        state.value = value
        prefs.edit().putBoolean(VIP_TRACK_FILTER_PREF_KEY, value).apply()
    }
}
