package com.aritxonly.bdfun.account

import com.musicfusion.ui.lyrics.LyricsParser
import org.json.JSONObject
import java.util.Locale

/**
 * Builds the canonical lyricInfo JSON consumed by the system media session / LyricInfo clients.
 * Providers hand back KRC, QQ LRC with metadata, or Netease YRC; the broadcast contract expects
 * normalized [mm:ss.mmm] lanes and separate translation/roma lanes.
 */
internal fun buildLyricInfoPayload(track: HyperSonaTrack, lyrics: HyperSonaLyrics?): String {
    fun tag(ms: Long, word: Boolean = false): String {
        val time = ms.coerceAtLeast(0L)
        val value = String.format(
            Locale.ROOT,
            "%02d:%02d.%03d",
            time / 60_000,
            (time / 1_000) % 60,
            time % 1_000,
        )
        return if (word) "<$value>" else "[$value]"
    }

    val raw = lyrics?.text.orEmpty()
    val source = if (raw.lineSequence().any { it.trim().matches(Regex("""^\[\d+,\d+].*""")) }) "KRC" else "LRC"
    val parsed = if (raw.isBlank()) null else LyricsParser.parse(
        text = raw,
        source = source,
        translationText = lyrics?.translation,
        romaText = lyrics?.romanization,
    )
    var lines = parsed?.lines.orEmpty().take(2000)
    while (lines.isNotEmpty() &&
        lines.sumOf {
            it.text.length + (it.translation?.length ?: 0) + (it.romanization?.length ?: 0) +
                it.words.sumOf { word -> word.text.length + 16 }
        } > 40_000
    ) {
        lines = lines.take(lines.size / 2)
    }
    val result = JSONObject()
        .put("title", track.title)
        .put("artist", track.artist)
        .put("album", track.album)
        .put("songId", track.id)
        .put("lyric", lines.joinToString("\n") { tag(it.startMs) + it.text })
    if (lines.any { it.words.isNotEmpty() }) {
        result.put(
            "rawLyric",
            lines.joinToString("\n") { line ->
                tag(line.startMs) + if (line.words.isEmpty()) line.text else {
                    line.words.joinToString("") { word -> tag(word.startMs, word = true) + word.text }
                }
            },
        )
    }
    result.put(
        "translation",
        lines.filter { !it.translation.isNullOrBlank() }
            .joinToString("\n") { tag(it.startMs) + it.translation },
    )
    result.put(
        "roma",
        lines.filter { !it.romanization.isNullOrBlank() }
            .joinToString("\n") { tag(it.startMs) + it.romanization },
    )
    return result.toString()
}
