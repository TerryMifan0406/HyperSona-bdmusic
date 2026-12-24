package com.aritxonly.bdfun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeGlassGeometryTest {
    @Test fun coversProgressiveTailAndRaisedDockIncludingInsets() {
        // 3 倍密度，状态栏 90px，底部导航区 72px。
        val bands = homeGlassGeometry(1080, 2400, 1800, 90 + 192, 72 + 216, 96)
        assertEquals(HomeGlassGeometry(472, 384), bands)
    }

    @Test fun roundsHeaderUpAndKeepsBothBandsInsideWindow() {
        assertEquals(HomeGlassGeometry(118, 64), homeGlassGeometry(180, 183, 600, 64, 32, 32))
        assertNull(homeGlassGeometry(180, 182, 600, 64, 32, 32))
    }

    @Test fun keepsOriginalSourceForUnmeasuredLandscapeSquareAndWideWindows() {
        for ((w, h) in listOf(0 to 1200, 400 to 0, 500 to 400, 500 to 500, 600 to 900, 800 to 1000)) {
            assertNull(homeGlassGeometry(w, h, 600, 88, 72, 32))
        }
    }
}
