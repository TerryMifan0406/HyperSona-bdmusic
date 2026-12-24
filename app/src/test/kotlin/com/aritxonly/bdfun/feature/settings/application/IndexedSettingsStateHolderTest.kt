package com.aritxonly.bdfun.feature.settings.application

import com.aritxonly.bdfun.core.domain.SettingsIndex
import com.aritxonly.bdfun.core.domain.rollout.SettingExposure
import com.aritxonly.bdfun.core.domain.rollout.SettingsExposure
import com.aritxonly.bdfun.core.model.settings.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Test

class IndexedSettingsStateHolderTest {
    @Test fun cloudHidesSettingsFromSearchAndBlocksStaleWritesWithoutClearingSavedChoices() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val prefs = MemorySettingsPreferences(mutableMapOf("design_style" to 3))
            val repository = SettingsStateHolder.create(prefs, TestHistoryCodec, scope)
            val setting = Setting("design_style", "dropdown", "设计风格", null, SettingValue.Number(1),
                (1..3).map { SettingOption("风格 $it", SettingValue.Number(it)) }, cloudManaged = true)
            val index = SettingsIndex(listOf(SettingsCategory("外观", "settings/appearance", null,
                listOf(SettingsGroup("主题", listOf(setting))))))
            val cloud = MutableStateFlow(SettingsExposure())
            val controller = IndexedSettingsStateHolder(index, repository, repository.state, scope, cloud = cloud)
            controller.search("设计风格")
            assertTrue(controller.state.value.hits.isEmpty())
            assertTrue(controller.update("design_style", SettingValue.Number(2)) is SettingUpdate.Rejected)
            assertEquals(3, repository.designStyle)

            cloud.value = SettingsExposure(mapOf("design_style" to SettingExposure(visible = true)))
            assertEquals(listOf(setting), controller.state.value.hits.map { it.setting })
            assertEquals(SettingUpdate.Updated, controller.update("design_style", SettingValue.Number(2)))
            cloud.value = SettingsExposure()
            assertTrue(controller.state.value.hits.isEmpty())
            assertEquals(2, repository.designStyle)
        } finally { scope.cancel() }
    }

    @Test fun backgroundAndPageExitPreferencesAreIndependent() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val repository = SettingsStateHolder.create(MemorySettingsPreferences(), TestHistoryCodec, scope)
            val settings = listOf("background_play", "show_disc_after_video").map {
                Setting(it, "switch", it, null, SettingValue.Flag(true))
            }
            val index = SettingsIndex(listOf(SettingsCategory("播放", "settings/player", null,
                listOf(SettingsGroup("后台", settings)))))
            val controller = IndexedSettingsStateHolder(index, repository, repository.state, scope)
            // 后台播放默认已改为关闭：先显式打开，验证两个开关互不写入。
            controller.update("background_play", SettingValue.Flag(true))
            controller.update("show_disc_after_video", SettingValue.Flag(false))
            assertTrue(repository.stopOnVideoPageExit)
            assertTrue(repository.backgroundPlay)
            controller.update("background_play", SettingValue.Flag(false))
            controller.update("show_disc_after_video", SettingValue.Flag(true))
            assertFalse(repository.stopOnVideoPageExit)
            assertFalse(repository.backgroundPlay)
        } finally { scope.cancel() }
    }

    @Test fun adaptiveBufferSwitchWritesThePlaybackRepository() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val prefs = MemorySettingsPreferences(mutableMapOf("adaptive_buffering" to false))
            val repository = SettingsStateHolder.create(prefs, TestHistoryCodec, scope)
            val setting = Setting("adaptive_buffering", "switch", "自适应缓冲", null, SettingValue.Flag(true))
            val index = SettingsIndex(listOf(SettingsCategory("播放", "settings/player", null,
                listOf(SettingsGroup("缓冲", listOf(setting))))))
            val controller = IndexedSettingsStateHolder(index, repository, repository.state, scope)
            assertEquals(SettingValue.Flag(true), controller.state.value.values["adaptive_buffering"])
            assertEquals(SettingUpdate.Updated, controller.update("adaptive_buffering", SettingValue.Flag(false)))
            assertFalse(repository.playback.adaptiveBuffering)
            assertEquals(false, prefs.values["adaptive_buffering_v2"])
            assertFalse(SettingsStateHolder.create(prefs, TestHistoryCodec, scope).playback.adaptiveBuffering)
            assertEquals(SettingUpdate.Updated, controller.reset("adaptive_buffering"))
            assertTrue(repository.playback.adaptiveBuffering)
            assertEquals(false, prefs.values["adaptive_buffering"])
            assertTrue(SettingsStateHolder.create(prefs, TestHistoryCodec, scope).playback.adaptiveBuffering)
        } finally { scope.cancel() }
    }

    @Test fun preservesOldValuesAndWritesThroughOriginalController() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val prefs = MemorySettingsPreferences(mutableMapOf("background_play" to false))
            val original = SettingsStateHolder.create(prefs, TestHistoryCodec, scope)
            val setting = Setting("background_play", "boolean", "后台播放", null, SettingValue.Flag(true))
            val index = SettingsIndex(listOf(SettingsCategory("播放", "settings/playback", null,
                listOf(SettingsGroup("播放行为", listOf(setting))))))
            val controller = IndexedSettingsStateHolder(index, original, original.state, scope)
            assertEquals(SettingValue.Flag(false), controller.state.value.values["background_play"])
            assertEquals(SettingUpdate.Updated, controller.update("background_play", SettingValue.Flag(true)))
            assertTrue(original.backgroundPlay)
            assertEquals(true, prefs.values["background_play"])
            original.backgroundPlay = false
            assertEquals(SettingValue.Flag(false), controller.state.value.values["background_play"])
            controller.search("后台")
            assertEquals(1, controller.state.value.hits.size)
            assertEquals(SettingUpdate.Updated, controller.reset("background_play"))
            assertTrue(original.backgroundPlay)
        } finally { scope.cancel() }
    }

    @Test fun invalidValueOrUnknownKeyNeverWritesPreferences() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val prefs = MemorySettingsPreferences()
            val original = SettingsStateHolder.create(prefs, TestHistoryCodec, scope)
            val setting = Setting("quality", "select", "清晰度", null, SettingValue.Number(64),
                listOf(SettingOption("720P", SettingValue.Number(64)), SettingOption("1080P", SettingValue.Number(80))))
            val index = SettingsIndex(listOf(SettingsCategory("播放", "settings/playback", null,
                listOf(SettingsGroup("画质", listOf(setting))))))
            val controller = IndexedSettingsStateHolder(index, original, original.state, scope)
            val writes = prefs.applies
            assertTrue(controller.update("quality", SettingValue.Number(1)) is SettingUpdate.Rejected)
            assertTrue(controller.update("quality", SettingValue.Text("80")) is SettingUpdate.Rejected)
            assertTrue(controller.update("unknown", SettingValue.Flag(true)) is SettingUpdate.Rejected)
            assertEquals(writes, prefs.applies)
            controller.update("quality", SettingValue.Number(80))
            assertEquals(80, original.qualityPreference)
            assertEquals(80, prefs.values["quality"])
        } finally { scope.cancel() }
    }
}
