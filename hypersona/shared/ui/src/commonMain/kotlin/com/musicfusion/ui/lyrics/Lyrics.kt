package com.musicfusion.ui.lyrics

data class LyricsWord(
    val text: String,
    val startMs: Long,
    val endMs: Long? = null,
)

data class LyricsLine(
    val text: String,
    val startMs: Long,
    val endMs: Long? = null,
    val words: List<LyricsWord> = emptyList(),
    val translation: String? = null,
    val romanization: String? = null,
)

data class Lyrics(
    val lines: List<LyricsLine>,
    val source: String = "LRC",
    val title: String? = null,
    val artist: String? = null,
) {
    val isEmpty: Boolean get() = lines.isEmpty()
    fun safeString(): String = "Lyrics(lines=${lines.size},source=$source)"
    override fun toString(): String = safeString()
}

/**
 * Unified LRC / KRC parser used by the MD3Music-style renderer.
 *
 * It keeps the original local LRC API, while adding the parts required by the
 * upstream lyric pipeline:
 * - KRC `[start,duration]<offset,duration,property>word`
 * - enhanced LRC `<mm:ss.xxx>` and per-word `[mm:ss.xxx]`
 * - same-timestamp translation / romanization rows
 * - external translation / romanization LRC merging (500ms tolerance)
 */
object LyricsParser {

    private val krcLinePattern = Regex("""^\[(\d+),(\d+)](.*)$""")
    private val krcWordPattern = Regex("""<(-?\d+),(-?\d+)(?:,-?\d+)?>""")
    private val metadataPrefixPattern = Regex("""^\[[A-Za-z][A-Za-z0-9]*:""")
    private val metadataValuePattern = Regex("""^\[(ti|ar|al|by|offset|language|kana|sign|hash):(.*)]$""", RegexOption.IGNORE_CASE)
    private val timestampPattern = Regex("""[\[<](\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?[\]>]""")
    private val offsetPattern = Regex("""^\[offset:([+-]?\d+)]$""", RegexOption.IGNORE_CASE)

    fun parse(
        text: String?,
        source: String = "",
        translationText: String? = null,
        romaText: String? = null,
    ): Lyrics {
        if (text.isNullOrBlank()) return Lyrics(emptyList(), source.ifBlank { "LRC" })
        val metadata = extractMetadata(text)
        val isKrc = detectKrc(text)
        var lines = if (isKrc) parseKrc(text) else parseLrc(text)
        if (!translationText.isNullOrBlank()) {
            lines = mergeAux(lines, translationText, isRoma = false)
        }
        if (!romaText.isNullOrBlank()) {
            lines = mergeAux(lines, romaText, isRoma = true)
        }
        val normalized = normalizeEndTimes(lines.sortedBy { it.startMs })
        return Lyrics(
            lines = normalized,
            source = source.ifBlank { if (isKrc) "KRC" else "LRC" },
            title = metadata.first,
            artist = metadata.second,
        )
    }

