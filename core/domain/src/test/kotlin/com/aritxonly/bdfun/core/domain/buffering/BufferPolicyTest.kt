package com.aritxonly.bdfun.core.domain.buffering

import org.junit.Assert.*
import org.junit.Test

class BufferPolicyTest {
    @Test fun fixedStagesUseActualWatchTime() {
        val strategy = FixedCacheStrategy()
        assertEquals(15_000L, strategy.budget(BufferContext(7_999)).targetMs)
        assertEquals(35_000L, strategy.budget(BufferContext(8_000)).targetMs)
        assertEquals(60_000L, strategy.budget(BufferContext(30_000)).targetMs)
    }

    @Test fun hysteresisAndSpeedUseWallClockReserve() {
        val provider = VideoBufferProvider(FixedCacheStrategy())
        val context = BufferContext(0)
        fun decide(buffer: Long, speed: Float = 1f) = provider.decide(context, BufferInput(buffer, speed, 0))
        assertTrue(decide(0).shouldLoad)
        assertTrue(decide(7_000).shouldLoad)
        assertFalse(decide(15_000).shouldLoad)
        assertFalse(decide(11_250).shouldLoad)
        assertTrue(decide(11_249).shouldLoad)
        assertTrue(decide(5_000, 2f).shouldLoad)
        assertEquals(30_000L, decide(5_000, 2f).targetMediaMs)
        assertEquals(25_000L, decide(5_000, 2f).additionalMediaMs)
        assertEquals(45_000L, decide(0, 3f).targetMediaMs)
    }

    @Test fun speedIncreaseRestartsLoadingInsideTheHysteresisBand() {
        for (strategy in listOf(FixedCacheStrategy(), AdaptiveCacheStrategy { WatchHistory() })) {
            val provider = VideoBufferProvider(strategy)
            fun decide(ms: Long, speed: Float) = provider.decide(BufferContext(0), BufferInput(ms, speed, 0))
            assertFalse(decide(15_000, 1f).shouldLoad)
            assertTrue(decide(15_000, 1.25f).shouldLoad)
            assertTrue(decide(17_500, 1.25f).shouldLoad)
            assertFalse(decide(18_750, 1.25f).shouldLoad)
            assertFalse(decide(18_750, 1f).shouldLoad)
            assertTrue(decide(10_000, 3f).shouldLoad)
        }
    }

    @Test fun pauseMemoryAndRebufferSafetyApplyToBothStrategies() {
        for (strategy in listOf(FixedCacheStrategy(), AdaptiveCacheStrategy { WatchHistory() })) {
            val provider = VideoBufferProvider(strategy)
            assertFalse(provider.decide(BufferContext(0), BufferInput(0, 1f,
                VideoBufferProvider.MAX_BUFFER_BYTES)).shouldLoad)
            assertFalse(provider.decide(BufferContext(0), BufferInput(2_000, 1f, 0, false)).shouldLoad)
            assertTrue(provider.decide(BufferContext(0), BufferInput(0, 1f, 0, false)).shouldLoad)
            val recovery = provider.decide(BufferContext(0, true), BufferInput(0, 2f, 0))
            assertEquals(120_000L, recovery.targetMediaMs)
            assertEquals(90_000L, recovery.lowWaterMediaMs)
            assertTrue(recovery.shouldLoad)
            assertTrue(provider.decide(BufferContext(100_000), BufferInput(0, 10f, 0)).targetMediaMs <= 180_000)
        }
    }

    @Test fun constrainedAndPausedBudgetsRespectTheCurrentByteLimit() {
        val provider = VideoBufferProvider(FixedCacheStrategy())
        val context = BufferContext(5_000)
        val input = BufferInput(35_000, 2f, 0, constrained = true)
        val constrained = provider.decide(context, input)
        assertEquals(70_000L, constrained.targetMediaMs)
        assertEquals(63_000L, constrained.lowWaterMediaMs)
        assertTrue(constrained.shouldLoad)
        assertFalse(provider.decide(context, input.copy(allocatedBytes = 512, byteLimit = 512)).shouldLoad)
        val paused = input.copy(playWhenReady = false)
        assertTrue(provider.decide(context, paused).shouldLoad)
        assertFalse(provider.decide(context, paused.copy(bufferedMediaMs = 60_000)).shouldLoad)
    }

    @Test fun coldStartEqualsFixedAndHistoryChangesBudgetInExpectedDirection() {
        val context = BufferContext(0)
        assertEquals(FixedCacheStrategy().budget(context), AdaptiveCacheStrategy { WatchHistory() }.budget(context))
        var quick = WatchHistory()
        var sustained = WatchHistory()
        repeat(150) {
            quick = quick.observe(2_000, true)
            sustained = sustained.observe(120_000, false)
        }
        val shortBudget = AdaptiveCacheStrategy { quick }.budget(context)
        val longBudget = AdaptiveCacheStrategy { sustained }.budget(context)
        assertTrue(shortBudget.targetMs < 15_000)
        assertTrue(longBudget.targetMs > 15_000)
        assertTrue(shortBudget.targetMs >= 10_000)
        assertTrue(sustained.survival(15_000, 30_000) < sustained.survival(15_000, 5_000))
    }

    @Test fun censoredObservationAddsExposureWithoutExitAndHistoryDecays() {
        val censored = WatchHistory().observe(10_000, false)
        assertEquals(0.0, censored.exits.sum(), 0.0)
        assertEquals(10.0, censored.exposureSeconds.sum(), 0.0)
        val exit = censored.observe(2_000, true)
        assertEquals(1.0, exit.exits[0], 0.0)
        assertEquals(11.8, exit.exposureSeconds.sum(), 0.00001)
        assertEquals(1.98, exit.samples, 0.00001)
    }
}
