package com.musicfusion.ui.library

import com.musicfusion.ui.model.Track

/**
 * A user-selected or previously imported local audio file. The filesystem path
 * is intentionally private and never appears in UI models or toString().
 */
class LocalAudioFile(
    val id: String,
    val displayName: String,
    private val path: String,
    val sizeBytes: Long,
    internal var metadataBytes: ByteArray?,
    internal val sidecarLyrics: String? = null,
    private val metadataProvider: (() -> ByteArray?)? = null
) {
    internal fun enginePath(): String = path
    internal fun bytes(): ByteArray? = metadataBytes ?: metadataProvider?.invoke()
    internal fun releaseMetadataBytes() {
        metadataBytes = null
    }
    internal fun lyricsText(): String? = sidecarLyrics

    fun safeString(): String = "LocalAudioFile(id=$id,size=$sizeBytes)"
    override fun toString(): String = safeString()

    companion object {
        fun create(
            path: String,
            displayName: String,
            sizeBytes: Long,
            metadataBytes: ByteArray?,
            sidecarLyrics: String? = null,
            metadataProvider: (() -> ByteArray?)? = null
        ): LocalAudioFile = LocalAudioFile(
            id = stableTrackId(path, sizeBytes),
            displayName = displayName,
            path = path,
            sizeBytes = sizeBytes,
            metadataBytes = metadataBytes,
            sidecarLyrics = sidecarLyrics,
            metadataProvider = metadataProvider
        )

        fun stableTrackId(path: String, sizeBytes: Long): String {
            var hash = -0x340d631b7bdddcdbL
            val input = "$path|$sizeBytes"
            input.forEach { ch ->
                hash = hash xor ch.code.toLong()
                hash *= 0x100000001b3L
            }
            return "trk-" + hash.toULong().toString(16)
        }
    }
}

internal class ParsedAudio(
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val format: String,
    internal var artworkBytes: ByteArray?,
    val lyricsText: String?
) {
    val hasArtwork: Boolean = artworkBytes != null
}

internal object AudioMetadataParser {

    private val textFrameIds = setOf("TIT2", "TPE1", "TALB", "TLEN")
    private val utf8 = Charsets.UTF_8

    fun parse(file: LocalAudioFile): ParsedAudio {
        val bytes = file.bytes()
        val extension = file.displayName.substringAfterLast('.', "").uppercase()
        val tags = bytes?.let { parseId3(it) } ?: Id3Tags()
        val wavDuration = bytes?.let { wavDurationMs(it) } ?: 0L
        val mp3Duration = if (wavDuration == 0L) bytes?.let { mp3DurationMs(it) } ?: 0L else 0L
        val duration = tags.lengthMs ?: wavDuration.takeIf { it > 0 } ?: mp3Duration
        val fallbackTitle = file.displayName.substringBeforeLast('.').ifBlank { "未命名曲目" }
        return ParsedAudio(
            title = tags.title?.takeIf { it.isNotBlank() } ?: fallbackTitle,
            artist = tags.artist?.takeIf { it.isNotBlank() } ?: "未知艺术家",
            album = tags.album?.takeIf { it.isNotBlank() } ?: "未知专辑",
            durationMs = duration.coerceAtLeast(0),
            format = extension.ifBlank { "AUDIO" }.take(8),
            artworkBytes = tags.artworkBytes,
            lyricsText = tags.lyricsText ?: file.lyricsText()
        )
    }

    private class Id3Tags {
        var title: String? = null
        var artist: String? = null
        var album: String? = null
        var lengthMs: Long? = null
        var artworkBytes: ByteArray? = null
        var lyricsText: String? = null
    }

