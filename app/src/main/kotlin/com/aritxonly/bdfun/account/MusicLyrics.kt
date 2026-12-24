package com.aritxonly.bdfun.account

data class MusicLyricWord(val text: String, val startMs: Long, val endMs: Long? = null)
data class MusicLyricLine(
    val text: String,
    val startMs: Long,
    val endMs: Long? = null,
    val words: List<MusicLyricWord> = emptyList(),
    val translation: String? = null,
    val romanization: String? = null,
)

/** bdFun view-model projection over HyperSona's original lyric parser source. */
object MusicLyricsParser {
    fun parse(payload: HyperSonaLyrics?): List<MusicLyricLine> {
        if (payload == null) return emptyList()
        return com.musicfusion.ui.lyrics.LyricsParser.parse(
            text = payload.text,
            source = if (payload.text.lineSequence().any { it.trim().matches(Regex("""^\[\d+,\d+].*""")) }) "KRC" else "LRC",
            translationText = payload.translation,
            romaText = payload.romanization,
        ).lines.map { line ->
            MusicLyricLine(
                text = line.text,
                startMs = line.startMs,
                endMs = line.endMs,
                words = line.words.map { MusicLyricWord(it.text, it.startMs, it.endMs) },
                translation = line.translation,
                romanization = line.romanization,
            )
        }
    }
}