    private fun detectKrc(text: String): Boolean {
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty() || isMetadata(line)) continue
            return krcLinePattern.matches(line)
        }
        return false
    }

    private fun extractMetadata(text: String): Pair<String?, String?> {
        var title: String? = null
        var artist: String? = null
        for (raw in text.lineSequence()) {
            val match = metadataValuePattern.find(raw.trim()) ?: continue
            when (match.groupValues[1].lowercase()) {
                "ti" -> title = match.groupValues[2].trim().ifBlank { null }
                "ar" -> artist = match.groupValues[2].trim().ifBlank { null }
            }
        }
        return title to artist
    }

    private fun parseKrc(text: String): List<LyricsLine> {
        val lines = mutableListOf<LyricsLine>()
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty() || isMetadata(line)) continue
            val match = krcLinePattern.matchEntire(line)
            if (match == null) {
                val wordMatches = krcWordPattern.findAll(line).toList()
                if (wordMatches.isNotEmpty() && lines.isNotEmpty() &&
                    lines.last().text != "\u00A0"
                ) {
                    val last = lines.removeAt(lines.lastIndex)
                    val extra = parseKrcWords(line, last.startMs)
                    val stripped = line.replace(krcWordPattern, "").trim()
                    if (extra.isNotEmpty() || stripped.isNotEmpty()) {
                        lines += last.copy(
                            text = last.text + stripped,
                            words = if (extra.isEmpty()) last.words else last.words + extra,
                        )
                    } else {
                        lines += last
                    }
                }
                continue
            }
            val startMs = match.groupValues[1].toLongOrNull() ?: continue
            val durationMs = match.groupValues[2].toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            val rest = match.groupValues[3]
            val words = parseKrcWords(rest, startMs)
            val plain = rest.replace(krcWordPattern, "").trim()
            val lineText = when {
                words.isNotEmpty() -> words.joinToString("") { it.text }
                plain.isNotEmpty() -> plain
                else -> "\u00A0"
            }
            lines += LyricsLine(
                text = lineText,
                startMs = startMs,
                endMs = if (durationMs > 0) startMs + durationMs else null,
                words = words,
            )
        }
        return lines
    }

    private fun parseKrcWords(rest: String, lineStartMs: Long): List<LyricsWord> {
        val matches = krcWordPattern.findAll(rest).toList()
        if (matches.isEmpty()) return emptyList()
        val words = mutableListOf<LyricsWord>()
        for (index in matches.indices) {
            val match = matches[index]
            val offset = match.groupValues[1].toLongOrNull() ?: continue
            val duration = match.groupValues[2].toLongOrNull()?.coerceAtLeast(0L) ?: continue
            val textEnd = matches.getOrNull(index + 1)?.range?.first ?: rest.length
            val wordText = rest.substring(match.range.last + 1, textEnd)
            if (wordText.isEmpty()) continue
            val wordStart = lineStartMs + offset
            words += LyricsWord(
                text = wordText,
                startMs = wordStart,
                endMs = if (duration > 0) wordStart + duration else null,
            )
        }
        return words
    }

    private fun parseLrc(text: String): List<LyricsLine> {
        var offsetMs = 0L
        for (raw in text.lineSequence()) {
            val offsetMatch = offsetPattern.matchEntire(raw.trim()) ?: continue
            offsetMs = offsetMatch.groupValues[1].toLongOrNull() ?: 0L
            break
        }
        val rawLines = mutableListOf<LyricsLine>()
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty() || isMetadata(line)) continue
            val matches = timestampPattern.findAll(line).toList()
            if (matches.isEmpty()) continue

            if (matches.size > 1 && hasTextBetweenMatches(line, matches)) {
                parseWordLevelLrc(line, matches, offsetMs)?.let { rawLines += it }
                continue
            }

            val textValue = line.substring(matches.last().range.last + 1).trim()
            val displayText = if (textValue.isEmpty()) "\u00A0" else textValue
            for (match in matches) {
                val startMs = timestampMs(match.groupValues) - offsetMs
                rawLines += LyricsLine(
                    text = displayText,
                    startMs = startMs.coerceAtLeast(0L),
                )
            }
        }
        return mergeDuplicateTimestampLines(rawLines)
    }

    private fun hasTextBetweenMatches(line: String, matches: List<MatchResult>): Boolean {
        for (index in 0 until matches.lastIndex) {
            val between = line.substring(matches[index].range.last + 1, matches[index + 1].range.first)
            if (between.isNotBlank()) return true
        }
        return false
    }

    private fun parseWordLevelLrc(
        line: String,
        matches: List<MatchResult>,
        offsetMs: Long,
    ): LyricsLine? {
        val firstToken = matches.first().value
        val hasAngleToken = matches.any { it.value.startsWith("<") }
        val firstGap = if (matches.size > 1) {
            line.substring(matches.first().range.last + 1, matches[1].range.first)
        } else {
            ""
        }
        val skipFirstLineMarker =
            firstToken.startsWith("[") && hasAngleToken && firstGap.isBlank()

        val words = mutableListOf<LyricsWord>()
        for (index in matches.indices) {
            if (index == 0 && skipFirstLineMarker) continue
            val match = matches[index]
            val textEnd = matches.getOrNull(index + 1)?.range?.first ?: line.length
            val wordText = line.substring(match.range.last + 1, textEnd)
            if (wordText.isEmpty()) continue
            val startMs = (timestampMs(match.groupValues) - offsetMs).coerceAtLeast(0L)
            val nextMatch = matches.getOrNull(index + 1)
            val endMs = nextMatch?.let {
                (timestampMs(it.groupValues) - offsetMs).coerceAtLeast(0L)
            }
            words += LyricsWord(
                text = wordText,
                startMs = startMs,
                endMs = endMs?.takeIf { it >= startMs },
            )
        }
        if (words.isEmpty()) return null
        return LyricsLine(
            text = words.joinToString("") { it.text },
            startMs = words.first().startMs,
            words = words,
        )
    }

    private fun mergeDuplicateTimestampLines(lines: List<LyricsLine>): List<LyricsLine> {
        if (lines.isEmpty()) return lines
        val output = mutableListOf<LyricsLine>()
        var index = 0
        while (index < lines.size) {
            var end = index + 1
            while (end < lines.size && lines[end].startMs == lines[index].startMs) end++
            if (end - index == 1) {
                output += lines[index]
                index = end
                continue
            }
            val run = lines.subList(index, end)
            val main = run.firstOrNull { it.words.isNotEmpty() } ?: run.first()
            val aux = run.filter {
                it !== main &&
                    it.text != "\u00A0" &&
                    it.text.isNotBlank()
            }
            val translation = main.translation?.takeIf { it.isNotBlank() }
                ?: aux.getOrNull(0)?.text?.trim()?.takeIf { it.isNotEmpty() }
            val roma = main.romanization?.takeIf { it.isNotBlank() }
                ?: aux.getOrNull(1)?.text?.trim()?.takeIf { it.isNotEmpty() }
            output += main.copy(
                translation = translation,
                romanization = roma,
            )
            index = end
        }
        return output
    }

    private fun mergeAux(
        lines: List<LyricsLine>,
        auxText: String,
        isRoma: Boolean,
    ): List<LyricsLine> {
        if (lines.isEmpty() || auxText.isBlank()) return lines
        val parsed = parseLrc(auxText)
        val sequential = if (parsed.isEmpty()) {
            auxText.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .map { LyricsLine(text = it, startMs = 0L) }
                .toList()
        } else {
            parsed
        }
        if (sequential.isEmpty()) return lines
        val hasTimestamps = sequential.any { it.startMs > 0L }
        var cursor = 0
        return lines.mapIndexed { index, line ->
            val matched = if (hasTimestamps) {
                while (cursor + 1 < sequential.size) {
                    val current = kotlin.math.abs(sequential[cursor].startMs - line.startMs)
                    val next = kotlin.math.abs(sequential[cursor + 1].startMs - line.startMs)
                    if (next < current) cursor++ else break
                }
                sequential[cursor]
                    .takeIf { kotlin.math.abs(it.startMs - line.startMs) <= 500L }
                    ?.text
            } else {
                sequential.getOrNull(index)?.text
            }
            when {
                matched.isNullOrBlank() -> line
                isRoma && line.romanization.isNullOrBlank() ->
                    line.copy(romanization = matched.trim())
                !isRoma && line.translation.isNullOrBlank() ->
                    line.copy(translation = matched.trim())
                else -> line
            }
        }
    }

    private fun normalizeEndTimes(lines: List<LyricsLine>): List<LyricsLine> {
        return lines.mapIndexed { index, line ->
            val nextStart = lines.getOrNull(index + 1)?.startMs
            val lineEnd = line.endMs
                ?.takeIf { it > line.startMs }
                ?: nextStart?.takeIf { it > line.startMs }
            val words = line.words.mapIndexed { wordIndex, word ->
                val nextWordStart = line.words.getOrNull(wordIndex + 1)?.startMs
                val wordEnd = word.endMs
                    ?.takeIf { it >= word.startMs }
                    ?: nextWordStart?.takeIf { it >= word.startMs }
                    ?: lineEnd?.takeIf { it >= word.startMs }
                if (word.endMs == wordEnd) word else word.copy(endMs = wordEnd)
            }
            if (line.endMs == lineEnd && words == line.words) line
            else line.copy(endMs = lineEnd, words = words)
        }
    }

    private fun isMetadata(line: String): Boolean {
        if (metadataPrefixPattern.containsMatchIn(line)) return true
        return line.startsWith("[id:", ignoreCase = true) ||
            line.startsWith("[ar:", ignoreCase = true) ||
            line.startsWith("[ti:", ignoreCase = true) ||
            line.startsWith("[by:", ignoreCase = true) ||
            line.startsWith("[hash:", ignoreCase = true) ||
            line.startsWith("[al:", ignoreCase = true) ||
            line.startsWith("[sign:", ignoreCase = true) ||
            line.startsWith("[qq:", ignoreCase = true) ||
            line.startsWith("[total:", ignoreCase = true) ||
            line.startsWith("[offset:", ignoreCase = true) ||
            line.startsWith("[language:", ignoreCase = true) ||
            line.startsWith("[kana:", ignoreCase = true)
    }

    private fun timestampMs(groups: List<String>): Long {
        val minutes = groups.getOrNull(1)?.toLongOrNull() ?: 0L
        val seconds = groups.getOrNull(2)?.toLongOrNull() ?: 0L
        val fractionRaw = groups.getOrNull(3).orEmpty()
        val fraction = when (fractionRaw.length) {
            1 -> fractionRaw.toLongOrNull()?.times(100) ?: 0L
            2 -> fractionRaw.toLongOrNull()?.times(10) ?: 0L
            3 -> fractionRaw.toLongOrNull() ?: 0L
            else -> 0L
        }
        return minutes * 60_000 + seconds * 1_000 + fraction
    }
}

class LyricsTimeline(private val lyrics: Lyrics) {

    fun currentLineIndex(positionMs: Long): Int {
        if (lyrics.lines.isEmpty()) return -1
        var low = 0
        var high = lyrics.lines.lastIndex
        var result = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lyrics.lines[mid].startMs <= positionMs) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return result
    }

    fun currentWordIndex(lineIndex: Int, positionMs: Long): Int {
        val line = lyrics.lines.getOrNull(lineIndex) ?: return -1
        var result = -1
        for (index in line.words.indices) {
            if (line.words[index].startMs <= positionMs) result = index else break
        }
        return result
    }

    fun lineAt(positionMs: Long): LyricsLine? =
        lyrics.lines.getOrNull(currentLineIndex(positionMs))
}

fun formatDuration(ms: Long): String {
    val safe = ms.coerceAtLeast(0)
    val totalSeconds = safe / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "$minutes:${seconds.toString().padStart(2, '0')}"
}
