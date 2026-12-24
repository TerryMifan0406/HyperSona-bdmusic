package com.aritxonly.bdfun.feature.library.application

import com.aritxonly.bdfun.core.model.library.HistoryItem
import org.junit.Assert.*
import org.junit.Test

class HistoryProgressTest {
    private fun entry(progress: Int, duration: Int) = HistoryItem("BV1", "", "", "", 0, progress, duration)
    @Test fun displaysSecondsAndClampsCompletedVideo() {
        assertEquals(HistoryProgress(0.225f, "02:15/10:00"), entry(135, 600).historyProgress())
        assertEquals(HistoryProgress(1f, "10:00/10:00"), entry(-1, 600).historyProgress())
        assertEquals(HistoryProgress(1f, "10:00/10:00"), entry(900, 600).historyProgress())
    }
    @Test fun unknownDurationHasNoFractionAndUsesPlaceholder() {
        assertEquals(HistoryProgress(null, "02:15/--:--"), entry(135, 0).historyProgress())
        assertEquals(HistoryProgress(null, "--:--/--:--"), entry(-1, 0).historyProgress())
    }
}
