package com.aritxonly.bdfun

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.*
import org.junit.Test

class HomePortraitHoldTest {
    @Test fun homeExcludesOtherTabsAndSearch() {
        assertTrue(homeTabHit(79f, 300f, 60f, 3, false))
        assertFalse(homeTabHit(80f, 300f, 60f, 3, false))
        assertFalse(homeTabHit(265f, 300f, 60f, 3, false))
        assertTrue(homeTabHit(265f, 300f, 60f, 3, true))
    }

    @Test fun rejectsSwipesAndMultiplePointers() {
        assertEquals(2000L, HomePortraitDelay)
        val start = Offset(50f, 35f)
        assertTrue(stillHoldingHome(start, Offset(52f, 33f), 8f, 1))
        assertFalse(stillHoldingHome(start, Offset(59f, 35f), 8f, 1))
        assertFalse(stillHoldingHome(start, Offset(50f, 20f), 8f, 1))
        assertFalse(stillHoldingHome(start, start, 8f, 2))
    }
}
