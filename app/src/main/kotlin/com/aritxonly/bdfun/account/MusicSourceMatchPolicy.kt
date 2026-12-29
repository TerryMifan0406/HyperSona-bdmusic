package com.aritxonly.bdfun.account

import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs

internal data class MusicSourceCandidate(
    val provider: HyperSonaProvider? = null,
    val track: HyperSonaTrack,
    /** LX source key (kw/mg/...) for fallback platforms outside HyperSonaProvider. */
    val lxSource: String? = null,
    val lxMusicInfo: JSONObject? = null,
) {
    val label: String get() = provider?.name ?: lxSource?.uppercase(Locale.ROOT).orEmpty()
}

internal data class LxFallbackTrack(
    val source: String,
    val track: HyperSonaTrack,
    val musicInfo: JSONObject? = null,
)

/**
 * Port of lx-music-mobile's `findMusic` matching rules from `src/utils/musicSdk/index.js`.
 * Keeps the original name/singer/album/duration normalization and ranking buckets so that
 * automatic source fallback picks the same alternative-platform track LX Music would pick.
 */
internal object MusicSourceMatchPolicy {
    private val SINGER_SPLIT = Regex("""[、&;；/,，|]""")
    private val FILTERED_CHARS = setOf(
        '\'', '.', ',', '，', '&', '"', '、', '(', ')', '（', '）',
        '`', '~', '-', '<', '>', '|', '/', ']', '[', '!', '！',
    )
    private val VERSION_KEYWORDS = listOf(
        "instrumental", "inst", "karaoke", "backing track", "minus one", "minus vocal",
        "no vocal", "off vocal", "vocal removed", "伴奏", "伴唱", "卡拉ok", "纯音乐", "无人声",
        "去人声", "消音",
        "live", "concert", "tour", "festival", "stage", "session", "现场", "演唱会", "巡演", "音乐会",
        "cover", "tribute", "rendition", "remake", "翻唱", "致敬", "改编",
        "remix", "mix", "club", "dance", "extended", "house", "edm", "dj", "dub", "trap",
        "混音", "重混", "电音",
        "acoustic", "unplugged", "stripped", "原声", "不插电",
        "demo", "小样", "试听",
        "slowed", "slowed reverb", "sped up", "speed up", "nightcore", "慢速", "加速", "变速",
        "piano", "guitar", "orchestra", "symphony", "violin", "钢琴", "吉他", "管弦乐", "小提琴",
    )

    private data class NormalizedTrack(
        val candidate: MusicSourceCandidate,
        val name: String,
        val singer: String,
        val album: String,
        val seconds: Int,
        val interval: String,
    )

    fun rank(
        sourceProvider: HyperSonaProvider,
        title: String,
        artist: String,
        album: String,
        durationMs: Long?,
        results: Map<HyperSonaProvider, List<HyperSonaTrack>>,
        externalResults: Map<String, List<LxFallbackTrack>> = emptyMap(),
    ): List<MusicSourceCandidate> {
        val originalSourceKey = LxSourcePolicy.lxSourceKey(sourceProvider)
        val groups = mutableListOf<Pair<String, List<Pair<HyperSonaTrack, MusicSourceCandidate>>>>()
        for ((provider, tracks) in results) {
            if (provider == sourceProvider) continue
            groups += provider.name to tracks.map { track ->
                track to MusicSourceCandidate(provider = provider, track = track)
            }
        }
        for ((sourceKey, tracks) in externalResults) {
            if (sourceKey == originalSourceKey) continue
            groups += sourceKey to tracks.map { item ->
                item.track to MusicSourceCandidate(
                    provider = null,
                    track = item.track,
                    lxSource = item.source,
                    lxMusicInfo = item.musicInfo,
                )
            }
        }
        return rankGroups(sourceProvider.name, title, artist, album, durationMs, groups)
    }

