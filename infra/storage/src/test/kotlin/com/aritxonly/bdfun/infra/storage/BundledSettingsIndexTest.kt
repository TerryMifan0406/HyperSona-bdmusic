package com.aritxonly.bdfun.infra.storage

import com.aritxonly.bdfun.core.domain.*
import com.aritxonly.bdfun.core.model.settings.SettingValue
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class BundledSettingsIndexTest {
    @Test fun shippedIndexPreservesRequestedOrganizationAndRestoredControls() {
        val file = File("../../app/src/main/assets/settings-index.json")
        val decoded = JsonSettingsIndexCodec().decode(file.readText())
        assertTrue(decoded.toString(), decoded is SettingsIndexImport.Success)
        val index = SettingsIndex((decoded as SettingsIndexImport.Success).categories)
        listOf("bt_latency_ms", "onboarding", "live_preview", "feed_refresh_rate").forEach {
            assertFalse(it, index.settings.containsKey(it))
        }
        assertEquals(
            listOf("settings/appearance", "settings/about", "settings/lyrics", "settings/account"),
            index.categories.map { it.route },
        )
        assertEquals(43, index.settings.size)
        listOf("dark_mode", "design_style", "interface_style", "lyrics_settings", "music_quality_settings", "filter_vip_tracks", "vip_preview_skip", "bluetooth_disconnect_pause", "lx_source_enabled", "lx_source_import", "logout")
            .forEach { assertTrue(it, it in index.settings) }
        assertEquals("extension", index.settings.getValue("bluetooth_disconnect_pause").type)
        assertFalse(index.settings.getValue("design_style").cloudManaged)
        assertEquals(SettingValue.Flag(false), index.settings.getValue("filter_vip_tracks").default)
        assertEquals(SettingValue.Flag(true), index.settings.getValue("vip_preview_skip").default)
        assertEquals("about", index.categories.first { it.route == "settings/about" }.layout)
        assertEquals("root_footer", index.categories.first { it.route == "settings/account" }.layout)
    }
}
