package com.musicfusion.playback.api

import com.musicfusion.core.model.SafeCode

enum class PlaybackState {
    IDLE,
    INITIALIZING,
    PREPARING,
    READY,
    PLAYING,
    PAUSED,
    BUFFERING,
    STOPPED,
    COMPLETED,
    ERROR,
    RELEASED
}

enum class PlaybackErrorKind {
    INVALID_STATE,
    UNSUPPORTED,
    SOURCE_NOT_FOUND,
    SOURCE_UNSUPPORTED,
    DECODE_ERROR,
    AUDIO_OUTPUT_ERROR,
    RELEASED,
    RELEASE_FAILED,
    UNKNOWN
}

sealed interface PlaybackResult<out T> {
    class Success<T>(val value: T) : PlaybackResult<T>
    class Failure(
        val code: SafeCode,
        val kind: PlaybackErrorKind
    ) : PlaybackResult<Nothing> {
        fun safeString(): String = "PlaybackFailure(code=$code,kind=$kind)"
        override fun toString(): String = safeString()
    }
}

enum class MediaSourceType {
    LOCAL_FILE,
    REMOTE_URL,
    UNKNOWN
}

class PlaybackMedia(
    val id: String,
    val title: String,
    val artist: String? = null,
    val album: String? = null,
    val durationMs: Long? = null,
    val mimeType: String? = null,
    val sourceType: MediaSourceType = MediaSourceType.UNKNOWN,
    private val localFilePath: String? = null,
    private val remoteUrl: String? = null
) {
    init {
        require(id.isNotBlank()) { "media id required" }
        require(title.isNotEmpty()) { "media title required" }
        require(durationMs == null || durationMs >= 0) { "invalid duration" }
        require(sourceType != MediaSourceType.LOCAL_FILE || localFilePath != null) { "local path required" }
        require(sourceType != MediaSourceType.REMOTE_URL || remoteUrl != null) { "remote url required" }
    }

    fun localPath(): String? = localFilePath
    fun remoteAddress(): String? = remoteUrl

    fun safeString(): String =
        "PlaybackMedia(id=$id,titleLength=${title.length},sourceType=$sourceType)"

    override fun toString(): String = safeString()
}

class PlaybackProgress(
    val positionMs: Long,
    val durationMs: Long?,
    val bufferedPositionMs: Long?,
    val isPlaying: Boolean,
    val speed: Float,
    val updatedAtEpochMillis: Long
) {
    init {
        require(positionMs >= 0) { "position must be >= 0" }
        require(durationMs == null || durationMs >= 0) { "duration must be >= 0" }
        require(bufferedPositionMs == null || bufferedPositionMs >= 0) { "buffer must be >= 0" }
        require(speed > 0f) { "speed must be > 0" }
    }

    fun safeString(): String =
        "PlaybackProgress(position=$positionMs,duration=${durationMs ?: "none"}," +
            "buffered=${bufferedPositionMs ?: "none"},playing=$isPlaying,speed=$speed)"
    override fun toString(): String = safeString()
}

class PlaybackCapabilities(
    val seek: Boolean,
    val volume: Boolean,
    val speed: Boolean,
    val outputDeviceSelection: Boolean,
    val bufferReporting: Boolean
) {
    fun safeString(): String =
        "PlaybackCapabilities(seek=$seek,volume=$volume,speed=$speed," +
            "outputDeviceSelection=$outputDeviceSelection,bufferReporting=$bufferReporting)"
    override fun toString(): String = safeString()
}

class PlaybackDevice(val id: String, val name: String) {
    fun safeString(): String = "PlaybackDevice(idLength=${id.length},nameLength=${name.length})"
    override fun toString(): String = safeString()
}

interface PlaybackListener {
    fun onStateChanged(state: PlaybackState) {}
    fun onProgress(progress: PlaybackProgress) {}
    fun onError(error: PlaybackResult.Failure) {}
    fun onOutputDevicesChanged(devices: List<PlaybackDevice>) {}
}

interface PlaybackEngine {
    fun prepare(media: PlaybackMedia): PlaybackResult<Unit>
    fun play(): PlaybackResult<Unit>
    fun pause(): PlaybackResult<Unit>
    fun resume(): PlaybackResult<Unit>
    fun stop(): PlaybackResult<Unit>
    fun seekTo(positionMs: Long): PlaybackResult<Unit>
    fun setVolume(volume: Float): PlaybackResult<Unit>
    fun setMuted(muted: Boolean): PlaybackResult<Unit>
    fun setPlaybackSpeed(speed: Float): PlaybackResult<Unit>
    fun state(): PlaybackState
    fun progress(): PlaybackProgress
    fun capabilities(): PlaybackCapabilities
    fun outputDevices(): PlaybackResult<List<PlaybackDevice>>
    fun setOutputDevice(deviceId: String): PlaybackResult<Unit>
    fun addListener(listener: PlaybackListener): PlaybackResult<Unit>
    fun removeListener(listener: PlaybackListener): PlaybackResult<Unit>
    fun release(): PlaybackResult<Unit>
}
