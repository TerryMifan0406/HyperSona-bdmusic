package com.aritxonly.bdfun.account

import com.musicfusion.ui.lyrics.LyricsParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** NetEase `you'd never know` 一类 YRC 响应：JSON 制作信息行 + 逐字行混排。 */
class NeteaseYrcNormalizeTest {
    private val raw = """
        {"t":0,"c":[{"tx":"作词: "},{"tx":"Katie Stump"},{"tx":"/"},{"tx":"Davin Kingston"}]}
        {"t":90,"c":[{"tx":"作曲: "},{"tx":"Katie Stump"}]}
        [180,1950](180,300,0)You'd (480,300,0)never (780,1350,0)know
        [3690,4830](3690,150,0)I (3840,240,0)was (4080,720,0)fighting (4800,480,0)for (5280,390,0)my (5670,540,0)life
    """.trimIndent()

    @Test fun keepsEveryTimedLyricLineAndDropsJsonCredits() {
        val normalized = normalizeNeteaseYrcText(raw)
        assertNotNull(normalized)
        val sourceLines = normalized!!.lines()
        assertEquals(2, sourceLines.size)
        assertFalse(normalized.contains("作词"))
        assertTrue(sourceLines[0].startsWith("[180,1950]<0,300,0>You'd "))
        assertTrue(sourceLines[1].startsWith("[3690,4830]<0,150,0>I "))
    }

    @Test fun parserBuildsFullLinesRatherThanOnlyTitleLine() {
        val normalized = normalizeNeteaseYrcText(raw)!!
        val parsed = LyricsParser.parse(
            text = normalized,
            source = "KRC",
            translationText = "[00:00.310]你绝不知道\n[00:03.460]我还在与死神搏斗",
        )
        assertEquals(2, parsed.lines.size)
        assertEquals("You'd never know", parsed.lines[0].text)
        assertEquals("你绝不知道", parsed.lines[0].translation)
        assertTrue(parsed.lines[1].text.startsWith("I was fighting"))
        assertEquals(3, parsed.lines[0].words.size)
    }
}
