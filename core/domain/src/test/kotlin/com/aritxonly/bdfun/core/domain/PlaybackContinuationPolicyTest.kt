package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertEquals
import org.junit.Test

/** 「循环播放」决定播完往哪走：合集不能越过用户选的循环模式插队。 */
class PlaybackContinuationPolicyTest {

    @Test fun pendingQueueWaitsOnlyWhenItCanChangeContinuation() {
        assertEquals(PlaybackContinuation.WaitForQueue,
            playbackContinuation(0, true, true, false, false, true, queueLoading = true))
        assertEquals(PlaybackContinuation.NextInQueue,
            playbackContinuation(0, true, true, false, true, true, queueLoading = true))
        assertEquals(PlaybackContinuation.NextPage,
            playbackContinuation(0, true, true, false, false, true, queueLoading = false))
        assertEquals(PlaybackContinuation.Stop,
            playbackContinuation(0, false, true, false, false, true, queueLoading = true))
        assertEquals(PlaybackContinuation.RepeatSingle,
            playbackContinuation(1, true, true, false, false, true, queueLoading = true))
    }

    @Test
    fun singleLoopAlwaysRepeats() {
        // 单集循环不看有没有下一集，也不看队列。
        assertEquals(
            PlaybackContinuation.RepeatSingle,
            playbackContinuation(1, autoPlayNext = true, hasNextPage = true, hasNextPart = true, hasNextInQueue = true, hasCollection = true),
        )
        assertEquals(
            PlaybackContinuation.RepeatSingle,
            playbackContinuation(1, autoPlayNext = false, hasNextPage = false, hasNextPart = false, hasNextInQueue = false, hasCollection = false),
        )
    }

    @Test
    fun listLoopPrefersQueueOverCollection() {
        // 当前稿件已播完，来源列表优先于合集。
        assertEquals(
            PlaybackContinuation.NextInQueue,
            playbackContinuation(2, autoPlayNext = true, hasNextPage = true, hasNextPart = false, hasNextInQueue = true, hasCollection = true),
        )
        assertEquals(
            PlaybackContinuation.NextInQueue,
            playbackContinuation(2, autoPlayNext = true, hasNextPage = false, hasNextPart = false, hasNextInQueue = true, hasCollection = false),
        )
        assertEquals(
            PlaybackContinuation.Stop,
            playbackContinuation(2, autoPlayNext = true, hasNextPage = false, hasNextPart = false, hasNextInQueue = false, hasCollection = false),
        )
    }

    @Test
    fun listLoopUsesQueueAtCollectionEnd() {
        // 合集已播完时，来源列表仍优先于重播合集。
        assertEquals(
            PlaybackContinuation.NextInQueue,
            playbackContinuation(2, autoPlayNext = true, hasNextPage = false, hasNextPart = false, hasNextInQueue = true, hasCollection = true),
        )
        // 没有合集（单集视频）时列表循环仍然走来源列表。
        assertEquals(
            PlaybackContinuation.NextInQueue,
            playbackContinuation(2, autoPlayNext = true, hasNextPage = false, hasNextPart = false, hasNextInQueue = true, hasCollection = false),
        )
    }

    @Test
    fun noLoopGoesToQueueInsteadOfCollection() {
        // 不循环：视频属于合集（下一项是合集里的别的稿件）时不能插队，走来源列表。
        assertEquals(
            PlaybackContinuation.NextInQueue,
            playbackContinuation(0, autoPlayNext = true, hasNextPage = true, hasNextPart = false, hasNextInQueue = true, hasCollection = true),
        )
        // 合集且来源列表也没了 → 停，不回合集开头（回合集开头只属于列表循环）。
        assertEquals(
            PlaybackContinuation.Stop,
            playbackContinuation(0, autoPlayNext = true, hasNextPage = false, hasNextPart = false, hasNextInQueue = false, hasCollection = true),
        )
    }

    @Test
    fun noLoopStillContinuesOwnParts() {
        // 同一稿件的分 P 不算“下一个视频”，不循环也接着播。
        assertEquals(
            PlaybackContinuation.NextPage,
            playbackContinuation(0, autoPlayNext = true, hasNextPage = true, hasNextPart = true, hasNextInQueue = true, hasCollection = false),
        )
        assertEquals(
            PlaybackContinuation.NextPage,
            playbackContinuation(0, autoPlayNext = true, hasNextPage = true, hasNextPart = true, hasNextInQueue = false, hasCollection = false),
        )
    }

    @Test
    fun listLoopContinuesOwnPartsBeforeQueueOnlyWithAutoPlay() {
        assertEquals(
            PlaybackContinuation.NextPage,
            playbackContinuation(2, autoPlayNext = true, hasNextPage = true, hasNextPart = true, hasNextInQueue = true, hasCollection = true),
        )
        assertEquals(
            PlaybackContinuation.Stop,
            playbackContinuation(2, autoPlayNext = false, hasNextPage = true, hasNextPart = true, hasNextInQueue = true, hasCollection = true),
        )
    }

    @Test
    fun queueLoadingWaitsOnlyAfterLastPart() {
        for (mode in listOf(0, 2)) {
            assertEquals(
                PlaybackContinuation.NextPage,
                playbackContinuation(mode, true, true, true, false, false, queueLoading = true),
            )
            assertEquals(
                PlaybackContinuation.WaitForQueue,
                playbackContinuation(mode, true, false, false, false, false, queueLoading = true),
            )
            assertEquals(
                PlaybackContinuation.NextInQueue,
                playbackContinuation(mode, true, false, false, true, false),
            )
        }
    }

    @Test
    fun noLoopRespectsAutoPlayNextSwitch() {
        // 自动连播关掉：不循环时什么都不自动走。
        assertEquals(
            PlaybackContinuation.Stop,
            playbackContinuation(0, autoPlayNext = false, hasNextPage = true, hasNextPart = true, hasNextInQueue = true, hasCollection = true),
        )
    }

    @Test fun queueFallsBackToOriginalCollectionAndGlobalSwitchStopsListLoop() {
        assertEquals(PlaybackContinuation.NextPage,
            playbackContinuation(0, true, true, false, false, true))
        assertEquals(PlaybackContinuation.Stop,
            playbackContinuation(2, false, true, false, true, true))
        assertEquals(PlaybackContinuation.RestartCollection,
            playbackContinuation(2, true, false, false, false, true))
    }
}
