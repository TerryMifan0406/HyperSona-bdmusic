package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.application.PlaybackSnapshot
import com.aritxonly.bdfun.core.application.PlaybackSource
import com.aritxonly.bdfun.core.model.video.PlayInfo
import com.aritxonly.bdfun.feature.video.presentation.VideoPlaybackPlatform
import java.lang.reflect.Proxy
import org.junit.Assert.*
import org.junit.Test

class PortraitPlaybackSlotTest {
    private class Engine(private val name: String, private val events: MutableList<String>) {
        val sources = mutableListOf<PlaybackSource>()
        var listener: PlaybackController.Listener? = null
        val player = Proxy.newProxyInstance(
            VideoPlaybackPlatform::class.java.classLoader,
            arrayOf(VideoPlaybackPlatform::class.java),
        ) { _, method, args ->
            when (method.name) {
                "getUserAgent" -> "test-agent"
                "refresh" -> PlaybackSnapshot()
                "prepare" -> { sources += args!![0] as PlaybackSource; events += "$name:prepare"; null }
                "play" -> { events += "$name:play"; null }
                "pause" -> { events += "$name:pause"; null }
                "release" -> { events += "$name:release"; null }
                "setSpeed" -> { events += "$name:speed"; null }
                "addListener" -> { listener = args!![0] as PlaybackController.Listener; null }
                "removeListener" -> { listener = null; null }
                else -> error("Unexpected player call: ${method.name}")
            }
        } as VideoPlaybackPlatform
    }

    private fun info(url: String) = PlayInfo(
        qualities = emptyList(), audioUrl = null, fallbackUrl = url,
        durationMs = 0, acceptQuality = emptyList(),
    )

    @Test fun warmPreparesPausedAndMatchingActivationPlays() {
        val events = mutableListOf<String>()
        val engine = Engine("next", events)
        val slot = PortraitPlaybackSlot { engine.player }
        slot.warm("BVnext", 42, info("https://example.test/next"), null, 1.25f)
        val source = engine.sources.single()
        assertFalse(source.autoPlay)
        assertEquals("BVnext:42", source.mediaKey)
        assertEquals(1.25f, source.speed, 0f)
        slot.activate("other")
        assertEquals(listOf("next:prepare"), events)
        slot.activate("BVnext")
        assertEquals(listOf("next:prepare", "next:play"), events)
        engine.listener!!.onRenderedFirstFrame()
        assertEquals("BVnext:42", slot.frame)
    }

    @Test fun switchingAndReturningReusePreparedPlayersAndReleaseThem() {
        val events = mutableListOf<String>()
        val first = Engine("first", events)
        val second = Engine("second", events)
        val a = PortraitPlaybackSlot { first.player }
        val b = PortraitPlaybackSlot { second.player }
        a.warm("BVa", 1, info("https://example.test/a"), null, 1f)
        b.warm("BVb", 2, info("https://example.test/b"), null, 1f)
        a.activate("BVa")
        a.pause()
        b.activate("BVb")
        b.pause()
        a.activate("BVa")
        assertEquals(listOf("first:prepare", "second:prepare", "first:play", "first:pause",
            "second:play", "second:pause", "first:play"), events)
        assertEquals(1, first.sources.size)
        assertEquals(1, second.sources.size)
        a.dispose()
        b.dispose()
        assertEquals(listOf("first:release", "second:release"), events.takeLast(2))
    }

    @Test fun sameSourceDoesNotPrepareAgainAndAttachedDisposeWaitsForDetach() {
        val events = mutableListOf<String>()
        val engine = Engine("slot", events)
        val slot = PortraitPlaybackSlot { engine.player }
        val source = PlaybackSource(videoUrl = "https://example.test/a", userAgent = "test-agent",
            mediaKey = "BVa:1", autoPlay = false)
        slot.prepare(source)
        slot.prepare(source.copy(autoPlay = true, speed = 1.5f))
        assertEquals(1, engine.sources.size)
        assertEquals(listOf("slot:prepare", "slot:speed", "slot:play"), events)
        slot.attach()
        slot.dispose()
        assertFalse(events.contains("slot:release"))
        slot.detach(transfer = false)
        assertEquals("slot:release", events.last())
    }
}
