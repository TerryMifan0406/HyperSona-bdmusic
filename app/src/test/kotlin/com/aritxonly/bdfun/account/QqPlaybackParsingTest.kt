package com.aritxonly.bdfun.account

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QqPlaybackParsingTest {
    private val mediaId = "mediaId1234567"

    @Test fun fullFilenameIncludesSongMidAndMediaMidSegments() {
        assertEquals(
            "M500songmidABCmediaId1234567.mp3",
            qqFullPlaybackFilename("M500", "songmidABC", mediaId, ".mp3"),
        )
        assertEquals(
            "F000songmidABCsongmidABC.flac",
            qqFullPlaybackFilename("F000", "songmidABC", " ", ".flac"),
        )
    }

    @Test fun previewFilenameRequiresFourteenCharacterMediaId() {
        assertEquals("RS02mediaId1234567.mp3", qqPreviewPlaybackFilename(mediaId))
        assertEquals("RS02mediaId1234567.mp3", qqPreviewPlaybackFilename("  $mediaId  "))
        assertNull(qqPreviewPlaybackFilename(null))
        assertNull(qqPreviewPlaybackFilename(""))
        assertNull(qqPreviewPlaybackFilename("songmidABC"))
        assertNull(qqPreviewPlaybackFilename("mediaId-123456"))
        assertTrue(qqPlaybackFileNameIsTrial("RS02mediaId1234567.mp3"))
        assertFalse(qqPlaybackFileNameIsTrial("M500songmidABCmediaId1234567.mp3"))
    }

    @Test fun usesDefaultStreamDomainWhenSipIsEmpty() {
        val root = JSONObject(
            """{"req_0":{"code":0,"data":{"sip":[],"midurlinfo":[
                {"purl":"M500songmidABCmediaId1234567.mp3?vkey=abc"}]}}}""",
        )
        val parsed = parseQqPlaybackEnvelope(root)
        assertEquals(
            "http://dl.stream.qqmusic.qq.com/M500songmidABCmediaId1234567.mp3?vkey=abc",
            parsed.url,
        )
        assertFalse(parsed.isTrial)
    }

    @Test fun skipsWsSipAndJoinsPreviewUrl() {
        val root = JSONObject(
            """{"req_0":{"code":0,"data":{
                "sip":["http://ws.stream.qqmusic.qq.com/","http://isure.stream.qqmusic.qq.com/"],
                "midurlinfo":[{"purl":"RS02mediaId1234567.mp3?vkey=trial"}]}}}""",
        )
        val parsed = parseQqPlaybackEnvelope(root)
        assertEquals(
            "http://isure.stream.qqmusic.qq.com/RS02mediaId1234567.mp3?vkey=trial",
            parsed.url,
        )
        assertTrue(parsed.isTrial)
    }

    @Test fun previewRequestAlwaysMarksTrialEvenForM500Purl() {
        val root = JSONObject(
            """{"req_0":{"code":0,"data":{"sip":["http://isure.stream.qqmusic.qq.com/"],
                "midurlinfo":[{"purl":"M500songmidABCmediaId1234567.mp3?vkey=abc"}]}}}""",
        )
        assertTrue(parseQqPlaybackEnvelope(root, previewRequested = true).isTrial)
        assertFalse(parseQqPlaybackEnvelope(root, previewRequested = false).isTrial)
    }

    @Test fun fallsBackToOpi30sUrlAndAppendsMissingVkey() {
        val root = JSONObject(
            """{"req_0":{"code":0,"data":{"sip":["http://isure.stream.qqmusic.qq.com/"],
                "midurlinfo":[{"purl":"","opi30surl":"M500songmidABCmediaId1234567.mp3","vkey":"vk"}]}}}""",
        )
        val parsed = parseQqPlaybackEnvelope(root)
        assertEquals(
            "http://isure.stream.qqmusic.qq.com/M500songmidABCmediaId1234567.mp3?vkey=vk",
            parsed.url,
        )
        assertTrue(parsed.isTrial)
    }

    @Test fun noPurlOrOpiReturnsNull() {
        val root = JSONObject(
            """{"req_0":{"code":0,"data":{"sip":["http://isure.stream.qqmusic.qq.com/"],
                "midurlinfo":[{"purl":"","opi30surl":"","result":104003}]}}}""",
        )
        val parsed = parseQqPlaybackEnvelope(root)
        assertNull(parsed.url)
        assertFalse(parsed.isTrial)
    }
}
