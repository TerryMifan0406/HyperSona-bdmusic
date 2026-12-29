package com.aritxonly.bdfun.feature.settings.application

import com.aritxonly.bdfun.core.domain.SettingsPreferences
import com.aritxonly.bdfun.core.domain.VIP_PREVIEW_SKIP_PREF_KEY
import com.aritxonly.bdfun.core.domain.VIP_TRACK_FILTER_PREF_KEY

/**
 * 「自动过滤 VIP/付费歌曲」与「VIP 歌曲试听 5 秒后自动跳过」共用同一组状态。
 * 两项语义互斥：开启任意一项时会关闭另一项并持久化，旧版本已开启过滤的用户升级后
 * 也不会同时出现两个开启状态。
 */
internal class VipPlaybackFilterState(
    private val prefs: SettingsPreferences,
    values: SettingsValuesStateHolder,
) {
    private val filterState = values.cell(
        "vipTrackFilterState",
        prefs.getBoolean(VIP_TRACK_FILTER_PREF_KEY, false),
    )
    private val previewSkipState = values.cell(
        "vipPreviewSkipState",
        !filterState.value && prefs.getBoolean(VIP_PREVIEW_SKIP_PREF_KEY, true),
    )

    init {
        if (filterState.value && prefs.getBoolean(VIP_PREVIEW_SKIP_PREF_KEY, true)) {
            prefs.edit().putBoolean(VIP_PREVIEW_SKIP_PREF_KEY, false).apply()
        }
    }

    var filterVipTracks: Boolean
        get() = filterState.value
        set(value) {
            filterState.value = value
            if (value) {
                previewSkipState.value = false
                prefs.edit()
                    .putBoolean(VIP_TRACK_FILTER_PREF_KEY, true)
                    .putBoolean(VIP_PREVIEW_SKIP_PREF_KEY, false)
                    .apply()
            } else {
                prefs.edit().putBoolean(VIP_TRACK_FILTER_PREF_KEY, false).apply()
            }
        }

    var vipPreviewSkip: Boolean
        get() = previewSkipState.value
        set(value) {
            previewSkipState.value = value
            if (value) {
                filterState.value = false
                prefs.edit()
                    .putBoolean(VIP_PREVIEW_SKIP_PREF_KEY, true)
                    .putBoolean(VIP_TRACK_FILTER_PREF_KEY, false)
                    .apply()
            } else {
                prefs.edit().putBoolean(VIP_PREVIEW_SKIP_PREF_KEY, false).apply()
            }
        }
}
