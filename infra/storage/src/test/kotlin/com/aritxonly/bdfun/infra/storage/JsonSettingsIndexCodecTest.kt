package com.aritxonly.bdfun.infra.storage

import com.aritxonly.bdfun.core.domain.*
import com.aritxonly.bdfun.core.model.settings.*
import org.junit.Assert.*
import org.junit.Test

class JsonSettingsIndexCodecTest {
    private val codec = JsonSettingsIndexCodec()
    private fun json(setting: String) = """[{"name":"播放","route":"settings/playback","groups":[{"title":"声音","settings":[$setting]}]}]"""
    private val flag = """{"pref_name":"background_play","type":"boolean","title":"后台播放","subtitle":"允许离开视频后播放","default":true}"""

    @Test fun preservesStoredKeyAndDefault() {
        val result = codec.decode(json(flag)) as SettingsIndexImport.Success
        val entry = result.categories.single().groups.single().settings.single()
        assertEquals("background_play", entry.prefName)
        assertEquals(SettingValue.Flag(true), entry.default)
    }

    @Test fun rejectsInvalidIndexAtomically() {
        listOf(json("$flag,$flag"), json(flag.replace("true", "1")),
            json(flag.replace("boolean", "unknown")), json(flag.replace("true", "null")),
            "[]", "not JSON", json(flag.replace("后台播放", ""))).forEach {
            assertTrue(it, codec.decode(it) is SettingsIndexImport.Invalid)
        }
    }

    @Test fun selectRequiresActualValueNotPosition() {
        val raw = """{"pref_name":"quality","type":"select","title":"清晰度","default":64,"options":[{"title":"720P","value":64},{"title":"1080P","value":80}]}"""
        val result = codec.decode(json(raw)) as SettingsIndexImport.Success
        val index = SettingsIndex(result.categories)
        val setting = index.settings.getValue("quality")
        assertTrue(index.accepts(setting, SettingValue.Number(80)))
        assertFalse(index.accepts(setting, SettingValue.Number(1)))
        assertTrue(codec.decode(json(raw.replace("\"default\":64", "\"default\":32"))) is SettingsIndexImport.Invalid)
    }

    @Test fun searchesAllWordsAndScopesByCategory() {
        val index = SettingsIndex((codec.decode(json(flag)) as SettingsIndexImport.Success).categories)
        assertEquals(1, index.search("  声音  后台 ").size)
        assertEquals(1, index.search("BACKGROUND_PLAY").size)
        assertEquals(0, index.search("后台", "settings/appearance").size)
        assertEquals(0, index.search(" ").size)
        assertEquals(0, index.search("不存在").size)
    }

    @Test fun keepsComponentAndVisibilityMetadata() {
        val raw = """{"pref_name":"font_scale","type":"font_scale","title":"全局字号","default":1.0}"""
        val result = codec.decode(json(raw)) as SettingsIndexImport.Success
        assertEquals("font_scale", result.categories.single().groups.single().settings.single().type)
        val action = """{"pref_name":"logs","type":"action","storage":"none","visible_when":"debug","title":"日志抓取","default":""}"""
        val entry = (codec.decode(json(action)) as SettingsIndexImport.Success).categories.single().groups.single().settings.single()
        assertEquals("none", entry.storage)
        assertEquals("debug", entry.visibleWhen)
    }

    @Test fun numericFormattingDoesNotChangeComponentValueTypes() {
        val raw = """{"pref_name":"speed","type":"dropdown","value_type":"decimal","title":"倍速","default":1,"options":[{"title":"1×","value":1},{"title":"1.5×","value":1.5}]}"""
        val result = codec.decode(json(raw)) as SettingsIndexImport.Success
        val setting = result.categories.single().groups.single().settings.single()
        assertEquals(SettingValue.Decimal(1f), setting.default)
        assertEquals(SettingValue.Decimal(1.5f), setting.options[1].value)
        val file = java.io.File("../../app/src/main/assets/settings-index.json")
        val original = codec.decode(file.readText()) as SettingsIndexImport.Success
        val serialized = codec.decode(org.json.JSONArray(file.readText()).toString()) as SettingsIndexImport.Success
        assertEquals(original.categories, serialized.categories)
    }

    @Test fun logoutCanOnlyBeImportedAsARootFooterAction() {
        val raw = """{"pref_name":"logout","type":"action","storage":"none","visible_when":"logged_in","title":"退出登录","default":""}"""
        assertTrue(codec.decode(json(raw)) is SettingsIndexImport.Invalid)
        val footer = json(raw).replace("\"route\":\"settings/playback\"", "\"route\":\"settings/account\",\"layout\":\"root_footer\"")
        assertTrue(codec.decode(footer) is SettingsIndexImport.Success)
    }

    @Test fun bundledIndexIsValid() {
        val file = java.io.File("../../app/src/main/assets/settings-index.json")
        val result = codec.decode(file.readText())
        assertTrue(result.toString(), result is SettingsIndexImport.Success)
        val index = SettingsIndex((result as SettingsIndexImport.Success).categories)
        // HyperSona 精简后的设置索引：外观/关于/音乐与歌词/账号四类，共 43 项（含落雪音源、VIP 试听、蓝牙断开暂停与融合歌单开关）。
        assertEquals(43, index.settings.size)
        assertFalse(index.settings.containsKey("show_comment_count"))
        assertNotNull(index.settings["design_style"])
        assertFalse(index.settings.getValue("design_style").cloudManaged)
        assertEquals("dropdown", index.settings.getValue("design_style").type)
        assertEquals(SettingValue.Flag(false), index.settings.getValue("filter_vip_tracks").default)
        assertEquals("extension", index.settings.getValue("bluetooth_disconnect_pause").type)
        assertEquals("extension", index.settings.getValue("lx_source_enabled").type)
        assertEquals("action", index.settings.getValue("lx_source_import").type)
        assertEquals("extension", index.settings.getValue("aggregate_dedup_enabled").type)
        assertEquals("extension", index.settings.getValue("aggregate_platform_priority").type)
        assertEquals("root_footer", index.categories.first { it.route == "settings/account" }.layout)
    }
}
