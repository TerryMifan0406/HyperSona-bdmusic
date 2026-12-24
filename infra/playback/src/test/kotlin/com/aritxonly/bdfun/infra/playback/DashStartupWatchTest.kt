package com.aritxonly.bdfun.infra.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DashStartupWatchTest {
    @Test fun pauseResetsWaitAndActiveDownloadsGetMoreTime() {
        val watch = DashStartupWatch(0)
        repeat(5) { assertFalse(watch.expired(it + 1L, true, false)) }
        repeat(10) { assertFalse(watch.expired(5, false, true)) }
        repeat(2) { assertFalse(watch.expired(5, true, false)) }
        assertTrue(watch.expired(5, true, false))
    }

    @Test fun readyWithoutFrameStillFallsBack() {
        val watch = DashStartupWatch(0)
        assertFalse(watch.expired(1, true, true))
        assertTrue(watch.expired(2, true, true))
    }
}
