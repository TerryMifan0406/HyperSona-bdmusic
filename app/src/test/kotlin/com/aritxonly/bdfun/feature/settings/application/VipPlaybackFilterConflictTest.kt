package com.aritxonly.bdfun.feature.settings.application

import com.aritxonly.bdfun.core.domain.VIP_PREVIEW_SKIP_PREF_KEY
import com.aritxonly.bdfun.core.domain.VIP_TRACK_FILTER_PREF_KEY
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VipPlaybackFilterConflictTest {
    @Test fun previewAndFilterAreMutuallyExclusiveAndPersist() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val prefs = MemorySettingsPreferences()
            val first = SettingsStateHolder.create(prefs, TestHistoryCodec, scope)
            assertTrue(first.vipPreviewSkip)
            assertFalse(first.filterVipTracks)

            first.filterVipTracks = true
            assertTrue(first.filterVipTracks)
            assertFalse(first.vipPreviewSkip)
            val afterFilter = SettingsStateHolder.create(prefs, TestHistoryCodec, scope)
            assertTrue(afterFilter.filterVipTracks)
            assertFalse(afterFilter.vipPreviewSkip)

            afterFilter.vipPreviewSkip = true
            assertTrue(afterFilter.vipPreviewSkip)
            assertFalse(afterFilter.filterVipTracks)
            val afterPreview = SettingsStateHolder.create(prefs, TestHistoryCodec, scope)
            assertTrue(afterPreview.vipPreviewSkip)
            assertFalse(afterPreview.filterVipTracks)
        } finally {
            scope.cancel()
        }
    }

    @Test fun legacyEnabledFilterTurnsOffPreviewDefault() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val prefs = MemorySettingsPreferences()
            prefs.edit().putBoolean(VIP_TRACK_FILTER_PREF_KEY, true).apply()
            val settings = SettingsStateHolder.create(prefs, TestHistoryCodec, scope)
            assertTrue(settings.filterVipTracks)
            assertFalse(settings.vipPreviewSkip)
            assertFalse(prefs.getBoolean(VIP_PREVIEW_SKIP_PREF_KEY, true))
        } finally {
            scope.cancel()
        }
    }
}
