package com.musicfusion.watch

import com.musicfusion.playback.api.MediaSourceType
import com.musicfusion.playback.api.PlaybackCapabilities
import com.musicfusion.playback.api.PlaybackDevice
import com.musicfusion.playback.api.PlaybackEngine
import com.musicfusion.playback.api.PlaybackListener
import com.musicfusion.playback.api.PlaybackMedia
import com.musicfusion.playback.api.PlaybackProgress
import com.musicfusion.playback.api.PlaybackResult
import com.musicfusion.playback.api.PlaybackState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WatchPlaybackControllerTest {

    @Test
    fun controlsIndependentEngineAndQueue() {
        val engine = FakeEngine()
        val controller = WatchPlaybackController(engine)
        controller.setQueue(listOf(media("a"), media("b")))
        controller.playIndex(0)
        assertEquals("A", controller.state().title)
        assertEquals(WatchPlaybackState.PLAYING, controller.state().state)
        controller.toggle()
        assertEquals(WatchPlaybackState.PAUSED, controller.state().state)
        controller.toggle()
        controller.next()
        assertEquals("B", controller.state().title)
        controller.seekTo(1_200)
        assertEquals(1_200, controller.state().positionMs)
        controller.release()
        assertTrue(engine.listeners.isEmpty())
        assertEquals(WatchPlaybackState.STOPPED, controller.state().state)
    }

    @Test
    fun reordersAndClearsQueueWithoutLosingCurrentTrack() {
        val engine = FakeEngine()
        val controller = WatchPlaybackController(engine)
        controller.setQueue(listOf(media("a"), media("b"), media("c")))
        controller.playIndex(1)
        assertEquals("B", controller.state().title)
        controller.moveInQueue(1, 2)
        assertEquals(2, controller.state().queueIndex)
        assertEquals(listOf("A", "C", "B"), controller.queue().map { it.title })
        assertEquals("B", controller.state().title)
        controller.moveInQueue(0, 1)
        assertEquals(2, controller.state().queueIndex)
        assertEquals(listOf("C", "A", "B"), controller.queue().map { it.title })
        controller.clearQueue()
        assertEquals(0, controller.state().queueSize)
        assertEquals(-1, controller.state().queueIndex)
        assertTrue(controller.queue().isEmpty())
    }

    @Test
    fun noEngineKeepsLocalStateAndDoesNotInventPlayback() {
        val controller = WatchPlaybackController(null)
        controller.setQueue(listOf(media("a")))
        controller.playIndex(0)
        assertEquals(WatchPlaybackState.IDLE, controller.state().state)
        assertTrue(controller.state().message != null)
    }

    private fun media(id: String): PlaybackMedia = PlaybackMedia(
        id = id,
        title = id.uppercase(),
        artist = "Artist",
        sourceType = MediaSourceType.LOCAL_FILE,
        localFilePath = "C:/synthetic/$id.wav"
    )

    private class FakeEngine : PlaybackEngine {
        val listeners = mutableListOf<PlaybackListener>()
        private var current = PlaybackState.IDLE
        private var position = 0L
        override fun prepare(media: PlaybackMedia): PlaybackResult<Unit> {
            current = PlaybackState.READY
            return PlaybackResult.Success(Unit)
        }
        override fun play(): PlaybackResult<Unit> {
            current = PlaybackState.PLAYING
            listeners.forEach { it.onStateChanged(current) }
            return PlaybackResult.Success(Unit)
        }
        override fun pause(): PlaybackResult<Unit> {
            current = PlaybackState.PAUSED
            listeners.forEach { it.onStateChanged(current) }
            return PlaybackResult.Success(Unit)
        }
        override fun resume(): PlaybackResult<Unit> = play()
        override fun stop(): PlaybackResult<Unit> {
            current = PlaybackState.STOPPED
            listeners.forEach { it.onStateChanged(current) }
            return PlaybackResult.Success(Unit)
        }
        override fun seekTo(positionMs: Long): PlaybackResult<Unit> {
            position = positionMs
            return PlaybackResult.Success(Unit)
        }
        override fun setVolume(volume: Float) = PlaybackResult.Success(Unit)
        override fun setMuted(muted: Boolean) = PlaybackResult.Success(Unit)
        override fun setPlaybackSpeed(speed: Float) = PlaybackResult.Success(Unit)
        override fun state() = current
        override fun progress() = PlaybackProgress(position, 4_000, null, current == PlaybackState.PLAYING, 1f, 1)
        override fun capabilities() = PlaybackCapabilities(true, true, true, false, false)
        override fun outputDevices() = PlaybackResult.Success(emptyList<PlaybackDevice>())
        override fun setOutputDevice(deviceId: String) = PlaybackResult.Success(Unit)
        override fun addListener(listener: PlaybackListener) = PlaybackResult.Success(Unit).also { listeners += listener }
        override fun removeListener(listener: PlaybackListener) = PlaybackResult.Success(Unit).also { listeners -= listener }
        override fun release(): PlaybackResult<Unit> {
            current = PlaybackState.RELEASED
            return PlaybackResult.Success(Unit)
        }
    }
}
