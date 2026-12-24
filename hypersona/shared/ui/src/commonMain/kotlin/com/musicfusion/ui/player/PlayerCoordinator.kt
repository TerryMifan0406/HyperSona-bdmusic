package com.musicfusion.ui.player

import com.musicfusion.playback.api.PlaybackEngine
import com.musicfusion.playback.api.PlaybackErrorKind
import com.musicfusion.playback.api.PlaybackListener
import com.musicfusion.playback.api.PlaybackMedia
import com.musicfusion.playback.api.PlaybackProgress
import com.musicfusion.playback.api.PlaybackResult
import com.musicfusion.playback.api.PlaybackState
import com.musicfusion.ui.library.LocalLibraryRepository
import com.musicfusion.ui.lyrics.Lyrics
import com.musicfusion.ui.lyrics.LyricsTimeline
import com.musicfusion.ui.model.PlayerUiState
import com.musicfusion.ui.model.RepeatMode
import com.musicfusion.ui.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

sealed interface RemoteMediaResolution {
    class Ready(val media: PlaybackMedia) : RemoteMediaResolution
    class Failure(val userMessage: String) : RemoteMediaResolution
    class RetryableFailure(val userMessage: String) : RemoteMediaResolution
}

class PlayerCoordinator(
    private val engine: PlaybackEngine?,
    val library: LocalLibraryRepository,
    private val remoteMediaResolver: (suspend (Track) -> RemoteMediaResolution)? = null
) : PlaybackListener {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow(initialState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private var lyrics: Lyrics? = null
    private var timeline: LyricsTimeline? = null
    private var lastUiProgressAt = 0L
    private var playRequestGeneration = 0L
    private var released = false

    init {
        engine?.let {
            it.addListener(this)
            val devices = when (val result = it.outputDevices()) {
                is PlaybackResult.Success -> result.value
                is PlaybackResult.Failure -> emptyList()
            }
            _state.update { current ->
                current.copy(
                    capabilities = it.capabilities(),
                    outputDevices = devices,
                    engineAvailable = true
                )
            }
            syncEngineState()
            scope.launch {
                while (!released) {
                    delay(250)
                    if (_state.value.playbackState == PlaybackState.PLAYING) {
                        val progress = runCatching { it.progress() }.getOrNull()
                        if (progress != null) onProgress(progress)
                    }
                }
            }
        }
    }

    private fun initialState(): PlayerUiState = PlayerUiState(
        engineAvailable = engine != null,
        message = if (engine == null) "播放引擎不可用：需要外部 VLC 运行时" else null,
        capabilities = engine?.capabilities()
            ?: com.musicfusion.playback.api.PlaybackCapabilities(false, false, false, false, false)
    )

    fun playTrack(track: Track, queue: List<Track> = listOf(track), startIndex: Int = 0) {
        if (released) return
        val playbackEngine = engine
        if (playbackEngine == null) {
            setError(PlaybackErrorKind.UNSUPPORTED, "播放引擎不可用")
            return
        }
        val generation = ++playRequestGeneration
        val resolvedQueue = if (queue.any { it.id == track.id }) queue else queue + track
        val index = resolvedQueue.indexOfFirst { it.id == track.id }.takeIf { it >= 0 } ?: startIndex
        val media = library.playbackMedia(track.id)
        if (media != null) {
            startPlayback(track, resolvedQueue, index, media)
            return
        }

        val resolver = remoteMediaResolver
        if (resolver == null) {
            setError(PlaybackErrorKind.SOURCE_NOT_FOUND, "无法读取本地文件")
            return
        }

        // Never leave the previous track audible while a new remote source is
        // unresolved. Otherwise engine progress callbacks can make the new
        // (failed) track look as if it is playing.
        playbackEngine.stop()
        loadLyrics(track.id)
        _state.update {
            it.copy(
                currentTrack = track,
                queue = resolvedQueue,
                queueIndex = index.coerceIn(0, (resolvedQueue.size - 1).coerceAtLeast(0)),
                positionMs = 0L,
                durationMs = track.durationMs.takeIf { value -> value > 0 },
                bufferedPositionMs = null,
                isPlaying = false,
                playbackState = com.musicfusion.playback.api.PlaybackState.BUFFERING,
                errorKind = null,
                message = "正在获取在线音源…",
                currentLyricIndex = -1
            )
        }
        scope.launch {
            var attempt = 1
            while (attempt <= REMOTE_RESOLVE_ATTEMPTS) {
                val resolved = runCatching { resolver(track) }.getOrElse {
                    RemoteMediaResolution.Failure("在线音源解析异常")
                }
                if (released || generation != playRequestGeneration) return@launch
                when (resolved) {
                    is RemoteMediaResolution.Ready -> {
                        startPlayback(track, resolvedQueue, index, resolved.media)
                        return@launch
                    }
                    is RemoteMediaResolution.Failure -> {
                        setError(PlaybackErrorKind.SOURCE_NOT_FOUND, resolved.userMessage)
                        return@launch
                    }
                    is RemoteMediaResolution.RetryableFailure -> {
                        if (attempt >= REMOTE_RESOLVE_ATTEMPTS) {
                            setError(PlaybackErrorKind.SOURCE_NOT_FOUND, resolved.userMessage)
                            return@launch
                        }
                        _state.update {
                            it.copy(
                                message = "正在重新获取在线音源（${attempt + 1}/$REMOTE_RESOLVE_ATTEMPTS）…"
                            )
                        }
                        delay(REMOTE_RETRY_DELAY_MS * attempt)
                    }
                }
                attempt++
            }
        }
    }

    private fun startPlayback(
        track: Track,
        resolvedQueue: List<Track>,
        index: Int,
        media: PlaybackMedia
    ) {
        val playbackEngine = engine ?: return
        loadLyrics(track.id)
        _state.update {
            it.copy(
                currentTrack = track,
                queue = resolvedQueue,
                queueIndex = index.coerceIn(0, (resolvedQueue.size - 1).coerceAtLeast(0)),
                positionMs = 0L,
                durationMs = track.durationMs.takeIf { value -> value > 0 },
                bufferedPositionMs = null,
                isPlaying = false,
                errorKind = null,
                message = null,
                currentLyricIndex = -1
            )
        }
        when (val result = playbackEngine.prepare(media)) {
            is PlaybackResult.Failure -> {
                setError(result.kind, "无法准备音频")
                return
            }
            is PlaybackResult.Success -> Unit
        }
        when (val result = playbackEngine.play()) {
            is PlaybackResult.Failure -> setError(result.kind, "播放失败")
            is PlaybackResult.Success -> {
                _state.update { it.copy(playbackState = PlaybackState.PLAYING, isPlaying = true) }
                scope.launch { library.recordPlayed(track) }
            }
        }
    }

    fun playQueue(tracks: List<Track>, startIndex: Int = 0) {
        val target = tracks.getOrNull(startIndex.coerceIn(0, (tracks.size - 1).coerceAtLeast(0)))
            ?: return
        playTrack(target, tracks, startIndex)
    }

    fun playPlaylist(tracks: List<Track>) = playQueue(tracks, 0)

    fun play() {
        if (_state.value.playbackState != PlaybackState.PLAYING && _state.value.playbackState != PlaybackState.BUFFERING) {
            togglePlayPause()
        }
    }

    fun pause() {
        if (_state.value.playbackState == PlaybackState.PLAYING || _state.value.playbackState == PlaybackState.BUFFERING) {
            togglePlayPause()
        }
    }

    fun togglePlayPause() {
        val playbackEngine = engine ?: return
        if (released) return
        when (_state.value.playbackState) {
            PlaybackState.PLAYING, PlaybackState.BUFFERING -> {
                if (playbackEngine.pause() is PlaybackResult.Failure) {
                    setError(PlaybackErrorKind.INVALID_STATE, "暂停失败")
                }
            }
            PlaybackState.PAUSED -> {
                if (playbackEngine.resume() is PlaybackResult.Failure) {
                    setError(PlaybackErrorKind.INVALID_STATE, "恢复播放失败")
                }
            }
            PlaybackState.READY, PlaybackState.STOPPED, PlaybackState.COMPLETED -> {
                if (_state.value.playbackState == PlaybackState.COMPLETED) playbackEngine.seekTo(0)
                if (playbackEngine.play() is PlaybackResult.Failure) {
                    setError(PlaybackErrorKind.INVALID_STATE, "播放失败")
                }
            }
            else -> Unit
        }
    }

    fun next() {
        if (released) return
        val current = _state.value
        if (current.queue.isEmpty()) return
        if (current.queue.size == 1) {
            playAt(0, restart = true)
            return
        }
        val nextIndex = when {
            current.shuffle -> otherRandomIndex(current.queueIndex, current.queue.size)
            current.queueIndex < current.queue.lastIndex -> current.queueIndex + 1
            current.repeatMode == RepeatMode.ALL -> 0
            else -> return
        }
        playAt(nextIndex)
    }

    fun previous() {
        if (released) return
        val current = _state.value
        if (current.queue.isEmpty()) return
        if (current.positionMs > 3_000L) {
            seekTo(0)
            return
        }
        val previousIndex = when {
            current.shuffle -> otherRandomIndex(current.queueIndex, current.queue.size)
            current.queueIndex > 0 -> current.queueIndex - 1
            current.repeatMode == RepeatMode.ALL -> current.queue.lastIndex
            else -> return
        }
        playAt(previousIndex)
    }

    fun seekTo(positionMs: Long) {
        seekToWithResult(positionMs)
    }

    fun seekToWithResult(positionMs: Long): Boolean {
        if (released) return false
        val safePosition = positionMs.coerceAtLeast(0)
        return when (val result = engine?.seekTo(safePosition)) {
            is PlaybackResult.Failure -> {
                setError(result.kind, "跳转失败")
                false
            }
            is PlaybackResult.Success -> {
                _state.update {
                    it.copy(
                        positionMs = safePosition,
                        currentLyricIndex = timeline?.currentLineIndex(safePosition) ?: -1
                    )
                }
                true
            }
            null -> false
        }
    }

    fun setVolume(volume: Float) {
        if (released) return
        val safe = volume.coerceIn(0f, 1f)
        when (val result = engine?.setVolume(safe)) {
            is PlaybackResult.Failure -> setError(result.kind, "音量设置失败")
            is PlaybackResult.Success -> _state.update { it.copy(volume = safe, muted = false) }
            null -> Unit
        }
    }

    fun toggleMute() {
        if (released) return
        val muted = !_state.value.muted
        when (val result = engine?.setMuted(muted)) {
            is PlaybackResult.Failure -> setError(result.kind, "静音设置失败")
            is PlaybackResult.Success -> _state.update { it.copy(muted = muted) }
            null -> Unit
        }
    }

    fun setSpeed(speed: Float) {
        if (released) return
        val safe = speed.coerceIn(0.25f, 4f)
        when (val result = engine?.setPlaybackSpeed(safe)) {
            is PlaybackResult.Failure -> setError(result.kind, "倍速设置失败")
            is PlaybackResult.Success -> _state.update { it.copy(speed = safe) }
            null -> Unit
        }
    }

    fun cycleRepeat() {
        val nextMode = when (_state.value.repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        _state.update { it.copy(repeatMode = nextMode) }
    }

    fun toggleShuffle() {
        _state.update { it.copy(shuffle = !it.shuffle) }
    }

    fun addToQueue(track: Track) {
        if (released) return
        _state.update { current ->
            if (current.queue.any { it.id == track.id }) current
            else current.copy(
                queue = current.queue + track,
                queueIndex = if (current.queue.isEmpty()) 0 else current.queueIndex
            )
        }
    }

    fun removeFromQueue(index: Int) {
        if (released) return
        _state.update { current ->
            if (index !in current.queue.indices) return@update current
            val queue = current.queue.toMutableList().apply { removeAt(index) }
            val newIndex = when {
                queue.isEmpty() -> -1
                index < current.queueIndex -> current.queueIndex - 1
                index == current.queueIndex -> index.coerceAtMost(queue.lastIndex)
                else -> current.queueIndex
            }
            current.copy(queue = queue, queueIndex = newIndex)
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        if (released) return
        _state.update { current ->
            if (fromIndex !in current.queue.indices || toIndex !in current.queue.indices) return@update current
            val queue = current.queue.toMutableList()
            val item = queue.removeAt(fromIndex)
            queue.add(toIndex, item)
            val newIndex = when {
                current.queueIndex == fromIndex -> toIndex
                fromIndex < current.queueIndex && toIndex >= current.queueIndex -> current.queueIndex - 1
                fromIndex > current.queueIndex && toIndex <= current.queueIndex -> current.queueIndex + 1
                else -> current.queueIndex
            }
            current.copy(queue = queue, queueIndex = newIndex)
        }
    }

    fun toggleFavorite(track: Track) {
        if (released) return
        scope.launch {
            library.toggleFavorite(track.id)
            val updated = library.track(track.id)
            _state.update { current ->
                if (current.currentTrack?.id == track.id && updated != null) {
                    current.copy(currentTrack = updated)
                } else current
            }
        }
    }

    fun refreshOutputDevices() {
        if (released) return
        val devices = when (val result = engine?.outputDevices()) {
            is PlaybackResult.Success -> result.value
            else -> emptyList()
        }
        _state.update { it.copy(outputDevices = devices) }
    }

    fun clearMessage() {
        _state.update { it.copy(message = null, errorKind = null) }
    }

    fun release() {
        if (released) return
        released = true
        engine?.removeListener(this)
        engine?.release()
        scope.cancel()
        _state.update {
            it.copy(
                engineAvailable = false,
                playbackState = PlaybackState.RELEASED,
                currentTrack = null,
                queue = emptyList(),
                queueIndex = -1,
                isPlaying = false,
                positionMs = 0,
                durationMs = null,
                currentLyricIndex = -1,
                message = null
            )
        }
    }

    override fun onStateChanged(state: PlaybackState) {
        if (released) return
        if (state == PlaybackState.COMPLETED) {
            handleCompletion()
            return
        }
        _state.update { it.copy(playbackState = state, isPlaying = state == PlaybackState.PLAYING) }
        if (state == PlaybackState.ERROR) setError(PlaybackErrorKind.DECODE_ERROR, "播放出错")
    }

    override fun onProgress(progress: PlaybackProgress) {
        if (released) return
        val now = progress.updatedAtEpochMillis
        val previous = _state.value.positionMs
        if (now - lastUiProgressAt < 200 && abs(progress.positionMs - previous) < 1_000) return
        lastUiProgressAt = now
        val lineIndex = timeline?.currentLineIndex(progress.positionMs) ?: -1
        _state.update {
            it.copy(
                positionMs = progress.positionMs,
                durationMs = progress.durationMs ?: it.durationMs,
                bufferedPositionMs = progress.bufferedPositionMs,
                isPlaying = progress.isPlaying,
                speed = progress.speed,
                playbackState = if (progress.isPlaying && it.playbackState != PlaybackState.PLAYING) {
                    PlaybackState.PLAYING
                } else it.playbackState,
                currentLyricIndex = lineIndex
            )
        }
    }

    override fun onError(error: PlaybackResult.Failure) {
        if (released) return
        _state.update { it.copy(errorKind = error.kind, message = "播放出错") }
    }

    private fun handleCompletion() {
        val current = _state.value
        when {
            current.repeatMode == RepeatMode.ONE -> {
                scope.launch {
                    engine?.seekTo(0)
                    engine?.play()
                    _state.update {
                        it.copy(playbackState = PlaybackState.PLAYING, isPlaying = true, positionMs = 0)
                    }
                }
            }
            current.queue.size > 1 -> {
                val nextIndex = if (current.shuffle) {
                    otherRandomIndex(current.queueIndex, current.queue.size)
                } else if (current.queueIndex < current.queue.lastIndex) {
                    current.queueIndex + 1
                } else if (current.repeatMode == RepeatMode.ALL) 0 else -1
                if (nextIndex >= 0) scope.launch { playAt(nextIndex) } else {
                    _state.update { it.copy(playbackState = PlaybackState.COMPLETED, isPlaying = false) }
                }
            }
            else -> _state.update {
                it.copy(playbackState = PlaybackState.COMPLETED, isPlaying = false)
            }
        }
    }

    private fun playAt(index: Int, restart: Boolean = false) {
        val current = _state.value
        val track = current.queue.getOrNull(index) ?: return
        if (!restart && current.currentTrack?.id == track.id && current.playbackState == PlaybackState.PLAYING) {
            return
        }
        playTrack(track, current.queue, index)
    }

    private fun loadLyrics(trackId: String) {
        lyrics = library.lyricsFor(trackId)
        timeline = lyrics?.let { LyricsTimeline(it) }
    }

    private fun setError(kind: PlaybackErrorKind, message: String) {
        _state.update {
            it.copy(
                errorKind = kind,
                message = message,
                isPlaying = false
            )
        }
    }

    private fun syncEngineState() {
        val playbackEngine = engine ?: return
        val progress = runCatching { playbackEngine.progress() }.getOrNull()
        _state.update { current ->
            current.copy(
                playbackState = playbackEngine.state(),
                positionMs = progress?.positionMs ?: 0,
                durationMs = progress?.durationMs,
                bufferedPositionMs = progress?.bufferedPositionMs,
                isPlaying = progress?.isPlaying ?: false,
                speed = progress?.speed ?: 1f
            )
        }
    }

    private fun otherRandomIndex(currentIndex: Int, size: Int): Int {
        if (size <= 1) return 0
        val offset = ((currentIndex * 1103515245 + 12345) and 0x7FFFFFFF) % (size - 1)
        return if (currentIndex < 0) offset else (currentIndex + 1 + offset) % size
    }

    private companion object {
        const val REMOTE_RESOLVE_ATTEMPTS = 3
        const val REMOTE_RETRY_DELAY_MS = 1_000L
    }
}
