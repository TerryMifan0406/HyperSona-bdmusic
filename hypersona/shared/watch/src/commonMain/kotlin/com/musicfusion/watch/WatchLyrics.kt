package com.musicfusion.watch

data class LyricLine(val timeMs: Long, val text: String)

/**
 * Minimal LRC parser. Only timestamped lyric lines are returned; metadata such
 * as [ar:] and [ti:] is ignored. Multiple leading timestamps on one line are
 * expanded into separate lines.
 */
object WatchLyrics {
    private val timestamp = Regex("\\[(\\d{1,3}):([0-5]?\\d)(?:[.:](\\d{1,3}))?\\]")

    fun parse(lrc: String): List<LyricLine> {
        val lines = mutableListOf<LyricLine>()
        lrc.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach
            val times = mutableListOf<Long>()
            var cursor = 0
            while (true) {
                val match = timestamp.find(line, cursor) ?: break
                if (match.range.first != cursor) break
                val minutes = match.groupValues[1].toLongOrNull() ?: return@forEach
                val seconds = match.groupValues[2].toLongOrNull() ?: return@forEach
                val fraction = match.groupValues[3]
                val fractionMs = when (fraction.length) {
                    0 -> 0L
                    1 -> fraction.toLong() * 100L
                    2 -> fraction.toLong() * 10L
                    else -> fraction.take(3).toLong()
                }
                times += minutes * 60_000L + seconds * 1_000L + fractionMs
                cursor = match.range.last + 1
            }
            if (times.isEmpty()) return@forEach
            val text = line.substring(cursor).trim()
            times.forEach { time -> lines += LyricLine(time, text) }
        }
        return lines.sortedBy { it.timeMs }
    }

    /** Returns the last line whose timestamp is at or before [positionMs]. */
    fun activeIndex(lines: List<LyricLine>, positionMs: Long): Int {
        var low = 0
        var high = lines.lastIndex
        var result = -1
        while (low <= high) {
            val middle = (low + high) ushr 1
            if (lines[middle].timeMs <= positionMs) {
                result = middle
                low = middle + 1
            } else {
                high = middle - 1
            }
        }
        return result
    }

    fun activeLine(lines: List<LyricLine>, positionMs: Long): LyricLine? =
        lines.getOrNull(activeIndex(lines, positionMs))
}
