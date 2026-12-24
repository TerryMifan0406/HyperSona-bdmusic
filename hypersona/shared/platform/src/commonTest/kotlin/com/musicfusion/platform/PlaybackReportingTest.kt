package com.musicfusion.platform

import com.musicfusion.auth.AuthenticationProvider
import com.musicfusion.core.model.SafeCode
import com.musicfusion.playback.api.PlaybackProgress
import com.musicfusion.playback.api.PlaybackState
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlaybackReportingTest {

    private val account = PlatformAccountId(AuthenticationProvider.KUGOU, "account-1")
    private val track = PlatformTrack(
        platform = AuthenticationProvider.KUGOU,
        trackId = "track-1",
        title = "Song",
        artist = "Artist",
        album = "Album",
        durationMs = 4_000
    )

    @Test
    fun tracksOnlyRealPlayingIntervalsAndSeeks() {
        var now = 1_000L
        val tracker = PlaybackEventTracker(AuthenticationProvider.KUGOU, account, "android", { now })
        tracker.begin(track, now)
        now = 2_000
        tracker.onStateChanged(PlaybackState.PLAYING, now)
        tracker.onProgress(PlaybackProgress(1_000, 4_000, null, true, 1f, now))
        now += 2_000
        tracker.onStateChanged(PlaybackState.PAUSED, now)
        now += 3_000
        tracker.onSeek()
        tracker.onStateChanged(PlaybackState.PLAYING, now)
        now += 1_000
        val event = tracker.finish(PlatformPlaybackEndReason.STOPPED, now)
        assertNotNull(event)
        assertEquals(3_000, event.actualPlayedDurationMs)
        assertEquals(3_000, event.pauseDurationMs)
        assertEquals(1, event.seekCount)
        assertEquals(PlaybackUploadStatus.PENDING, event.uploadStatus)
    }

    @Test
    fun failedPlaybackDoesNotCreateSuccessfulEvent() {
        val tracker = PlaybackEventTracker(AuthenticationProvider.KUGOU, account, "android", { 1L })
        tracker.begin(track, 1)
        tracker.onStateChanged(PlaybackState.ERROR, 2)
        val event = tracker.finish(PlatformPlaybackEndReason.FAILED, 3)
        assertNotNull(event)
        assertEquals(0, event.actualPlayedDurationMs)
        assertEquals(PlatformPlaybackEndReason.FAILED, event.endReason)
    }

    @Test
    fun queueDeduplicatesAndStopsAfterMaxAttempts() = runBlocking {
        val sink = FailThenSucceedSink(failures = 2)
        val queue = PlaybackReportQueue(sink, maxAttempts = 3)
        val event = event()
        assertEquals(PlaybackUploadStatus.PENDING, queue.enqueue(event))
        assertEquals(PlaybackUploadStatus.DUPLICATE, queue.enqueue(event))
        assertEquals(1, queue.flush().count { it.status == PlaybackUploadStatus.PENDING })
        assertEquals(1, queue.pendingCount())
        assertEquals(1, queue.flush().count { it.status == PlaybackUploadStatus.PENDING })
        assertEquals(1, queue.pendingCount())
        assertEquals(1, queue.flush().count { it.status == PlaybackUploadStatus.UPLOADED })
        assertEquals(0, queue.pendingCount())
        assertEquals(PlaybackUploadStatus.UPLOADED, event.uploadStatus)
    }

    @Test
    fun queueExpiresUnsupportedSinkEvents() = runBlocking {
        val queue = PlaybackReportQueue(object : PlaybackReportSink {
            override suspend fun submit(event: PlatformPlaybackEvent): PlatformResult<Unit> = PlatformResult.Unsupported
        })
        val event = event()
        queue.enqueue(event)
        val outcome = queue.flush().single()
        assertEquals(PlaybackUploadStatus.EXPIRED, outcome.status)
        assertEquals(0, queue.pendingCount())
    }

    private fun event(): PlatformPlaybackEvent = PlatformPlaybackEvent(
        sessionId = "s1",
        platform = AuthenticationProvider.KUGOU,
        accountId = account,
        trackId = "track-1",
        deviceId = "android",
        startedAtEpochMillis = 1,
        endedAtEpochMillis = 2,
        actualPlayedDurationMs = 1_000,
        pauseDurationMs = 0,
        seekCount = 0,
        endReason = PlatformPlaybackEndReason.COMPLETED
    )

    private class FailThenSucceedSink(private var failures: Int) : PlaybackReportSink {
        override suspend fun submit(event: PlatformPlaybackEvent): PlatformResult<Unit> {
            if (failures > 0) {
                failures--
                return PlatformResult.Failure(SafeCode.NETWORK_UNAVAILABLE, PlatformFailureKind.NETWORK)
            }
            return PlatformResult.Success(Unit)
        }
    }
}
