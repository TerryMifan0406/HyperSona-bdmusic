package com.musicfusion.playback.windows

import com.musicfusion.core.model.SafeCode
import com.musicfusion.playback.api.MediaSourceType
import com.musicfusion.playback.api.PlaybackCapabilities
import com.musicfusion.playback.api.PlaybackDevice
import com.musicfusion.playback.api.PlaybackEngine
import com.musicfusion.playback.api.PlaybackErrorKind
import com.musicfusion.playback.api.PlaybackListener
import com.musicfusion.playback.api.PlaybackMedia
import com.musicfusion.playback.api.PlaybackProgress
import com.musicfusion.playback.api.PlaybackResult
import com.musicfusion.playback.api.PlaybackState
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.roundToInt
import uk.co.caprica.vlcj.factory.MediaPlayerFactory
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import uk.co.caprica.vlcj.player.base.State

/**
 * Windows VLCJ/libVLC production adapter. libVLC and plugins are loaded from
 * an external, audited runtime directory; this class does not package them.
 */
class VlcjPlaybackEngine(vlcDir: String? = null) : PlaybackEngine {

    private val factory: MediaPlayerFactory
    private val player: MediaPlayer
    private val listeners = CopyOnWriteArrayList<PlaybackListener>()
    private val callbackExecutor: ExecutorService = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "mf-vlcj-callbacks").apply { isDaemon = true }
    }
    @Volatile private var currentState: PlaybackState = PlaybackState.IDLE
    @Volatile private var released = false
    @Volatile private var stopRequested = false
    @Volatile private var lastSpeed: Float = 1f

    private val eventListener = object : MediaPlayerEventAdapter() {
        override fun playing(mediaPlayer: MediaPlayer) {
            if (!stopRequested) setState(PlaybackState.PLAYING)
        }

        override fun paused(mediaPlayer: MediaPlayer) {
            if (stopRequested) return
            if (currentState == PlaybackState.PLAYING || currentState == PlaybackState.BUFFERING) {
                setState(PlaybackState.PAUSED)
            }
        }

        override fun stopped(mediaPlayer: MediaPlayer) = setState(PlaybackState.STOPPED)
        override fun finished(mediaPlayer: MediaPlayer) {
            stopRequested = true
            setState(PlaybackState.COMPLETED)
        }
        override fun error(mediaPlayer: MediaPlayer) {
            stopRequested = true
            setState(PlaybackState.ERROR)
            val failure = PlaybackResult.Failure(SafeCode.PLAYBACK_FAILED, PlaybackErrorKind.DECODE_ERROR)
            dispatch { it.onError(failure) }
        }
        override fun timeChanged(mediaPlayer: MediaPlayer, newTime: Long) = emitProgress()
        override fun lengthChanged(mediaPlayer: MediaPlayer, newLength: Long) = emitProgress()
    }

    init {
        val resolvedVlcDir = vlcDir ?: System.getenv("M09_VLC_DIR")
        if (!resolvedVlcDir.isNullOrBlank()) {
            val runtime = File(resolvedVlcDir)
            if (System.getProperty("jna.library.path").isNullOrBlank()) {
                System.setProperty("jna.library.path", runtime.absolutePath)
            }
            factory = MediaPlayerFactory(
                "--no-video",
                "--aout=mmdevice",
                "--quiet"
            )
        } else {
            factory = MediaPlayerFactory("--no-video", "--aout=mmdevice", "--quiet")
        }
        player = factory.mediaPlayers().newMediaPlayer()
        player.events().addMediaPlayerEventListener(eventListener)
        player.audio().setMute(false)
        player.audio().setVolume(100)
    }

    override fun prepare(media: PlaybackMedia): PlaybackResult<Unit> {
        if (released) return failure(SafeCode.INPUT_INVALID, PlaybackErrorKind.RELEASED)
        if (media.sourceType != MediaSourceType.LOCAL_FILE) {
            return failure(SafeCode.PLAYBACK_UNAVAILABLE, PlaybackErrorKind.SOURCE_UNSUPPORTED)
        }
        val path = media.localPath() ?: return failure(SafeCode.PLAYBACK_UNAVAILABLE, PlaybackErrorKind.SOURCE_NOT_FOUND)
        if (!File(path).isFile) return failure(SafeCode.PLAYBACK_UNAVAILABLE, PlaybackErrorKind.SOURCE_NOT_FOUND)
        stopRequested = false
        setState(PlaybackState.PREPARING)
        return try {
            if (player.media().prepare(path)) {
                setState(PlaybackState.READY)
                PlaybackResult.Success(Unit)
            } else {
                setState(PlaybackState.ERROR)
                failure(SafeCode.PLAYBACK_FAILED, PlaybackErrorKind.SOURCE_UNSUPPORTED)
            }
        } catch (_: Exception) {
            setState(PlaybackState.ERROR)
            failure(SafeCode.PLAYBACK_FAILED, PlaybackErrorKind.DECODE_ERROR)
        }
    }

    override fun play(): PlaybackResult<Unit> {
        if (released) return failure(SafeCode.INPUT_INVALID, PlaybackErrorKind.RELEASED)
        if (!hasPreparedMedia()) return failure(SafeCode.INPUT_INVALID, PlaybackErrorKind.INVALID_STATE)
        stopRequested = false
        if (currentState == PlaybackState.COMPLETED) player.controls().setTime(0)
        player.controls().play()
        setState(PlaybackState.PLAYING)
        return PlaybackResult.Success(Unit)
    }

    override fun pause(): PlaybackResult<Unit> {
        if (released) return failure(SafeCode.INPUT_INVALID, PlaybackErrorKind.RELEASED)
        if (currentState != PlaybackState.PLAYING && currentState != PlaybackState.BUFFERING) {
            return failure(SafeCode.INPUT_INVALID, PlaybackErrorKind.INVALID_STATE)
        }
        player.controls().setPause(true)
        setState(PlaybackState.PAUSED)
        return PlaybackResult.Success(Unit)
    }

    override fun resume(): PlaybackResult<Unit> {
        if (released) return failure(SafeCode.INPUT_INVALID, PlaybackErrorKind.RELEASED)
        if (currentState != PlaybackState.PAUSED) {
            return failure(SafeCode.INPUT_INVALID, PlaybackErrorKind.INVALID_STATE)
        }
        stopRequested = false
        player.controls().setPause(false)
        setState(PlaybackState.PLAYING)
        return PlaybackResult.Success(Unit)
    }

    override fun stop(): PlaybackResult<Unit> {
        if (released) return failure(SafeCode.INPUT_INVALID, PlaybackErrorKind.RELEASED)
        if (!hasPreparedMedia()) return failure(SafeCode.INPUT_INVALID, PlaybackErrorKind.INVALID_STATE)
        if (currentState == PlaybackState.STOPPED) return PlaybackResult.Success(Unit)
        stopRequested = true
        // libvlc_media_player_stop is synchronous and can block indefinitely
        // while a stream is still opening; pause and rewind instead. The native
        // stop is still performed during release.
        player.controls().setPause(true)
        player.controls().setTime(0)
        setState(PlaybackState.STOPPED)
        emitProgress()
        return PlaybackResult.Success(Unit)
    }

    override fun seekTo(positionMs: Long): PlaybackResult<Unit> {
        if (released) return failure(SafeCode.INPUT_INVALID, PlaybackErrorKind.RELEASED)
        if (positionMs < 0 || !hasPreparedMedia()) {
            return failure(SafeCode.INPUT_INVALID, PlaybackErrorKind.INVALID_STATE)
        }
        player.controls().setTime(positionMs)
        emitProgress()
        return PlaybackResult.Success(Unit)
    }

    override fun setVolume(volume: Float): PlaybackResult<Unit> {
        if (released) return failure(SafeCode.INPUT_INVALID, PlaybackErrorKind.RELEASED)
        if (volume !in 0f..1f) return failure(SafeCode.INPUT_INVALID, PlaybackErrorKind.INVALID_STATE)
        player.audio().setVolume((volume * 100).roundToInt().coerceIn(0, 100))
        return PlaybackResult.Success(Unit)
    }

    override fun setMuted(muted: Boolean): PlaybackResult<Unit> {
        if (released) return failure(SafeCode.INPUT_INVALID, PlaybackErrorKind.RELEASED)
        player.audio().setMute(muted)
        return PlaybackResult.Success(Unit)
    }

    override fun setPlaybackSpeed(speed: Float): PlaybackResult<Unit> {
        if (released) return failure(SafeCode.INPUT_INVALID, PlaybackErrorKind.RELEASED)
        if (speed !in 0.25f..4f) return failure(SafeCode.INPUT_INVALID, PlaybackErrorKind.INVALID_STATE)
        player.controls().setRate(speed)
        lastSpeed = speed
        return PlaybackResult.Success(Unit)
    }

    override fun state(): PlaybackState = currentState

    override fun progress(): PlaybackProgress {
        val time = if (released) 0 else player.status().time().coerceAtLeast(0)
        val length = if (released) 0 else player.status().length()
        return PlaybackProgress(
            positionMs = time,
            durationMs = length.takeIf { it > 0 },
            bufferedPositionMs = null,
            isPlaying = !released &&
                currentState !in setOf(
                    PlaybackState.PAUSED,
                    PlaybackState.STOPPED,
                    PlaybackState.COMPLETED,
                    PlaybackState.ERROR,
                    PlaybackState.RELEASED
                ) &&
                player.status().isPlaying(),
            speed = lastSpeed,
            updatedAtEpochMillis = System.currentTimeMillis()
        )
    }

    override fun capabilities(): PlaybackCapabilities = PlaybackCapabilities(
        seek = true,
        volume = true,
        speed = true,
        outputDeviceSelection = true,
        bufferReporting = false
    )

    override fun outputDevices(): PlaybackResult<List<PlaybackDevice>> {
        if (released) return failure(SafeCode.INPUT_INVALID, PlaybackErrorKind.RELEASED)
        return try {
            val devices = player.audio().outputDevices().map {
                PlaybackDevice(it.deviceId, it.longName)
            }
            PlaybackResult.Success(devices)
        } catch (_: Exception) {
            failure(SafeCode.PLAYBACK_UNAVAILABLE, PlaybackErrorKind.AUDIO_OUTPUT_ERROR)
        }
    }

    override fun setOutputDevice(deviceId: String): PlaybackResult<Unit> {
        if (released) return failure(SafeCode.INPUT_INVALID, PlaybackErrorKind.RELEASED)
        val devicesResult = outputDevices()
        if (devicesResult is PlaybackResult.Failure) return devicesResult
        val devices = (devicesResult as PlaybackResult.Success).value
        val target = devices.firstOrNull { it.id == deviceId }
            ?: return failure(SafeCode.PLAYBACK_UNAVAILABLE, PlaybackErrorKind.AUDIO_OUTPUT_ERROR)
        return try {
            player.audio().setOutputDevice(target.id, target.name)
            PlaybackResult.Success(Unit)
        } catch (_: Exception) {
            failure(SafeCode.PLAYBACK_UNAVAILABLE, PlaybackErrorKind.AUDIO_OUTPUT_ERROR)
        }
    }

    override fun addListener(listener: PlaybackListener): PlaybackResult<Unit> {
        if (released) return failure(SafeCode.INPUT_INVALID, PlaybackErrorKind.RELEASED)
        listeners += listener
        return PlaybackResult.Success(Unit)
    }

    override fun removeListener(listener: PlaybackListener): PlaybackResult<Unit> {
        listeners -= listener
        return PlaybackResult.Success(Unit)
    }

    override fun release(): PlaybackResult<Unit> {
        if (released) return PlaybackResult.Success(Unit)
        released = true
        currentState = PlaybackState.RELEASED
        listeners.clear()
        callbackExecutor.shutdownNow()
        return try {
            player.events().removeMediaPlayerEventListener(eventListener)
            player.controls().setPause(true)
            player.controls().stop()
            player.release()
            factory.release()
            PlaybackResult.Success(Unit)
        } catch (_: Exception) {
            failure(SafeCode.PLAYBACK_FAILED, PlaybackErrorKind.RELEASE_FAILED)
        }
    }

    private fun setState(state: PlaybackState) {
        if (released && state != PlaybackState.RELEASED) return
        currentState = state
        dispatch { listener -> listener.onStateChanged(state) }
        emitProgress()
    }

    private fun emitProgress() {
        if (released) return
        val snapshot = progress()
        dispatch { listener -> listener.onProgress(snapshot) }
    }

    private fun dispatch(action: (PlaybackListener) -> Unit) {
        if (released || callbackExecutor.isShutdown) return
        try {
            callbackExecutor.execute {
                if (released) return@execute
                listeners.forEach { listener ->
                    try {
                        action(listener)
                    } catch (_: Exception) {
                        // A faulty listener must not break player event dispatch.
                    }
                }
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            // Release raced with an event callback.
        }
    }

    private fun hasPreparedMedia(): Boolean =
        currentState in setOf(
            PlaybackState.READY,
            PlaybackState.PLAYING,
            PlaybackState.PAUSED,
            PlaybackState.BUFFERING,
            PlaybackState.STOPPED,
            PlaybackState.COMPLETED
        )

    private fun failure(code: SafeCode, kind: PlaybackErrorKind): PlaybackResult.Failure =
        PlaybackResult.Failure(code, kind)
}