    private fun parseId3(bytes: ByteArray): Id3Tags {
        val tags = Id3Tags()
        if (bytes.size < 10 || bytes[0] != 'I'.code.toByte() ||
            bytes[1] != 'D'.code.toByte() || bytes[2] != '3'.code.toByte()
        ) return tags
        val version = u8(bytes, 3)
        val flags = u8(bytes, 5)
        val tagSize = syncSafe(bytes, 6)
        var pos = 10
        if (flags and 0x40 != 0 && pos + 4 <= bytes.size) {
            val extSize = if (version == 4) syncSafe(bytes, pos) else u32(bytes, pos)
            pos += extSize + 4
        }
        val end = (tagSize + 10).coerceAtMost(bytes.size)
        while (pos + 10 <= end) {
            val id = ascii(bytes, pos, 4)
            if (id.isBlank() || id[0] == '\u0000') break
            val frameSize = if (version == 4) syncSafe(bytes, pos + 4) else u32(bytes, pos + 4)
            if (frameSize <= 0 || pos + 10 + frameSize > end) break
            val start = pos + 10
            val frameEnd = start + frameSize
            when {
                id == "TIT2" -> tags.title = decodeText(bytes, start, frameEnd)
                id == "TPE1" -> tags.artist = decodeText(bytes, start, frameEnd)
                id == "TALB" -> tags.album = decodeText(bytes, start, frameEnd)
                id == "TLEN" -> {
                    val raw = decodeText(bytes, start, frameEnd)
                    tags.lengthMs = raw.filter { it.isDigit() }.toLongOrNull()
                }
                id == "APIC" -> tags.artworkBytes = parseApic(bytes, start, frameEnd)
                id == "USLT" -> tags.lyricsText = parseUslt(bytes, start, frameEnd)
            }
            pos = frameEnd
        }
        return tags
    }

    private fun parseApic(bytes: ByteArray, start: Int, end: Int): ByteArray? {
        if (start + 4 > end) return null
        val encoding = u8(bytes, start)
        var p = start + 1
        while (p < end && bytes[p] != 0.toByte()) p++
        p++
        if (p >= end) return null
        p++ // picture type
        p = skipEncodedTerminator(bytes, p, end, encoding)
        if (p >= end) return null
        val size = end - p
        if (size <= 0 || size > 2 * 1024 * 1024) return null
        return bytes.copyOfRange(p, end)
    }

    private fun parseUslt(bytes: ByteArray, start: Int, end: Int): String? {
        if (start + 4 > end) return null
        val encoding = u8(bytes, start)
        var p = start + 4 // encoding + 3-byte language
        p = skipEncodedTerminator(bytes, p, end, encoding)
        if (p >= end) return null
        return decodeTextBytes(bytes, p, end, encoding).takeIf { it.isNotBlank() }
    }

    private fun skipEncodedTerminator(bytes: ByteArray, start: Int, end: Int, encoding: Int): Int {
        var p = start
        if (encoding == 1 || encoding == 2) {
            while (p + 1 < end) {
                if (bytes[p] == 0.toByte() && bytes[p + 1] == 0.toByte()) return p + 2
                p += 2
            }
            return end
        }
        while (p < end && bytes[p] != 0.toByte()) p++
        return (p + 1).coerceAtMost(end)
    }

    private fun decodeText(bytes: ByteArray, start: Int, end: Int): String {
        if (start >= end) return ""
        val encoding = u8(bytes, start)
        return decodeTextBytes(bytes, start + 1, end, encoding)
    }

    private fun decodeTextBytes(bytes: ByteArray, start: Int, end: Int, encoding: Int): String {
        if (start >= end) return ""
        return when (encoding) {
            0 -> buildString(end - start) {
                for (i in start until end) append((bytes[i].toInt() and 0xFF).toChar())
            }
            1 -> decodeUtf16(bytes, start, end, littleEndian = true)
            2 -> decodeUtf16(bytes, start, end, littleEndian = false)
            else -> bytes.copyOfRange(start, end).decodeToString()
        }.trim('\u0000', ' ', '\n', '\r')
    }

    private fun decodeUtf16(bytes: ByteArray, start: Int, end: Int, littleEndian: Boolean): String {
        var p = start
        var little = littleEndian
        if (end - start >= 2) {
            if (bytes[start] == 0xFF.toByte() && bytes[start + 1] == 0xFE.toByte()) {
                little = true; p += 2
            } else if (bytes[start] == 0xFE.toByte() && bytes[start + 1] == 0xFF.toByte()) {
                little = false; p += 2
            }
        }
        val out = StringBuilder()
        while (p + 1 < end) {
            val lo = bytes[p].toInt() and 0xFF
            val hi = bytes[p + 1].toInt() and 0xFF
            val code = if (little) (hi shl 8) or lo else (lo shl 8) or hi
            if (code != 0) out.append(code.toChar())
            p += 2
        }
        return out.toString()
    }

