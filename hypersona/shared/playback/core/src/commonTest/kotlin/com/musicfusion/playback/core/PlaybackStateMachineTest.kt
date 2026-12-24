package com.musicfusion.playback.core

import com.musicfusion.core.model.SafeCode
import com.musicfusion.playback.api.MediaSourceType
import com.musicfusion.playback.api.PlaybackErrorKind
import com.musicfusion.playback.api.PlaybackMedia
import com.musicfusion.playback.api.PlaybackResult
import com.musicfusion.playback.api.PlaybackState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlaybackStateMachineTest {

    @Test
    fun validLifecycleReachesPlaying() {
        val machine = PlaybackStateMachine()
        success(machine, PlaybackEvent.BEGIN_INIT)
        assertTrue(machine.markPreparing() is PlaybackResult.Success)
        success(machine, PlaybackEvent.PREPARED)
        success(machine, PlaybackEvent.PLAY)
        assertEquals(PlaybackState.PLAYING, machine.state)
    }

    @Test
    fun pauseResumeStopCompleteAndReleaseAreExplicit() {
        val machine = readyAndPlaying()
        success(machine, PlaybackEvent.PAUSE)
        success(machine, PlaybackEvent.RESUME)
        success(machine, PlaybackEvent.STOP)
        assertEquals(PlaybackState.STOPPED, machine.state)
        success(machine, PlaybackEvent.PLAY)
        success(machine, PlaybackEvent.COMPLETED)
        assertEquals(PlaybackState.COMPLETED, machine.state)
        success(machine, PlaybackEvent.RELEASE)
        assertEquals(PlaybackState.RELEASED, machine.state)
    }

    @Test
    fun invalidOperationsAreRejected() {
        val machine = PlaybackStateMachine()
        assertTrue(machine.transition(PlaybackEvent.PLAY) is PlaybackResult.Failure)
        assertTrue(machine.transition(PlaybackEvent.PAUSE) is PlaybackResult.Failure)
        success(machine, PlaybackEvent.BEGIN_INIT)
        assertTrue(machine.transition(PlaybackEvent.PLAY) is PlaybackResult.Failure)
    }

    @Test
    fun releaseIsIdempotentAndBlocksFurtherOperations() {
        val machine = readyAndPlaying()
        success(machine, PlaybackEvent.RELEASE)
        success(machine, PlaybackEvent.RELEASE)
        val result = machine.transition(PlaybackEvent.PLAY)
        assertTrue(result is PlaybackResult.Failure)
        assertEquals(SafeCode.INPUT_INVALID, (result as PlaybackResult.Failure).code)
        assertEquals(PlaybackErrorKind.RELEASED, result.kind)
    }

    @Test
    fun failureIsTerminalForPlayback() {
        val machine = readyAndPlaying()
        success(machine, PlaybackEvent.FAIL)
        assertEquals(PlaybackState.ERROR, machine.state)
        assertTrue(machine.transition(PlaybackEvent.PLAY) is PlaybackResult.Failure)
    }

    @Test
    fun bufferingOnlyFromPlaying() {
        val machine = readyAndPlaying()
        success(machine, PlaybackEvent.BUFFERING)
        assertEquals(PlaybackState.BUFFERING, machine.state)
        success(machine, PlaybackEvent.PAUSE)
        assertTrue(machine.transition(PlaybackEvent.BUFFERING) is PlaybackResult.Failure)
    }

    @Test
    fun mediaMetadataPathIsNotInToString() {
        val media = PlaybackMedia(
            id = "m1",
            title = "Test tone",
            artist = "Artist",
            sourceType = MediaSourceType.LOCAL_FILE,
            localFilePath = "C:\\Users\\w\\secret-folder\\tone.wav"
        )
        assertFalse(media.toString().contains("secret-folder"))
        assertFalse(media.safeString().contains("secret-folder"))
        assertEquals("m1", media.id)
    }

    @Test
    fun queueAndSessionModelKeepIsolation() {
        val a = PlaybackMedia("a", "A", sourceType = MediaSourceType.LOCAL_FILE, localFilePath = "a.wav")
        val b = PlaybackMedia("b", "B", sourceType = MediaSourceType.LOCAL_FILE, localFilePath = "b.wav")
        val queue = PlaybackQueue(listOf(a, b))
        assertEquals(a, queue.current())
        assertEquals(b, queue.next())
        assertEquals(a, queue.next())
        assertEquals("PlaybackQueue(items=2,index=0)", queue.toString())
        assertFalse(queue.toString().contains("a.wav"))
        assertEquals("PlaybackSession(queue=PlaybackQueue(items=2,index=0))",
            PlaybackSession(queue, NoopEngine).toString())
    }

    private fun readyAndPlaying(): PlaybackStateMachine {
        val machine = PlaybackStateMachine()
        success(machine, PlaybackEvent.BEGIN_INIT)
        machine.markPreparing()
        success(machine, PlaybackEvent.PREPARED)
        success(machine, PlaybackEvent.PLAY)
        return machine
    }

    private fun success(machine: PlaybackStateMachine, event: PlaybackEvent): PlaybackState {
        val result = machine.transition(event)
        assertTrue(result is PlaybackResult.Success, "event=$event result=$result")
        return (result as PlaybackResult.Success).value
    }

    private object NoopEngine : com.musicfusion.playback.api.PlaybackEngine {
        override fun prepare(media: PlaybackMedia) = PlaybackResult.Success(Unit)
        override fun play() = PlaybackResult.Success(Unit)
        override fun pause() = PlaybackResult.Success(Unit)
        override fun resume() = PlaybackResult.Success(Unit)
        override fun stop() = PlaybackResult.Success(Unit)
        override fun seekTo(positionMs: Long) = PlaybackResult.Success(Unit)
        override fun setVolume(volume: Float) = PlaybackResult.Success(Unit)
        override fun setMuted(muted: Boolean) = PlaybackResult.Success(Unit)
        override fun setPlaybackSpeed(speed: Float) = PlaybackResult.Success(Unit)
        override fun state() = PlaybackState.IDLE
        override fun progress() = com.musicfusion.playback.api.PlaybackProgress(0, null, null, false, 1f, 0)
        override fun capabilities() = com.musicfusion.playback.api.PlaybackCapabilities(false, false, false, false, false)
        override fun outputDevices() = PlaybackResult.Success(emptyList<com.musicfusion.playback.api.PlaybackDevice>())
        override fun setOutputDevice(deviceId: String) = PlaybackResult.Success(Unit)
        override fun addListener(listener: com.musicfusion.playback.api.PlaybackListener) = PlaybackResult.Success(Unit)
        override fun removeListener(listener: com.musicfusion.playback.api.PlaybackListener) = PlaybackResult.Success(Unit)
        override fun release() = PlaybackResult.Success(Unit)
    }
}
