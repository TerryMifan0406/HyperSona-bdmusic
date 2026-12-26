package com.musicfusion.playback.android

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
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
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

private fun buildPlayerOnMain(context: Context, mainHandler: Handler): ExoPlayer {
    fun build(): ExoPlayer = ExoPlayer.Builder(context).build().apply {
        setAudioAttributes(
            AudioAttributes.Builder()
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .setUsage(C.USAGE_MEDIA)
                .build(),
            true
        )
    }
    if (Looper.myLooper() == Looper.getMainLooper()) return build()
    val result = AtomicReference<ExoPlayer>()
    val error = AtomicReference<Throwable>()
    val latch = CountDownLatch(1)
    mainHandler.post {
        try {
            result.set(build())
        } catch (t: Throwable) {
            error.set(t)
        } finally {
            latch.countDown()
        }
    }
    if (!latch.await(5, TimeUnit.SECONDS)) {
        throw IllegalStateException("Timed out creating Media3 player on main thread")
    }
    error.get()?.let { throw it }
    return result.get() ?: throw IllegalStateException("Media3 player was not created")
}

/**
 * Android Media3 production adapter. Player access is serialized on the main
 * thread; callbacks are dispatched from Media3's application looper.
 */
class Media3PlaybackEngine(private val context: Context) : PlaybackEngine {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val player: ExoPlayer = buildPlayerOnMain(context, mainHandler)
    private val listeners = CopyOnWriteArrayList<PlaybackListener>()
    @Volatile private var currentState: PlaybackState = PlaybackState.IDLE
    @Volatile private var released = false
    @Volatile private var lastVolume: Float = 1f
    @Volatile private var lastSpeed: Float = 1f

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (released) return
            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    if (currentState == PlaybackState.PLAYING) setState(PlaybackState.BUFFERING)
                }
                Player.STATE_READY -> {
                    if (currentState != PlaybackState.PLAYING && currentState != PlaybackState.PAUSED) {
                        setState(PlaybackState.READY)
                    }
                }
                Player.STATE_ENDED -> setState(PlaybackState.COMPLETED)
                Player.STATE_IDLE -> {
                    if (currentState != PlaybackState.RELEASED && currentState != PlaybackState.STOPPED) {
                        setState(PlaybackState.IDLE)
                    }
                }
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (released) return
            if (isPlaying) {
                setState(PlaybackState.PLAYING)
            } else if (currentState == PlaybackState.PLAYING) {
                setState(PlaybackState.PAUSED)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            if (released) return
            setState(PlaybackState.ERROR)
            val failure = PlaybackResult.Failure(SafeCode.PLAYBACK_FAILED, PlaybackErrorKind.DECODE_ERROR)
            dispatch { it.onError(failure) }
        }
    }

    init {
        onMain { player.addListener(playerListener) }
    }

    override fun prepare(media: PlaybackMedia): PlaybackResult<Unit> = onMain {
        if (released) return@onMain failure(SafeCode.INPUT_INVALID, PlaybackErrorKind.RELEASED)
        val uri = when (media.sourceType) {
            MediaSourceType.LOCAL_FILE -> {
                val path = media.localPath()
                    ?: return@onMain failure(
                        SafeCode.PLAYBACK_UNAVAILABLE,
                        PlaybackErrorKind.SOURCE_NOT_FOUND
                    )
                val file = File(path)
                if (!file.isFile) {
                    return@onMain failure(
                        SafeCode.PLAYBACK_UNAVAILABLE,
                        PlaybackErrorKind.SOURCE_NOT_FOUND
                    )
                }
                Uri.fromFile(file)
            }
            MediaSourceType.REMOTE_URL -> {
                val remote = media.remoteAddress()
                    ?: return@onMain failure(
                        SafeCode.PLAYBACK_UNAVAILABLE,
                        PlaybackErrorKind.SOURCE_NOT_FOUND
                    )
                val parsed = Uri.parse(remote)
                if (
                    !parsed.scheme.equals("https", ignoreCase = true) &&
                    !parsed.scheme.equals("http", ignoreCase = true)
                ) {
                    return@onMain failure(
                        SafeCode.PLAYBACK_UNAVAILABLE,
                        PlaybackErrorKind.SOURCE_UNSUPPORTED
                    )
                }
                parsed
            }
            MediaSourceType.UNKNOWN ->
                return@onMain failure(
                    SafeCode.PLAYBACK_UNAVAILABLE,
                    PlaybackErrorKind.SOURCE_UNSUPPORTED
                )
        }
        return@onMain try {
            // 切歌/重试前先暂停，清掉上一首的 playWhenReady 与可能残留的音频焦点抑制状态；
            // 再显式重置新 MediaItem 并 seekTo(0)，避免新歌沿用上一首的播放位置。
            player.pause()
            player.setMediaItem(MediaItem.fromUri(uri), true)
            player.seekTo(0)
            setState(PlaybackState.PREPARING)
            player.prepare()
            PlaybackResult.Success(Unit)
        } catch (_: Exception) {
            setState(PlaybackState.ERROR)
            failure(SafeCode.PLAYBACK_FAILED, PlaybackErrorKind.DECODE_ERROR)
        }
    }

    override fun play(): PlaybackResult<Unit> = onMain {
        guardReleased() ?: run {
            if (!hasPreparedMedia()) {
                failure(SafeCode.INPUT_INVALID, PlaybackErrorKind.INVALID_STATE)
            } else {
                if (currentState == PlaybackState.COMPLETED) player.seekTo(0)
                player.play()
                setState(PlaybackState.PLAYING)
                PlaybackResult.Success(Unit)
            }
        }
    }

    override fun pause(): PlaybackResult<Unit> = onMain {
        guardReleased() ?: run {
            if (!hasPreparedMedia()) {
                failure(SafeCode.INPUT_INVALID, PlaybackErrorKind.INVALID_STATE)
            } else {
                player.pause()
                setState(PlaybackState.PAUSED)
                PlaybackResult.Success(Unit)
            }
        }
    }

    override fun resume(): PlaybackResult<Unit> = onMain {
        guardReleased() ?: run {
            if (currentState != PlaybackState.PAUSED) {
                failure(SafeCode.INPUT_INVALID, PlaybackErrorKind.INVALID_STATE)
            } else {
                player.play()
                setState(PlaybackState.PLAYING)
                PlaybackResult.Success(Unit)
            }
        }
    }

    override fun stop(): PlaybackResult<Unit> = onMain {
        guardReleased() ?: run {
            if (!hasPreparedMedia()) {
                failure(SafeCode.INPUT_INVALID, PlaybackErrorKind.INVALID_STATE)
            } else {
                player.stop()
                setState(PlaybackState.STOPPED)
                PlaybackResult.Success(Unit)
            }
        }
    }

    override fun seekTo(positionMs: Long): PlaybackResult<Unit> = onMain {
        if (positionMs < 0) return@onMain failure(SafeCode.INPUT_INVALID, PlaybackErrorKind.INVALID_STATE)
        guardReleased() ?: run {
            if (!hasPreparedMedia()) {
                failure(SafeCode.INPUT_INVALID, PlaybackErrorKind.INVALID_STATE)
            } else {
                player.seekTo(positionMs)
                emitProgress()
                PlaybackResult.Success(Unit)
            }
        }
    }

    override fun setVolume(volume: Float): PlaybackResult<Unit> = onMain {
        if (volume !in 0f..1f) return@onMain failure(SafeCode.INPUT_INVALID, PlaybackErrorKind.INVALID_STATE)
        guardReleased() ?: run {
            lastVolume = volume
            player.volume = volume
            PlaybackResult.Success(Unit)
        }
    }

    override fun setMuted(muted: Boolean): PlaybackResult<Unit> = onMain {
        guardReleased() ?: run {
            player.volume = if (muted) 0f else lastVolume
            PlaybackResult.Success(Unit)
        }
    }

    override fun setPlaybackSpeed(speed: Float): PlaybackResult<Unit> = onMain {
        if (speed !in 0.25f..4f) return@onMain failure(SafeCode.INPUT_INVALID, PlaybackErrorKind.INVALID_STATE)
        guardReleased() ?: run {
            lastSpeed = speed
            player.playbackParameters = PlaybackParameters(speed)
            emitProgress()
            PlaybackResult.Success(Unit)
        }
    }

    override fun state(): PlaybackState = currentState

    override fun progress(): PlaybackProgress {
        if (released) return emptyProgress()
        if (Looper.myLooper() == Looper.getMainLooper()) return progressOnMain()
        val result = AtomicReference<PlaybackProgress?>()
        val latch = CountDownLatch(1)
        mainHandler.post {
            try {
                result.set(progressOnMain())
            } finally {
                latch.countDown()
            }
        }
        return if (latch.await(5, TimeUnit.SECONDS)) result.get() ?: emptyProgress() else emptyProgress()
    }

    private fun progressOnMain(): PlaybackProgress {
        if (released) return emptyProgress()
        val position = player.currentPosition.coerceAtLeast(0)
        val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0 }
        return PlaybackProgress(
            positionMs = position,
            durationMs = duration,
            bufferedPositionMs = player.bufferedPosition.coerceAtLeast(0),
            isPlaying = player.isPlaying,
            speed = lastSpeed,
            updatedAtEpochMillis = System.currentTimeMillis()
        )
    }

    private fun emptyProgress(): PlaybackProgress = PlaybackProgress(
        positionMs = 0,
        durationMs = null,
        bufferedPositionMs = null,
        isPlaying = false,
        speed = lastSpeed,
        updatedAtEpochMillis = System.currentTimeMillis()
    )

    override fun capabilities(): PlaybackCapabilities = PlaybackCapabilities(
        seek = true,
        volume = true,
        speed = true,
        outputDeviceSelection = false,
        bufferReporting = true
    )

    override fun outputDevices(): PlaybackResult<List<PlaybackDevice>> =
        failure(SafeCode.PLAYBACK_UNAVAILABLE, PlaybackErrorKind.UNSUPPORTED)

    override fun setOutputDevice(deviceId: String): PlaybackResult<Unit> =
        failure(SafeCode.PLAYBACK_UNAVAILABLE, PlaybackErrorKind.UNSUPPORTED)

    override fun addListener(listener: PlaybackListener): PlaybackResult<Unit> {
        if (released) return failure(SafeCode.INPUT_INVALID, PlaybackErrorKind.RELEASED)
        listeners += listener
        return PlaybackResult.Success(Unit)
    }

    override fun removeListener(listener: PlaybackListener): PlaybackResult<Unit> {
        listeners -= listener
        return PlaybackResult.Success(Unit)
    }

    override fun release(): PlaybackResult<Unit> = onMain {
        if (released) return@onMain PlaybackResult.Success(Unit)
        released = true
        currentState = PlaybackState.RELEASED
        listeners.clear()
        player.removeListener(playerListener)
        player.release()
        PlaybackResult.Success(Unit)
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
        listeners.forEach { listener ->
            try {
                action(listener)
            } catch (_: Exception) {
                // A faulty listener must not break player event dispatch.
            }
        }
    }

    private fun hasPreparedMedia(): Boolean =
        currentState in setOf(
            PlaybackState.PREPARING,
            PlaybackState.READY,
            PlaybackState.PLAYING,
            PlaybackState.PAUSED,
            PlaybackState.BUFFERING,
            PlaybackState.STOPPED,
            PlaybackState.COMPLETED
        )

    private fun guardReleased(): PlaybackResult.Failure? =
        if (released) failure(SafeCode.INPUT_INVALID, PlaybackErrorKind.RELEASED) else null

    private fun failure(code: SafeCode, kind: PlaybackErrorKind): PlaybackResult.Failure =
        PlaybackResult.Failure(code, kind)

    private fun <T> onMain(block: () -> T): T {
        if (Looper.myLooper() == Looper.getMainLooper()) return block()
        val result = AtomicReference<T>()
        val error = AtomicReference<Throwable>()
        val latch = CountDownLatch(1)
        mainHandler.post {
            try {
                result.set(block())
            } catch (t: Throwable) {
                error.set(t)
            } finally {
                latch.countDown()
            }
        }
        if (!latch.await(5, TimeUnit.SECONDS)) {
            @Suppress("UNCHECKED_CAST")
            return failure(SafeCode.PLAYBACK_FAILED, PlaybackErrorKind.UNKNOWN) as T
        }
        error.get()?.let { throw it }
        return result.get()
    }
}
