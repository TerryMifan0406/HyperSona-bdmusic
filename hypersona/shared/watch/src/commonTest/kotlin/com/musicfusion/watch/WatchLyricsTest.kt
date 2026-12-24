package com.musicfusion.watch

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WatchLyricsTest {

    @Test
    fun parsesTimestampsMetadataAndFractions() {
        val lrc = """
            [ar:Artist]
            [ti:Song]
            [00:01.50]First line
            [00:03]Second line
            [00:04.123][00:06.5]Repeated
            [01:02.07]Late line
        """.trimIndent()
        val lines = WatchLyrics.parse(lrc)
        assertEquals(
            listOf(1_500L, 3_000L, 4_123L, 6_500L, 62_070L),
            lines.map { it.timeMs }
        )
        assertEquals("First line", lines.first().text)
        assertEquals("Late line", lines.last().text)
        assertEquals(2, lines.count { it.text == "Repeated" })
    }

    @Test
    fun ignoresUntimestampedAndMalformedLines() {
        val lines = WatchLyrics.parse(
            """
            plain text
            [00:xx]bad
            [99:99.99]invalid seconds
            [00:02.00]valid
            """.trimIndent()
        )
        assertEquals(listOf(LyricLine(2_000, "valid")), lines)
        assertNull(WatchLyrics.activeLine(lines, 1_999))
    }

    @Test
    fun findsActiveLineAtBoundariesAndBeyondEnd() {
        val lines = WatchLyrics.parse(
            """
            [00:00.00]零
            [00:02.00]二
            [00:04.00]四
            """.trimIndent()
        )
        assertEquals(-1, WatchLyrics.activeIndex(lines, -1))
        assertEquals("零", WatchLyrics.activeLine(lines, 0)?.text)
        assertEquals("零", WatchLyrics.activeLine(lines, 1_999)?.text)
        assertEquals("二", WatchLyrics.activeLine(lines, 2_000)?.text)
        assertEquals("四", WatchLyrics.activeLine(lines, 99_000)?.text)
    }
}
