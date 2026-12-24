package com.aritxonly.bdfun.infra.storage

import com.aritxonly.bdfun.core.domain.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class BundledSettingsIndexTest {
    @Test fun shippedIndexPreservesRequestedOrganizationAndRestoredControls() {
        val file = File("../../app/src/main/assets/settings-index.json")
        val decoded = JsonSettingsIndexCodec().decode(file.readText())
        assertTrue(decoded.toString(), decoded is SettingsIndexImport.Success)
        val index = SettingsIndex((decoded as SettingsIndexImport.Success).categories)
        listOf("bt_latency_ms", "onboarding", "live_preview", "feed_refresh_rate").forEach { assertFalse(index.settings.containsKey(it)) }
        assertEquals("后台播放", index.categories.first { it.route == "settings/player" }.groups.last().title)
        listOf("show_disc_after_video", "exit_video_control", "disc_breath_enabled", "disc_breath_cover_color", "home_card_style", "recommend_web")
            .forEach { assertTrue(it, it in index.settings) }
        // 大卡自动播放只在“大卡”样式下出现；画质再叠一层「自动播放已开启」，最高 1080P。
        assertEquals("home_card_style=1", index.settings.getValue("home_large_auto_play").visibleWhen)
        assertEquals("home_card_style=1&&home_large_auto_play",
            index.settings.getValue("home_large_auto_play_quality").visibleWhen)
        // 动态画质同理：自动播放关闭时不显示。
        assertEquals("dynamic_auto_play", index.settings.getValue("dynamic_auto_play_quality").visibleWhen)
        assertTrue(index.settings.getValue("home_large_auto_play_quality").options.all {
            (it.value as com.aritxonly.bdfun.core.model.settings.SettingValue.Number).value <= 80
        })
        // 默认清晰度按网络拆成两项，选项沿用原来的整套档位。
        listOf("wifi_quality", "cellular_quality").forEach { key ->
            assertTrue(key, index.settings.getValue(key).options.any {
                it.value == com.aritxonly.bdfun.core.model.settings.SettingValue.Number(116)
            })
        }
        assertFalse(index.settings.containsKey("quality"))
        assertEquals("root_footer", index.categories.first { it.route == "settings/account" }.layout)
    }
}
