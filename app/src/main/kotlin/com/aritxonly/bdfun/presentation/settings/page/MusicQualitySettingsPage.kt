package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.aritxonly.bdfun.account.HyperSonaProvider
import com.aritxonly.bdfun.account.MusicPlayback
import com.aritxonly.bdfun.account.MusicQualitySettings
import com.aritxonly.teakui.settings.TeakSettingsDropdownRow
import com.aritxonly.teakui.settings.TeakSettingsGroupCard
import com.aritxonly.teakui.settings.TeakSettingsPage
import com.aritxonly.teakui.settings.TeakSettingsValueRow

@Composable
internal fun MusicQualitySettingsScreen() {
    val context = LocalContext.current
    var selected by remember {
        mutableStateOf(
            HyperSonaProvider.values().associateWith {
                MusicQualitySettings.defaultQuality(context, it)
            },
        )
    }

    TeakSettingsPage(title = "音质") {
        item(key = "quality_intro") {
            TeakSettingsGroupCard(title = "默认播放音质") {
                item("hint") {
                    TeakSettingsValueRow(
                        title = "按平台保存默认音质",
                        value = "播放页可随时切换",
                    )
                }
            }
        }
        HyperSonaProvider.values().forEach { provider ->
            val providerName = when (provider) {
                HyperSonaProvider.QQ -> "QQ 音乐"
                HyperSonaProvider.KUGOU -> "酷狗音乐"
                HyperSonaProvider.NETEASE -> "网易云音乐"
            }
            val catalog = MusicQualitySettings.catalog(provider)
            item(key = "quality_${provider.name}") {
                TeakSettingsGroupCard(title = providerName) {
                    item("quality_select") {
                        TeakSettingsDropdownRow(
                            title = "默认音质",
                            description = "实际可用档位由平台接口按歌曲返回",
                            options = catalog.map { MusicQualitySettings.label(provider, it) },
                            selected = catalog.indexOf(selected[provider]).coerceAtLeast(0),
                            onSelected = { index ->
                                val quality = catalog.getOrNull(index)
                                if (quality != null) {
                                    selected = selected + (provider to quality)
                                    MusicQualitySettings.setDefaultQuality(context, provider, quality)
                                    MusicPlayback.applyDefaultQuality(context, provider, quality)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}
