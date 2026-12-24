package com.musicfusion.platform

import com.musicfusion.auth.AuthenticationProvider
import com.musicfusion.playback.api.PlaybackProgress
import com.musicfusion.playback.api.PlaybackState

/**
 * Collects playback facts from a real PlaybackEngine listener. It never invents
 * elapsed time from UI clicks: duration is accumulated from real PLAYING
 * intervals, and seeks are counted explicitly by the owning UI/state layer.
 */
class PlaybackEventTracker(
    private val platform: AuthenticationProvider,
    private val accountId: PlatformAccountId,
    private val deviceId: String,
    private val clock: () -> Long = { 0L }
) {
    private var track: PlatformTrack? = null
    private var sessionId: String? = null
    private var startedAt: Long = 0L
    private var playingSince: Long? = null
    private var accumulatedMs: Long = 0L
    private var pausedAt: Long? = null
    private var pauseDurationMs: Long = 0L
    private var seekCount: Int = 0
    private var lastPositionMs: Long = 0L

    fun begin(track: PlatformTrack, now: Long = clock()) {
        this.track = track
        sessionId = nextSession()
        startedAt = now
        playingSince = null
        accumulatedMs = 0
        pausedAt = null
        pauseDurationMs = 0
        seekCount = 0
        lastPositionMs = 0
    }

    fun onStateChanged(state: PlaybackState, now: Long = clock()) {
        val currentTrack = track ?: return
        when (state) {
            PlaybackState.PLAYING -> {
                pausedAt?.let { pauseDurationMs += (now - it).coerceAtLeast(0); pausedAt = null }
                if (playingSince == null) playingSince = now
            }
            PlaybackState.PAUSED, PlaybackState.BUFFERING -> {
                playingSince?.let { accumulatedMs += (now - it).coerceAtLeast(0); playingSince = null }
                if (pausedAt == null) pausedAt = now
            }
            PlaybackState.STOPPED, PlaybackState.COMPLETED, PlaybackState.ERROR -> {
                playingSince?.let { accumulatedMs += (now - it).coerceAtLeast(0); playingSince = null }
                pausedAt?.let { pauseDurationMs += (now - it).coerceAtLeast(0); pausedAt = null }
            }
            else -> Unit
        }
        if (currentTrack.platform != platform) Unit
    }

    fun onProgress(progress: PlaybackProgress) {
        lastPositionMs = progress.positionMs
    }

    fun onSeek() {
        seekCount++
    }

    fun finish(reason: PlatformPlaybackEndReason, now: Long = clock()): PlatformPlaybackEvent? {
        val currentTrack = track ?: return null
        val id = sessionId ?: return null
        playingSince?.let { accumulatedMs += (now - it).coerceAtLeast(0); playingSince = null }
        pausedAt?.let { pauseDurationMs += (now - it).coerceAtLeast(0); pausedAt = null }
        val event = PlatformPlaybackEvent(
            sessionId = id,
            platform = platform,
            accountId = accountId,
            trackId = currentTrack.trackId,
            deviceId = deviceId,
            startedAtEpochMillis = startedAt,
            endedAtEpochMillis = now,
            actualPlayedDurationMs = accumulatedMs,
            pauseDurationMs = pauseDurationMs,
            seekCount = seekCount,
            endReason = reason
        )
        track = null
        sessionId = null
        return event
    }

    fun currentTrackId(): String? = track?.trackId

    fun currentPositionMs(): Long = lastPositionMs

    companion object {
        private var SESSION_COUNTER = 0L
        private fun nextSession(): String {
            SESSION_COUNTER += 1
            return "sess-$SESSION_COUNTER"
        }
    }
}

interface PlaybackReportSink {
    suspend fun submit(event: PlatformPlaybackEvent): PlatformResult<Unit>
}

class PlaybackReportQueue(
    private val sink: PlaybackReportSink,
    private val maxAttempts: Int = 3,
    private val maxPending: Int = 100
) {
    private val pending = linkedMapOf<String, PlatformPlaybackEvent>()
    private val seen = linkedSetOf<String>()
    private val attempts = mutableMapOf<String, Int>()

    suspend fun enqueue(event: PlatformPlaybackEvent): PlaybackUploadStatus {
        val key = event.dedupeKey()
        if (seen.contains(key) || pending.containsKey(key)) return PlaybackUploadStatus.DUPLICATE
        if (pending.size >= maxPending) return PlaybackUploadStatus.EXPIRED
        pending[key] = event
        return PlaybackUploadStatus.PENDING
    }

    suspend fun flush(): List<PlatformUploadOutcome> {
        val outcomes = mutableListOf<PlatformUploadOutcome>()
        val keys = pending.keys.toList()
        for (key in keys) {
            val event = pending[key] ?: continue
            val count = (attempts[key] ?: 0) + 1
            attempts[key] = count
            when (val result = sink.submit(event)) {
                is PlatformResult.Success -> {
                    event.uploadStatus = PlaybackUploadStatus.UPLOADED
                    pending.remove(key)
                    seen += key
                    outcomes += PlatformUploadOutcome(key, PlaybackUploadStatus.UPLOADED, count)
                }
                is PlatformResult.Failure -> {
                    event.uploadStatus = if (count >= maxAttempts) PlaybackUploadStatus.FAILED else PlaybackUploadStatus.PENDING
                    if (count >= maxAttempts) {
                        pending.remove(key)
                        outcomes += PlatformUploadOutcome(key, PlaybackUploadStatus.FAILED, count)
                    } else {
                        outcomes += PlatformUploadOutcome(key, PlaybackUploadStatus.PENDING, count)
                    }
                }
                PlatformResult.Unsupported -> {
                    event.uploadStatus = PlaybackUploadStatus.EXPIRED
                    pending.remove(key)
                    outcomes += PlatformUploadOutcome(key, PlaybackUploadStatus.EXPIRED, count)
                }
            }
        }
        return outcomes
    }

    fun pendingCount(): Int = pending.size
}

data class PlatformUploadOutcome(
    val dedupeKey: String,
    val status: PlaybackUploadStatus,
    val attempts: Int
)
