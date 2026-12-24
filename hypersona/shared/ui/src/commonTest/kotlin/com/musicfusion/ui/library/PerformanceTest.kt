package com.musicfusion.ui.library

import com.musicfusion.ui.lyrics.LyricsParser
import com.musicfusion.ui.lyrics.LyricsTimeline
import kotlin.system.measureNanoTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PerformanceTest {

    @Test
    fun librarySizesHaveMeasuredSearchAndInitialization() = kotlinx.coroutines.runBlocking {
        for (size in listOf(100, 1_000, 5_000, 10_000)) {
            val files = (0 until size).map { index ->
                LocalAudioFile.create(
                    path = "C:/synthetic/scale-$index.mp3",
                    displayName = "scale-$index.mp3",
                    sizeBytes = 10L,
                    metadataBytes = null
                )
            }
            val elapsed = measureNanoTime {
                val library = LocalLibraryRepository(FakeStore(files))
                library.initialize()
                assertEquals(size, library.tracks().size)
                assertEquals(1, library.searchTracks("scale-${size - 1}").size)
            }
            println("m12LibrarySize${size}Ms=${elapsed / 1_000_000}")
            assertTrue(elapsed < 20_000_000_000L)
        }
    }

    @Test
    fun tenThousandTrackLibrarySearchAndInitializationComplete() = kotlinx.coroutines.runBlocking {
        val files = (0 until 10_000).map { index ->
            LocalAudioFile.create(
                path = "C:/synthetic/track-$index.mp3",
                displayName = "track-$index.mp3",
                sizeBytes = 10L,
                metadataBytes = null
            )
        }
        val elapsed = measureNanoTime {
            val library = LocalLibraryRepository(FakeStore(files))
            library.initialize()
            assertEquals(10_000, library.tracks().size)
            val result = library.searchTracks("track-9999")
            assertEquals(1, result.size)
            assertEquals("track-9999", result.single().title)
        }
        println("m12Library10kMs=${elapsed / 1_000_000}")
        assertTrue(elapsed < 20_000_000_000L)
    }

    @Test
    fun thousandLineLyricsParseAndLocate() {
        val text = buildString {
            repeat(1_000) { index ->
                val seconds = index
                append("[")
                append((seconds / 60).toString().padStart(2, '0'))
                append(":")
                append((seconds % 60).toString().padStart(2, '0'))
                append(".00]line ")
                append(index)
                append('\n')
            }
        }
        val elapsed = measureNanoTime {
            val lyrics = LyricsParser.parse(text)
            assertEquals(1_000, lyrics.lines.size)
            val timeline = LyricsTimeline(lyrics)
            assertEquals(999, timeline.currentLineIndex(999_000))
        }
        println("m12Lyrics1000Ms=${elapsed / 1_000_000}")
        assertTrue(elapsed < 10_000_000_000L)
    }

    @Test
    fun artworkCacheIsBounded() {
        val cache = ArtworkCache(maxEntries = 2, maxBytes = 8)
        cache.put("a", ByteArray(4))
        cache.put("b", ByteArray(4))
        cache.put("c", ByteArray(4))
        assertEquals(2, cache.size())
        assertEquals(null, cache.get("a"))
        assertEquals(4, cache.get("c")?.size)
        cache.retainAll(setOf("c"))
        assertEquals(1, cache.size())
    }

    private class FakeStore(private val files: List<LocalAudioFile>) : LocalFileStore {
        private var state: String? = null
        override suspend fun scanExisting(): List<LocalAudioFile> = files
        override suspend fun readState(): String? = state
        override suspend fun writeState(text: String) {
            state = text
        }
    }
}
