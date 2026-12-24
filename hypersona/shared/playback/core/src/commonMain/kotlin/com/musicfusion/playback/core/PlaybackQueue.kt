package com.musicfusion.playback.core

import com.musicfusion.playback.api.PlaybackEngine
import com.musicfusion.playback.api.PlaybackMedia
import com.musicfusion.playback.api.PlaybackResult

class PlaybackQueue(initialItems: List<PlaybackMedia> = emptyList()) {
    private val items = initialItems.toMutableList()
    private var index = if (items.isEmpty()) -1 else 0

    fun items(): List<PlaybackMedia> = items.toList()
    fun current(): PlaybackMedia? = items.getOrNull(index)
    fun currentIndex(): Int = index

    fun add(media: PlaybackMedia): PlaybackResult<Unit> {
        items += media
        if (index < 0) index = 0
        return PlaybackResult.Success(Unit)
    }

    fun select(mediaId: String): PlaybackResult<PlaybackMedia> {
        val found = items.indexOfFirst { it.id == mediaId }
        if (found < 0) {
            return PlaybackResult.Failure(
                com.musicfusion.core.model.SafeCode.INPUT_INVALID,
                com.musicfusion.playback.api.PlaybackErrorKind.UNKNOWN
            )
        }
        index = found
        return PlaybackResult.Success(items[found])
    }

    fun next(): PlaybackMedia? {
        if (items.isEmpty()) return null
        index = (index + 1) % items.size
        return items[index]
    }

    fun previous(): PlaybackMedia? {
        if (items.isEmpty()) return null
        index = if (index <= 0) items.size - 1 else index - 1
        return items[index]
    }

    fun clear() {
        items.clear()
        index = -1
    }

    fun safeString(): String = "PlaybackQueue(items=${items.size},index=$index)"
    override fun toString(): String = safeString()
}

class PlaybackSession(
    val queue: PlaybackQueue,
    val engine: PlaybackEngine
) {
    fun prepareCurrent(): PlaybackResult<Unit> {
        val media = queue.current()
            ?: return PlaybackResult.Failure(
                com.musicfusion.core.model.SafeCode.INPUT_INVALID,
                com.musicfusion.playback.api.PlaybackErrorKind.SOURCE_NOT_FOUND
            )
        return engine.prepare(media)
    }

    fun playCurrent(): PlaybackResult<Unit> {
        val media = queue.current()
            ?: return PlaybackResult.Failure(
                com.musicfusion.core.model.SafeCode.INPUT_INVALID,
                com.musicfusion.playback.api.PlaybackErrorKind.SOURCE_NOT_FOUND
            )
        val prepared = engine.prepare(media)
        if (prepared is PlaybackResult.Failure) return prepared
        return engine.play()
    }

    fun safeString(): String = "PlaybackSession(queue=${queue.safeString()})"
    override fun toString(): String = safeString()
}
