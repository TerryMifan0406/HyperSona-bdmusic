package com.musicfusion.watch

import com.musicfusion.playback.api.PlaybackEngine
import com.musicfusion.playback.api.PlaybackListener
import com.musicfusion.playback.api.PlaybackMedia
import com.musicfusion.playback.api.PlaybackProgress
import com.musicfusion.playback.api.PlaybackResult
import com.musicfusion.playback.api.PlaybackState

data class WatchPlayerState(
    val title: String? = null,
    val artist: String? = null,
    val state: WatchPlaybackState = WatchPlaybackState.IDLE,
    val positionMs: Long = 0,
    val durationMs: Long? = null,
    val queueSize: Int = 0,
    val queueIndex: Int = -1,
    val message: String? = null
) {
    fun safeString(): String =
        "WatchPlayerState(state=$state,position=$positionMs,queue=$queueSize,index=$queueIndex)"
    override fun toString(): String = safeString()
}

/**
 * Independent watch playback controller. It owns its queue and receives facts
 * only from the real PlaybackEngine; it never fabricates progress from UI time.
 */
class WatchPlaybackController(
    private val engine: PlaybackEngine?,
    private val listener: (WatchPlayerState) -> Unit = {}
) : PlaybackListener {
    private var queue: List<PlaybackMedia> = emptyList()
    private var index = -1
    private var state = WatchPlayerState(message = if (engine == null) "本机播放引擎不可用" else null)
    private var released = false

    init {
        engine?.addListener(this)
        listener(state)
    }

    fun state(): WatchPlayerState = state

    fun setQueue(items: List<PlaybackMedia>, startIndex: Int = 0) {
        queue = items
        index = startIndex.coerceIn(-1, items.lastIndex)
        update { it.copy(queueSize = items.size, queueIndex = index) }
    }

    fun playIndex(target: Int = index) {
        val playback = engine ?: return
        val media = queue.getOrNull(target) ?: return
        index = target
        update {
            it.copy(title = media.title, artist = media.artist, queueIndex = index, message = null)
        }
        val prepared = playback.prepare(media)
        if (prepared is PlaybackResult.Failure) {
            update { it.copy(state = WatchPlaybackState.ERROR, message = "无法准备音频") }
            return
        }
        if (playback.play() is PlaybackResult.Failure) {
            update { it.copy(state = WatchPlaybackState.ERROR, message = "播放失败") }
        }
    }

    fun toggle() {
        val playback = engine ?: return
        when (state.state) {
            WatchPlaybackState.PLAYING -> playback.pause()
            WatchPlaybackState.PAUSED, WatchPlaybackState.STOPPED -> playback.resume()
            WatchPlaybackState.COMPLETED -> {
                playback.seekTo(0)
                playback.play()
            }
            else -> if (queue.isNotEmpty()) playIndex()
        }
    }

    fun next() {
        if (queue.isEmpty()) return
        playIndex(if (index >= queue.lastIndex) 0 else index + 1)
    }

    fun previous() {
        if (queue.isEmpty()) return
        if (state.positionMs > 3_000) {
            engine?.seekTo(0)
        } else {
            playIndex(if (index <= 0) queue.lastIndex else index - 1)
        }
    }

    fun seekTo(positionMs: Long) {
        engine?.seekTo(positionMs.coerceAtLeast(0))
        update { it.copy(positionMs = positionMs.coerceAtLeast(0)) }
    }

    fun addToQueue(media: PlaybackMedia) {
        queue = queue + media
        update { it.copy(queueSize = queue.size) }
    }

    fun removeFromQueue(target: Int) {
        if (target !in queue.indices) return
        queue = queue.filterIndexed { at, _ -> at != target }
        index = if (queue.isEmpty()) -1 else index.coerceAtMost(queue.lastIndex)
        update { it.copy(queueSize = queue.size, queueIndex = index) }
    }

    fun moveInQueue(from: Int, to: Int) {
        if (from !in queue.indices || to !in queue.indices || from == to) return
        val items = queue.toMutableList()
        val moving = items.removeAt(from)
        items.add(to, moving)
        queue = items
        index = when {
            index == from -> to
            from < index && to >= index -> index - 1
            from > index && to <= index -> index + 1
            else -> index
        }
        update { it.copy(queueIndex = index) }
    }

    fun clearQueue() {
        queue = emptyList()
        index = -1
        update { it.copy(queueSize = 0, queueIndex = -1) }
    }

    fun queue(): List<PlaybackMedia> = queue

    fun release() {
        if (released) return
        released = true
        engine?.removeListener(this)
        engine?.release()
        state = state.copy(state = WatchPlaybackState.STOPPED, message = null)
        listener(state)
    }

    override fun onStateChanged(state: PlaybackState) {
        if (released) return
        update {
            it.copy(
                state = when (state) {
                    PlaybackState.PLAYING -> WatchPlaybackState.PLAYING
                    PlaybackState.PAUSED -> WatchPlaybackState.PAUSED
                    PlaybackState.STOPPED, PlaybackState.READY -> WatchPlaybackState.STOPPED
                    PlaybackState.COMPLETED -> WatchPlaybackState.COMPLETED
                    PlaybackState.ERROR -> WatchPlaybackState.ERROR
                    else -> it.state
                }
            )
        }
    }

    override fun onProgress(progress: PlaybackProgress) {
        if (released) return
        update {
            it.copy(
                positionMs = progress.positionMs,
                durationMs = progress.durationMs ?: it.durationMs,
                state = if (progress.isPlaying && it.state != WatchPlaybackState.PLAYING) {
                    WatchPlaybackState.PLAYING
                } else it.state
            )
        }
    }

    override fun onError(error: PlaybackResult.Failure) {
        if (released) return
        update { it.copy(state = WatchPlaybackState.ERROR, message = "播放出错") }
    }

    private fun update(transform: (WatchPlayerState) -> WatchPlayerState) {
        state = transform(state)
        listener(state)
    }
}