    private fun wavDurationMs(bytes: ByteArray): Long {
        if (bytes.size < 44 || ascii(bytes, 0, 4) != "RIFF" || ascii(bytes, 8, 4) != "WAVE") return 0
        var p = 12
        var byteRate = 0
        var dataSize = 0
        while (p + 8 <= bytes.size) {
            val id = ascii(bytes, p, 4)
            val size = u32Le(bytes, p + 4)
            if (size < 0) return 0
            val body = p + 8
            if (id == "fmt " && body + 16 <= bytes.size) {
                byteRate = u32Le(bytes, body + 8)
            } else if (id == "data") {
                dataSize = size.coerceAtMost(bytes.size - body)
                break
            }
            p = body + size + (size and 1)
        }
        return if (byteRate > 0 && dataSize > 0) dataSize.toLong() * 1000 / byteRate else 0
    }

    private fun mp3DurationMs(bytes: ByteArray): Long {
        var p = if (bytes.size >= 10 && ascii(bytes, 0, 3) == "ID3") {
            (syncSafe(bytes, 6) + 10).coerceAtMost(bytes.size)
        } else 0
        while (p + 4 <= bytes.size) {
            if ((bytes[p].toInt() and 0xFF) == 0xFF && (bytes[p + 1].toInt() and 0xE0) == 0xE0) {
                val b1 = bytes[p + 1].toInt() and 0xFF
                val b2 = bytes[p + 2].toInt() and 0xFF
                val versionBits = (b1 shr 3) and 0x03
                val layerBits = (b1 shr 1) and 0x03
                val bitrateIndex = (b2 shr 4) and 0x0F
                val sampleIndex = (b2 shr 2) and 0x03
                if (layerBits == 1 && bitrateIndex in 1..14 && sampleIndex != 3) {
                    val bitrate = mp3BitrateKbps(versionBits, bitrateIndex)
                    if (bitrate > 0) {
                        val audioBytes = bytes.size - p
                        return audioBytes.toLong() * 8 / bitrate
                    }
                }
            }
            p++
        }
        return 0
    }

    private fun mp3BitrateKbps(versionBits: Int, index: Int): Long {
        val v1l3 = longArrayOf(0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320)
        val v2l3 = longArrayOf(0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160)
        return if (versionBits == 3) v1l3[index] else v2l3[index]
    }

    private fun u8(bytes: ByteArray, index: Int): Int =
        if (index in bytes.indices) bytes[index].toInt() and 0xFF else 0

    private fun u32(bytes: ByteArray, index: Int): Int {
        if (index + 3 >= bytes.size) return 0
        return (u8(bytes, index) shl 24) or (u8(bytes, index + 1) shl 16) or
            (u8(bytes, index + 2) shl 8) or u8(bytes, index + 3)
    }

    private fun u32Le(bytes: ByteArray, index: Int): Int {
        if (index + 3 >= bytes.size) return 0
        return u8(bytes, index) or (u8(bytes, index + 1) shl 8) or
            (u8(bytes, index + 2) shl 16) or (u8(bytes, index + 3) shl 24)
    }

    private fun syncSafe(bytes: ByteArray, index: Int): Int {
        if (index + 3 >= bytes.size) return 0
        return (u8(bytes, index) shl 21) or (u8(bytes, index + 1) shl 14) or
            (u8(bytes, index + 2) shl 7) or u8(bytes, index + 3)
    }

    private fun ascii(bytes: ByteArray, start: Int, count: Int): String {
        if (start < 0 || start + count > bytes.size) return ""
        return buildString(count) {
            for (i in start until start + count) {
                val value = bytes[i].toInt() and 0xFF
                append(if (value in 32..126) value.toChar() else '\u0000')
            }
        }
    }
}
