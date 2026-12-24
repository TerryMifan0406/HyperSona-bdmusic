package com.musicfusion.ui

import com.musicfusion.ui.lyrics.LyricsParser
import com.musicfusion.ui.lyrics.LyricsTimeline
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LyricsParserTest {

    @Test
    fun parsesLineTimestampsAndMetadata() {
        val lyrics = LyricsParser.parse(
            """
            [ti:Test Song]
            [ar:Test Artist]
            [00:01.00]First line
            [00:03.50][00:05.00]Second line
            """.trimIndent()
        )
        assertEquals("Test Song", lyrics.title)
        assertEquals("Test Artist", lyrics.artist)
        assertEquals(3, lyrics.lines.size)
        assertEquals(1_000, lyrics.lines[0].startMs)
        assertEquals(3_500, lyrics.lines[1].startMs)
        assertEquals(5_000, lyrics.lines[2].startMs)
    }

    @Test
    fun parsesWordTimestampsWithoutFabricatingThem() {
        val lyrics = LyricsParser.parse("[00:01.00]Hello <00:01.20>world")
        val words = lyrics.lines.single().words
        assertEquals(2, words.size)
        assertEquals("Hello ", words[0].text)
        assertEquals(1_000, words[0].startMs)
        assertEquals("world", words[1].text)
        assertEquals(1_200, words[1].startMs)

        val plain = LyricsParser.parse("[00:01.00]No word timestamps")
        assertTrue(plain.lines.single().words.isEmpty())
    }

    @Test
    fun timelineLocatesLinesAndWordsAfterSeek() {
        val lyrics = LyricsParser.parse(
            "[00:01.00]<00:01.00>Hello <00:01.50>world\n[00:04.00]Next"
        )
        val timeline = LyricsTimeline(lyrics)
        assertEquals(-1, timeline.currentLineIndex(500))
        assertEquals(0, timeline.currentLineIndex(1_300))
        assertEquals(0, timeline.currentWordIndex(0, 1_300))
        assertEquals(1, timeline.currentWordIndex(0, 1_600))
        assertEquals(1, timeline.currentLineIndex(4_100))
    }

    @Test
    fun emptyAndMalformedInputStayEmpty() {
        assertTrue(LyricsParser.parse(null).isEmpty)
        assertTrue(LyricsParser.parse("[ti:Only metadata]").isEmpty)
        assertTrue(LyricsParser.parse("[not-a-time]text").isEmpty)
    }

    @Test
    fun parsesKrcWordTimingAndMetadataHeaders() {
        val lyrics = LyricsParser.parse(
            """
            [id:$00000000]
            [ti:運命の華]
            [12500,4200]<0,300,0>運<300,400,0>命<700,500,0>の<1200,600,0>華
            [17000,1000]<0,500,0>咲<500,500,0>く
            """.trimIndent()
        )
        assertEquals("KRC", lyrics.source)
        assertEquals("運命の華", lyrics.title)
        assertEquals(2, lyrics.lines.size)
        val first = lyrics.lines.first()
        assertEquals(12_500, first.startMs)
        assertEquals(16_700, first.endMs)
        assertEquals(4, first.words.size)
        assertEquals("運", first.words[0].text)
        assertEquals(12_500, first.words[0].startMs)
        assertEquals(12_800, first.words[0].endMs)
        assertEquals(12_800, first.words[1].startMs)
        assertEquals(13_200, first.words[2].startMs)
    }

    @Test
    fun mergesSameTimestampTranslationAndRomanization() {
        val lyrics = LyricsParser.parse(
            """
            [00:01.00]Hello
            [00:01.00]你好
            [00:01.00]he llo
            [00:03.00]World
            [00:03.00]世界
            """.trimIndent()
        )
        assertEquals(2, lyrics.lines.size)
        assertEquals("Hello", lyrics.lines[0].text)
        assertEquals("你好", lyrics.lines[0].translation)
        assertEquals("he llo", lyrics.lines[0].romanization)
        assertEquals("世界", lyrics.lines[1].translation)
    }

    @Test
    fun enhancedLrcUsesWordTimesAndDerivesLastWordEnd() {
        val lyrics = LyricsParser.parse(
            """
            [00:01.000]<00:01.000>Hello <00:01.500>world
            [00:04.000]next
            """.trimIndent()
        )
        val words = lyrics.lines.first().words
        assertEquals(2, words.size)
        assertEquals("Hello ", words[0].text)
        assertEquals(1_000, words[0].startMs)
        assertEquals(1_500, words[0].endMs)
        assertEquals("world", words[1].text)
        assertEquals(1_500, words[1].startMs)
        assertEquals(4_000, words[1].endMs)
    }

    @Test
    fun mergesExternalTranslationAndRomaByTimestamp() {
        val lyrics = LyricsParser.parse(
            text = "[00:01.00]Hello\n[00:03.00]World",
            translationText = "[00:01.02]你好\n[00:02.98]世界",
            romaText = "[00:00.90]he llo\n[00:03.10]world",
        )
        assertEquals("你好", lyrics.lines[0].translation)
        assertEquals("he llo", lyrics.lines[0].romanization)
        assertEquals("世界", lyrics.lines[1].translation)
        assertEquals("world", lyrics.lines[1].romanization)
    }
}
