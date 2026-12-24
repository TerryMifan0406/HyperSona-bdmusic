package com.musicfusion.ui.library

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class AudioMetadataTest {

    @Test
    fun readsWavHeaderAndFallbackMetadata() {
        val file = LocalAudioFile.create(
            path = "C:/test/tone.wav",
            displayName = "tone.wav",
            sizeBytes = 44L + 176_400L,
            metadataBytes = wavBytes()
        )
        val parsed = AudioMetadataParser.parse(file)
        assertEquals("tone", parsed.title)
        assertEquals("未知艺术家", parsed.artist)
        assertEquals("WAV", parsed.format)
        assertEquals(1_000, parsed.durationMs)
    }

    @Test
    fun readsId3TextFramesAndArtwork() {
        val file = LocalAudioFile.create(
            path = "C:/test/song.mp3",
            displayName = "song.mp3",
            sizeBytes = 100_000,
            metadataBytes = id3Bytes()
        )
        val parsed = AudioMetadataParser.parse(file)
        assertEquals("ID3 Title", parsed.title)
        assertEquals("ID3 Artist", parsed.artist)
        assertEquals("ID3 Album", parsed.album)
        assertEquals("MP3", parsed.format)
        assertNotNull(parsed.artworkBytes)
        assertTrue(parsed.artworkBytes!!.contentEquals(byteArrayOf(1, 2, 3, 4)))
    }

    private fun wavBytes(): ByteArray {
        val dataSize = 176_400
        val bytes = ByteArray(44 + dataSize)
        putAscii(bytes, 0, "RIFF")
        putLe32(bytes, 4, 36 + dataSize)
        putAscii(bytes, 8, "WAVE")
        putAscii(bytes, 12, "fmt ")
        putLe32(bytes, 16, 16)
        putLe16(bytes, 20, 1)
        putLe16(bytes, 22, 2)
        putLe32(bytes, 24, 44_100)
        putLe32(bytes, 28, 176_400)
        putLe16(bytes, 32, 4)
        putLe16(bytes, 34, 16)
        putAscii(bytes, 36, "data")
        putLe32(bytes, 40, dataSize)
        return bytes
    }

    private fun id3Bytes(): ByteArray {
        val tit2 = textFrame("TIT2", "ID3 Title")
        val tpe1 = textFrame("TPE1", "ID3 Artist")
        val talb = textFrame("TALB", "ID3 Album")
        val apic = apicFrame()
        val frames = tit2 + tpe1 + talb + apic
        val header = ByteArray(10)
        putAscii(header, 0, "ID3")
        header[3] = 3
        header[4] = 0
        header[5] = 0
        putSyncSafe(header, 6, frames.size)
        return header + frames
    }

    private fun textFrame(id: String, value: String): ByteArray {
        val data = byteArrayOf(3) + value.encodeToByteArray()
        return frame(id, data)
    }

    private fun apicFrame(): ByteArray {
        val image = byteArrayOf(1, 2, 3, 4)
        val mime = "image/png".encodeToByteArray() + byteArrayOf(0)
        val data = byteArrayOf(0) + mime + byteArrayOf(3, 0) + image
        return frame("APIC", data)
    }

    private fun frame(id: String, data: ByteArray): ByteArray {
        val out = ByteArray(10 + data.size)
        putAscii(out, 0, id)
        putBe32(out, 4, data.size)
        data.copyInto(out, 10)
        return out
    }

    private fun putAscii(bytes: ByteArray, offset: Int, value: String) {
        value.forEachIndexed { index, ch -> bytes[offset + index] = ch.code.toByte() }
    }

    private fun putLe16(bytes: ByteArray, offset: Int, value: Int) {
        bytes[offset] = (value and 0xFF).toByte()
        bytes[offset + 1] = ((value ushr 8) and 0xFF).toByte()
    }

    private fun putLe32(bytes: ByteArray, offset: Int, value: Int) {
        for (i in 0 until 4) bytes[offset + i] = ((value ushr (8 * i)) and 0xFF).toByte()
    }

    private fun putBe32(bytes: ByteArray, offset: Int, value: Int) {
        for (i in 0 until 4) bytes[offset + i] = ((value ushr (8 * (3 - i))) and 0xFF).toByte()
    }

    private fun putSyncSafe(bytes: ByteArray, offset: Int, value: Int) {
        bytes[offset] = ((value ushr 21) and 0x7F).toByte()
        bytes[offset + 1] = ((value ushr 14) and 0x7F).toByte()
        bytes[offset + 2] = ((value ushr 7) and 0x7F).toByte()
        bytes[offset + 3] = (value and 0x7F).toByte()
    }
}
