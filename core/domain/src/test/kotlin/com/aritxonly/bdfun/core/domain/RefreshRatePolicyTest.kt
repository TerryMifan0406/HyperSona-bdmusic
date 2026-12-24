package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.domain.targetPlaybackRefreshRate
import org.junit.Assert.*
import org.junit.Test

class RefreshRatePolicyTest {
    @Test fun touchAndDisabledSettingLeaveRateToSystem() {
        assertEquals(0f, targetPlaybackRefreshRate(true, 1499, true, true))
        assertEquals(0f, targetPlaybackRefreshRate(false, 9999, false, false))
    }
    @Test fun idleVideoAndPausedFullscreenKeepSixtyHz() {
        assertEquals(60f, targetPlaybackRefreshRate(true, 1500, true, false))
        assertEquals(60f, targetPlaybackRefreshRate(true, 1500, false, true))
    }
    @Test fun idleStaticPageKeepsOriginalOneHzRequest() {
        assertEquals(1f, targetPlaybackRefreshRate(true, 1500, false, false))
    }

    @Test fun fullscreenPlaybackLocksSixty() {
        assertEquals(60f, playerWindowRefreshRateHz(playing = true, interacting = false, fullscreen = true))
    }

    @Test fun fullscreenInteractionBoostsTo120EvenWhenPaused() {
        assertEquals(120f, playerWindowRefreshRateHz(playing = false, interacting = true, fullscreen = true))
        assertEquals(120f, playerWindowRefreshRateHz(playing = true, interacting = true, fullscreen = true))
        assertEquals(INTERACTION_REFRESH_HZ, playerWindowRefreshRateHz(true, true, true))
    }

    @Test fun fullscreenPausedAndIdleHandsTheRateBackToSystem() {
        assertEquals(0f, playerWindowRefreshRateHz(playing = false, interacting = false, fullscreen = true))
    }

    /** 半屏详情页要刷评论：无论播放还是操作，都不许动窗口帧率。 */
    @Test fun halfScreenNeverRequestsAFrameRate() {
        assertEquals(0f, playerWindowRefreshRateHz(playing = true, interacting = false, fullscreen = false))
        assertEquals(0f, playerWindowRefreshRateHz(playing = true, interacting = true, fullscreen = false))
        assertEquals(0f, playerWindowRefreshRateHz(playing = false, interacting = true, fullscreen = false))
    }
}
