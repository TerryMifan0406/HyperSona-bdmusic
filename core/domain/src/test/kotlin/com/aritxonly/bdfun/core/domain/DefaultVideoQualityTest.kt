package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class DefaultVideoQualityTest {
    @Test fun cellularPicksCellularPreference() {
        assertEquals(64, defaultVideoQuality(cellular = true, wifiQuality = 116, cellularQuality = 64))
    }

    @Test fun wifiPicksWifiPreference() {
        assertEquals(116, defaultVideoQuality(cellular = false, wifiQuality = 116, cellularQuality = 64))
    }

    @Test fun autoZeroIsPassedThroughUnchanged() {
        assertEquals(0, defaultVideoQuality(cellular = true, wifiQuality = 80, cellularQuality = 0))
        assertEquals(0, defaultVideoQuality(cellular = false, wifiQuality = 0, cellularQuality = 80))
    }
}
