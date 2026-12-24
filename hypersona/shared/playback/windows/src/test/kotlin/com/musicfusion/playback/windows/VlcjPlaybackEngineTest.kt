package com.musicfusion.playback.windows

import com.musicfusion.playback.api.MediaSourceType
import com.musicfusion.playback.api.PlaybackDevice
import com.musicfusion.playback.api.PlaybackListener
import com.musicfusion.playback.api.PlaybackMedia
import com.musicfusion.playback.api.PlaybackResult
import com.musicfusion.playback.api.PlaybackState
import java.nio.file.Path
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VlcjPlaybackEngineTest {

    private val audioDir: Path = Path.of(System.getProperty("m09.audioDir"))

    @Test(timeout = 30_000)
    fun wavPlaybackPauseResumeSeekVolumeStopAndRelease() {
        val engine = VlcjPlaybackEngine()
        try {
            val wav = media("wav", audioDir.resolve("g6-1khz-stereo.wav"))
            assertTrue(engine.prepare(wav) is PlaybackResult.Success)
            assertTrue(engine.play() is PlaybackResult.Success)
            awaitState(engine, PlaybackState.PLAYING)
            awaitProgress(engine)
            assertTrue(engine.pause() is PlaybackResult.Success)
            awaitState(engine, PlaybackState.PAUSED)
            assertTrue(engine.resume() is PlaybackResult.Success)
            awaitState(engine, PlaybackState.PLAYING)
            assertTrue(engine.seekTo(1_000) is PlaybackResult.Success)
            assertTrue(engine.setVolume(0.2f) is PlaybackResult.Success)
            assertTrue(engine.setMuted(true) is PlaybackResult.Success)
            assertTrue(engine.setMuted(false) is PlaybackResult.Success)
            assertTrue(engine.stop() is PlaybackResult.Success)
            awaitState(engine, PlaybackState.STOPPED)
            assertFalse(engine.progress().isPlaying)
        } finally {
            assertTrue(engine.release() is PlaybackResult.Success)
        }
    }

    @Test(timeout = 30_000)
    fun mp3Playback() {
        val engine = VlcjPlaybackEngine()
        try {
            val mp3 = media("mp3", audioDir.resolve("g6-1khz-stereo.mp3"))
            assertTrue(engine.prepare(mp3) is PlaybackResult.Success)
            assertTrue(engine.play() is PlaybackResult.Success)
            awaitState(engine, PlaybackState.PLAYING)
            awaitProgress(engine)
            assertTrue(engine.stop() is PlaybackResult.Success)
        } finally {
            engine.release()
        }
    }

    @Test(timeout = 30_000)
    fun callbacksUseNonCallerThread() {
        val engine = VlcjPlaybackEngine()
        val threads = ConcurrentLinkedQueue<String>()
        val latch = CountDownLatch(1)
        val listener = object : PlaybackListener {
            override fun onStateChanged(state: PlaybackState) {
                threads += Thread.currentThread().name
                if (state == PlaybackState.PLAYING) latch.countDown()
            }
        }
        try {
            assertTrue(engine.addListener(listener) is PlaybackResult.Success)
            assertTrue(engine.prepare(media("wav", audioDir.resolve("g6-1khz-stereo.wav"))) is PlaybackResult.Success)
            assertTrue(engine.play() is PlaybackResult.Success)
            assertTrue(latch.await(10, TimeUnit.SECONDS))
            assertFalse(threads.isEmpty())
            assertFalse(threads.any { it == Thread.currentThread().name })
        } finally {
            engine.removeListener(listener)
            engine.release()
        }
    }

    @Test(timeout = 60_000)
    fun fastPlayPauseStopCycles() {
        val engine = VlcjPlaybackEngine()
        try {
            assertTrue(engine.prepare(media("wav", audioDir.resolve("g6-1khz-stereo.wav"))) is PlaybackResult.Success)
            repeat(10) {
                assertTrue(engine.play() is PlaybackResult.Success)
                Thread.sleep(100)
                assertTrue(engine.pause() is PlaybackResult.Success)
                assertTrue(engine.resume() is PlaybackResult.Success)
                assertTrue(engine.stop() is PlaybackResult.Success)
            }
            assertTrue(engine.state() in setOf(PlaybackState.STOPPED, PlaybackState.READY))
        } finally {
            engine.release()
        }
    }

    @Test(timeout = 60_000)
    fun repeatedPrepareAndReleaseAreSafe() {
        repeat(5) {
            val engine = VlcjPlaybackEngine()
            try {
                assertTrue(engine.prepare(media("wav", audioDir.resolve("g6-1khz-stereo.wav"))) is PlaybackResult.Success)
                assertTrue(engine.prepare(media("mp3", audioDir.resolve("g6-1khz-stereo.mp3"))) is PlaybackResult.Success)
            } finally {
                assertTrue(engine.release() is PlaybackResult.Success)
                assertTrue(engine.release() is PlaybackResult.Success)
            }
        }
    }

    @Test(timeout = 30_000)
    fun releaseWhilePlayingThenOperationsFail() {
        val engine = VlcjPlaybackEngine()
        try {
            assertTrue(engine.prepare(media("wav", audioDir.resolve("g6-1khz-stereo.wav"))) is PlaybackResult.Success)
            assertTrue(engine.play() is PlaybackResult.Success)
            awaitState(engine, PlaybackState.PLAYING)
        } finally {
            assertTrue(engine.release() is PlaybackResult.Success)
        }
        assertEquals(PlaybackState.RELEASED, engine.state())
        assertTrue(engine.play() is PlaybackResult.Failure)
        assertTrue(engine.prepare(media("wav", audioDir.resolve("g6-1khz-stereo.wav"))) is PlaybackResult.Failure)
    }

    @Test(timeout = 30_000)
    fun outputDevicesAreQueriedWithoutFabricatingState() {
        val engine = VlcjPlaybackEngine()
        try {
            val result = engine.outputDevices()
            assertTrue(result is PlaybackResult.Success)
            val devices = (result as PlaybackResult.Success).value
            if (devices.isEmpty()) {
                println("m09OutputDevices=0")
                return
            }
            println("m09OutputDevices=${devices.size}")
            devices.forEach { println("m09OutputDevice=${it.id.length}|${it.name.length}") }
            val target: PlaybackDevice = devices.first()
            assertTrue(engine.setOutputDevice(target.id) is PlaybackResult.Success)
            assertTrue(engine.prepare(media("wav", audioDir.resolve("g6-1khz-stereo.wav"))) is PlaybackResult.Success)
            assertTrue(engine.play() is PlaybackResult.Success)
            awaitState(engine, PlaybackState.PLAYING)
            assertTrue(engine.state() == PlaybackState.PLAYING)
        } finally {
            engine.release()
        }
    }

    @Test(timeout = 30_000)
    fun invalidStateOperationsFailBeforePrepare() {
        val engine = VlcjPlaybackEngine()
        try {
            assertTrue(engine.play() is PlaybackResult.Failure)
            assertTrue(engine.pause() is PlaybackResult.Failure)
            assertTrue(engine.resume() is PlaybackResult.Failure)
            assertTrue(engine.stop() is PlaybackResult.Failure)
            assertTrue(engine.seekTo(0) is PlaybackResult.Failure)
            assertTrue(engine.prepare(media("wav", audioDir.resolve("g6-1khz-stereo.wav"))) is PlaybackResult.Success)
            assertTrue(engine.pause() is PlaybackResult.Failure)
            assertTrue(engine.resume() is PlaybackResult.Failure)
        } finally {
            engine.release()
        }
    }

    @Test(timeout = 30_000)
    fun wavAudiblePlaybackWindowForMeterSampling() {
        val engine = VlcjPlaybackEngine()
        try {
            assertTrue(engine.prepare(media("wav", audioDir.resolve("g6-1khz-stereo.wav"))) is PlaybackResult.Success)
            assertTrue(engine.play() is PlaybackResult.Success)
            awaitState(engine, PlaybackState.PLAYING)
            Thread.sleep(3_000)
            val progress = engine.progress()
            assertTrue("expected real decoded progress, got ${progress.positionMs}", progress.positionMs >= 1_500)
            assertTrue(progress.durationMs != null && progress.durationMs!! >= 3_000)
            assertTrue(engine.stop() is PlaybackResult.Success)
        } finally {
            engine.release()
        }
    }

    @Test(timeout = 30_000)
    fun mp3AudiblePlaybackWindowForMeterSampling() {
        val engine = VlcjPlaybackEngine()
        try {
            assertTrue(engine.prepare(media("mp3", audioDir.resolve("g6-1khz-stereo.mp3"))) is PlaybackResult.Success)
            assertTrue(engine.play() is PlaybackResult.Success)
            awaitState(engine, PlaybackState.PLAYING)
            Thread.sleep(3_000)
            val progress = engine.progress()
            assertTrue("expected real decoded MP3 progress, got ${progress.positionMs}", progress.positionMs >= 1_500)
            assertTrue(progress.durationMs != null && progress.durationMs!! >= 3_000)
            assertTrue(engine.stop() is PlaybackResult.Success)
        } finally {
            engine.release()
        }
    }

    private fun media(label: String, path: Path): PlaybackMedia =
        PlaybackMedia(
            id = "m09-$label",
            title = "M09 test $label",
            sourceType = MediaSourceType.LOCAL_FILE,
            localFilePath = path.toAbsolutePath().toString()
        )

    private fun awaitState(engine: VlcjPlaybackEngine, state: PlaybackState) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (System.nanoTime() < deadline) {
            if (engine.state() == state) return
            Thread.sleep(50)
        }
        assertEquals("state timeout, actual=${engine.state()}", state, engine.state())
    }

    private fun awaitProgress(engine: VlcjPlaybackEngine) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (System.nanoTime() < deadline) {
            if (engine.progress().positionMs > 0) return
            Thread.sleep(50)
        }
        assertTrue("no real playback progress observed", engine.progress().positionMs > 0)
    }
}