    private fun rankGroups(
        sourceLabel: String,
        title: String,
        artist: String,
        album: String,
        durationMs: Long?,
        groups: List<Pair<String, List<Pair<HyperSonaTrack, MusicSourceCandidate>>>>,
    ): List<MusicSourceCandidate> {
        val originalName = filterChars(title).lowercase()
        val originalSinger = filterChars(sortSingers(artist)).lowercase()
        val originalAlbum = filterChars(album).lowercase()
        val originalSeconds = secondsOf(durationMs)
        val originalInterval = intervalOf(originalSeconds)
        if (originalName.isBlank() && originalSinger.isBlank()) return emptyList()

        val matched = mutableListOf<NormalizedTrack>()
        for ((sourceKey, entries) in groups) {
            if (sourceKey.equals(sourceLabel, ignoreCase = true)) continue
            val normalized = entries.mapNotNull { (track, candidate) ->
                val name = filterChars(track.title).lowercase()
                val singer = filterChars(sortSingers(track.artist)).lowercase()
                val seconds = secondsOf(track.durationMs)
                NormalizedTrack(
                    candidate = candidate,
                    name = name,
                    singer = singer,
                    album = filterChars(track.album).lowercase(),
                    seconds = seconds,
                    interval = intervalOf(seconds),
                )
            }
            val picked = normalized.firstOrNull { item ->
                intervalCompatible(originalSeconds, item.seconds) &&
                    item.name == originalName &&
                    singerIncludes(originalSinger, item.singer)
            } ?: normalized.firstOrNull { item ->
                intervalCompatible(originalSeconds, item.seconds) &&
                    item.singer == originalSinger &&
                    nameIncludes(originalName, item.name)
            } ?: normalized.firstOrNull { item ->
                intervalCompatible(originalSeconds, item.seconds) &&
                    albumEquals(originalAlbum, item.album) &&
                    singerIncludes(originalSinger, item.singer) &&
                    nameIncludes(originalName, item.name)
            }
            if (picked != null) matched += picked
        }
        if (matched.isEmpty()) return emptyList()

        fun bucket(item: NormalizedTrack): Int = when {
            item.singer == originalSinger && item.name == originalName && item.interval == originalInterval -> 0
            item.name == originalName && item.singer == originalSinger && item.album == originalAlbum -> 1
            item.singer == originalSinger && item.name == originalName -> 2
            item.name == originalName && item.interval == originalInterval -> 3
            item.singer == originalSinger && item.interval == originalInterval -> 4
            item.interval == originalInterval -> 5
            item.name == originalName -> 6
            item.singer == originalSinger -> 7
            item.album == originalAlbum -> 8
            else -> 9
        }
        // sortedWith is stable, so providers keep their original search order inside each bucket.
        return matched.sortedBy(::bucket).map { it.candidate }
    }

    private fun sortSingers(value: String): String {
        val raw = value.trim()
        if (raw.isEmpty()) return ""
        val parts = raw.split(SINGER_SPLIT).map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size <= 1) return raw
        return parts.sorted().joinToString("、")
    }

    private fun filterChars(value: String): String = buildString {
        for (ch in value) {
            if (ch.isWhitespace() || ch in FILTERED_CHARS) continue
            append(ch)
        }
    }

    private fun secondsOf(durationMs: Long?): Int =
        ((durationMs ?: 0L).coerceAtLeast(0L) / 1000L).toInt()

    private fun intervalOf(seconds: Int): String {
        if (seconds <= 0) return ""
        return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
    }

    private fun intervalCompatible(original: Int, candidate: Int): Boolean {
        if (original <= 0 || candidate <= 0) return true
        return abs(original - candidate) <= 5
    }

    private fun singerIncludes(original: String, candidate: String): Boolean {
        if (original.isEmpty()) return true
        return original.contains(candidate) || candidate.contains(original)
    }

    private fun nameIncludes(original: String, candidate: String): Boolean {
        if (original.isEmpty() || candidate.isEmpty()) return false
        if (!(original.contains(candidate) || candidate.contains(original))) return false
        for (keyword in VERSION_KEYWORDS) {
            if (original.contains(keyword) != candidate.contains(keyword)) return false
        }
        return true
    }

    private fun albumEquals(original: String, candidate: String): Boolean =
        original.isEmpty() || original == candidate
}
