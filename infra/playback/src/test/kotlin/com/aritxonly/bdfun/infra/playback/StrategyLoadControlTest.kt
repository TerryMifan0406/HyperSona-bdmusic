package com.aritxonly.bdfun.infra.playback

import com.aritxonly.bdfun.core.domain.buffering.BufferHistoryStore
import com.aritxonly.bdfun.core.domain.buffering.BufferSession
import com.aritxonly.bdfun.core.domain.buffering.WatchHistory
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class StrategyLoadControlTest {
    private fun session(enabled: Boolean): BufferSession {
        val store = object : BufferHistoryStore {
            override fun read(account: String) = WatchHistory()
            override fun observe(account: String, watchedMs: Long, abandoned: Boolean) = Unit
        }
        return BufferSession(store).also { it.configure("test", enabled) }
    }

    @Test fun highDemandIsBoundedByHeapAndPressure() {
        val mib = 1024 * 1024
        assertEquals(64 * mib, playbackByteLimit(768, false, 4_000_000))
        assertEquals(192 * mib, playbackByteLimit(768, false, 24_000_000))
        assertEquals(96 * mib, playbackByteLimit(384, false, 24_000_000))
        assertEquals(48 * mib, playbackByteLimit(768, true, 24_000_000))
    }

    @Test fun switchRequiresSustainedDeficitLowReserveAndCooldown() {
        val policy = SlowTransferPolicy()
        fun sample(second: Long, reserve: Long = 5_000, bytes: Long = 100_000) =
            policy.sample(second * 1_000, bytes, 1_000, 2_000_000, reserve)
        assertFalse(sample(1))
        assertTrue(policy.constrained)
        assertFalse(sample(2))
        assertFalse(sample(3, reserve = 8_000))
        assertTrue(sample(4))
        for (second in 5L..33L) assertFalse(sample(second))
        assertTrue(sample(34))
        assertFalse(sample(35, bytes = 500_000))
        assertFalse(policy.constrained)
        assertFalse(sample(36))
        assertFalse(sample(37))
        assertFalse(sample(47))
        assertFalse(sample(48))
        assertFalse(sample(79))
    }

    @Test fun fixedModeConstructsRealMedia3LoadControl() {
        assertNotNull(StrategyLoadControl(session(false)).allocator)
    }

    @Test fun adaptiveModeConstructsRealMedia3LoadControl() {
        assertNotNull(StrategyLoadControl(session(true)).allocator)
    }
}
