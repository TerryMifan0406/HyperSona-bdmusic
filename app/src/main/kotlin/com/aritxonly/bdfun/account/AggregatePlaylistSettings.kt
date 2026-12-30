package com.aritxonly.bdfun.account

import android.content.Context

/** Settings for local aggregate (merged) playlists: auto dedup and platform retention priority. */
class AggregatePlaylistSettings(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var dedupEnabled: Boolean
        get() = prefs.getBoolean(KEY_DEDUP, false)
        set(value) {
            prefs.edit().putBoolean(KEY_DEDUP, value).apply()
        }

    fun platformPriority(): List<HyperSonaProvider> {
        val stored = prefs.getString(KEY_PRIORITY, null).orEmpty()
        val parsed = stored.split(',')
            .mapNotNull { name ->
                runCatching { HyperSonaProvider.valueOf(name.trim()) }.getOrNull()
            }
            .distinct()
        return parsed + DEFAULT_PRIORITY.filterNot { it in parsed }
    }

    fun setPlatformPriority(providers: List<HyperSonaProvider>) {
        val normalized = providers.distinct() + DEFAULT_PRIORITY.filterNot { it in providers }
        prefs.edit()
            .putString(KEY_PRIORITY, normalized.joinToString(",") { it.name })
            .apply()
    }

    companion object {
        const val PREFS_NAME = "aggregate_playlist_settings"
        const val KEY_DEDUP = "dedup_enabled"
        const val KEY_PRIORITY = "platform_priority"
        val DEFAULT_PRIORITY = listOf(
            HyperSonaProvider.KUGOU,
            HyperSonaProvider.NETEASE,
            HyperSonaProvider.QQ,
        )

        fun providerLabel(provider: HyperSonaProvider): String = when (provider) {
            HyperSonaProvider.KUGOU -> "酷狗音乐"
            HyperSonaProvider.NETEASE -> "网易云音乐"
            HyperSonaProvider.QQ -> "QQ 音乐"
        }
    }
}

internal fun aggregateTrackDedupKey(track: HyperSonaTrack): String {
    val title = track.title.trim().lowercase().replace(Regex("\\s+"), " ")
    val artist = track.artist.trim().lowercase().replace(Regex("\\s+"), " ")
    return "$title\u0000$artist"
}

/** Remove duplicate title+artist tracks, preferring the platform that ranks earlier in [priority]. */
internal fun dedupeAggregateTracks(
    entries: List<AggregatePlaylistTrack>,
    priority: List<HyperSonaProvider>,
): List<AggregatePlaylistTrack> {
    if (entries.size <= 1) return entries
    val rank = priority.withIndex().associate { (index, provider) -> provider to index }
    val result = ArrayList<AggregatePlaylistTrack>(entries.size)
    val indexByDedupKey = HashMap<String, Int>()
    entries.forEach { entry ->
        val key = aggregateTrackDedupKey(entry.track)
        val existingIndex = indexByDedupKey[key]
        if (existingIndex == null) {
            indexByDedupKey[key] = result.size
            result += entry
        } else {
            val existing = result[existingIndex]
            val existingRank = rank[existing.provider] ?: Int.MAX_VALUE
            val candidateRank = rank[entry.provider] ?: Int.MAX_VALUE
            if (candidateRank < existingRank) {
                result[existingIndex] = entry.copy(
                    addedAtMs = existing.addedAtMs.takeIf { it > 0L } ?: entry.addedAtMs,
                )
            }
        }
    }
    return result
}

internal data class AggregateMergeResult(
    val tracks: List<AggregatePlaylistTrack>,
    val added: Int,
    val skipped: Int,
)

internal fun mergeAggregateTracks(
    existing: List<AggregatePlaylistTrack>,
    provider: HyperSonaProvider,
    incoming: List<HyperSonaTrack>,
    deduplicate: Boolean,
    priority: List<HyperSonaProvider>,
    nowMs: Long,
): AggregateMergeResult {
    val merged = if (deduplicate) {
        dedupeAggregateTracks(existing, priority).toMutableList()
    } else {
        existing.toMutableList()
    }
    val existingKeys = merged.mapTo(mutableSetOf()) { it.key }
    val rank = priority.withIndex().associate { (index, item) -> item to index }
    val dedupIndex = if (deduplicate) {
        merged.mapIndexed { index, entry -> aggregateTrackDedupKey(entry.track) to index }.toMap().toMutableMap()
    } else {
        null
    }
    var added = 0
    var skipped = 0
    for (track in incoming) {
        val candidate = AggregatePlaylistTrack(provider, track)
        if (!existingKeys.add(candidate.key)) {
            skipped++
            continue
        }
        if (dedupIndex != null) {
            val dedupKey = aggregateTrackDedupKey(track)
            val existingIndex = dedupIndex[dedupKey]
            if (existingIndex != null) {
                val current = merged[existingIndex]
                val currentRank = rank[current.provider] ?: Int.MAX_VALUE
                val candidateRank = rank[provider] ?: Int.MAX_VALUE
                if (candidateRank < currentRank) {
                    merged[existingIndex] = candidate.copy(
                        addedAtMs = current.addedAtMs.takeIf { it > 0L } ?: (nowMs + added),
                    )
                    added++
                } else {
                    skipped++
                }
                continue
            }
            dedupIndex[dedupKey] = merged.size
        }
        merged += candidate.copy(addedAtMs = nowMs + added)
        added++
    }
    return AggregateMergeResult(merged, added, skipped)
}
