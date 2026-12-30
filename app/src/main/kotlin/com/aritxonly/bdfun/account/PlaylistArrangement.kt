package com.aritxonly.bdfun.account

import java.text.Collator
import java.util.Locale
import java.util.UUID

/** How one playlist batch should be ordered in the UI and playback queue. */
enum class PlaylistSortMode {
    CUSTOM,
    ALPHABETICAL_ASC,
    ALPHABETICAL_DESC,
    ADDED_ASC,
    ADDED_DESC,
}

/** One contiguous section of a playlist. Its track keys keep membership and custom order. */
data class PlaylistBatch(
    val id: String,
    val name: String,
    val mode: PlaylistSortMode = PlaylistSortMode.CUSTOM,
    val trackKeys: List<String> = emptyList(),
)

/** Local-only arrangement overlay; online playlists are never modified on the platform. */
data class PlaylistArrangement(
    val batches: List<PlaylistBatch> = emptyList(),
    val addedAtMs: Map<String, Long> = emptyMap(),
)

data class ResolvedPlaylistBatch(
    val batch: PlaylistBatch,
    val tracks: List<HyperSonaTrack>,
    val startIndex: Int,
)

const val DEFAULT_PLAYLIST_BATCH_ID = "batch:default"
const val DEFAULT_PLAYLIST_BATCH_NAME = "全部歌曲"
private const val MAX_BATCH_NAME_LENGTH = 40

internal fun newPlaylistBatchId(): String = "batch:${UUID.randomUUID()}"

internal fun reconcileAddedTimes(
    stored: Map<String, Long>,
    validKeys: List<String>,
    fallback: Map<String, Long>,
    nowMs: Long,
): Map<String, Long> {
    val result = LinkedHashMap<String, Long>()
    var offset = 0L
    for (key in validKeys) {
        val existing = stored[key]?.takeIf { it > 0L }
        val fallbackTime = fallback[key]?.takeIf { it > 0L }
        result[key] = existing ?: fallbackTime ?: (nowMs + offset++)
    }
    return result
}

private fun reconcileBatches(
    stored: List<PlaylistBatch>,
    validKeys: List<String>,
    defaultBatchName: String,
    newId: () -> String,
): List<PlaylistBatch> {
    if (validKeys.isEmpty()) return emptyList()
    val validSet = validKeys.toSet()
    val seen = mutableSetOf<String>()
    val cleaned = stored.mapNotNull { batch ->
        val keys = batch.trackKeys.filter { it in validSet && seen.add(it) }
        if (keys.isEmpty()) {
            null
        } else {
            PlaylistBatch(
                id = batch.id.ifBlank { newId() },
                name = batch.name.trim().take(MAX_BATCH_NAME_LENGTH)
                    .ifBlank { DEFAULT_PLAYLIST_BATCH_NAME },
                mode = batch.mode,
                trackKeys = keys,
            )
        }
    }
    val leftovers = validKeys.filter { it !in seen }
    if (cleaned.isEmpty()) {
        return listOf(
            PlaylistBatch(
                id = newId(),
                name = defaultBatchName.trim().take(MAX_BATCH_NAME_LENGTH)
                    .ifBlank { DEFAULT_PLAYLIST_BATCH_NAME },
                mode = PlaylistSortMode.CUSTOM,
                trackKeys = leftovers,
            ),
        )
    }
    if (leftovers.isEmpty()) return cleaned
    val last = cleaned.last()
    return cleaned.dropLast(1) + last.copy(trackKeys = last.trackKeys + leftovers)
}

/** Merge a new/changed platform track list with the stored local arrangement. */
fun reconcilePlaylistArrangement(
    stored: PlaylistArrangement?,
    tracks: List<HyperSonaTrack>,
    fallbackAddedAt: Map<String, Long> = emptyMap(),
    nowMs: Long = System.currentTimeMillis(),
    defaultBatchName: String = DEFAULT_PLAYLIST_BATCH_NAME,
    newId: () -> String = ::newPlaylistBatchId,
): PlaylistArrangement {
    val validKeys = tracks.map { it.id }.distinct()
    if (validKeys.isEmpty()) return PlaylistArrangement()
    val addedAt = reconcileAddedTimes(stored?.addedAtMs.orEmpty(), validKeys, fallbackAddedAt, nowMs)
    val batches = reconcileBatches(stored?.batches.orEmpty(), validKeys, defaultBatchName, newId)
    return PlaylistArrangement(batches = batches, addedAtMs = addedAt)
}

internal fun sortPlaylistTrackKeys(
    keys: List<String>,
    tracksById: Map<String, HyperSonaTrack>,
    addedAtMs: Map<String, Long>,
    mode: PlaylistSortMode,
): List<String> {
    if (mode == PlaylistSortMode.CUSTOM || keys.size <= 1) return keys
    return when (mode) {
        PlaylistSortMode.ALPHABETICAL_ASC, PlaylistSortMode.ALPHABETICAL_DESC -> {
            val collator = Collator.getInstance(Locale.CHINA)
            val descending = mode == PlaylistSortMode.ALPHABETICAL_DESC
            keys.sortedWith { left, right ->
                val compared = collator.compare(
                    tracksById[left]?.title.orEmpty(),
                    tracksById[right]?.title.orEmpty(),
                )
                if (compared == 0) 0 else if (descending) -compared else compared
            }
        }
        PlaylistSortMode.ADDED_ASC, PlaylistSortMode.ADDED_DESC -> {
            val descending = mode == PlaylistSortMode.ADDED_DESC
            keys.sortedWith { left, right ->
                val compared = (addedAtMs[left] ?: 0L).compareTo(addedAtMs[right] ?: 0L)
                if (compared == 0) 0 else if (descending) -compared else compared
            }
        }
        PlaylistSortMode.CUSTOM -> keys
    }
}

internal fun playlistBatchDisplayedKeys(
    batch: PlaylistBatch,
    tracksById: Map<String, HyperSonaTrack>,
    arrangement: PlaylistArrangement,
): List<String> = sortPlaylistTrackKeys(batch.trackKeys, tracksById, arrangement.addedAtMs, batch.mode)

/** Resolve batches in display order; unknown/new keys fall back into the last batch. */
fun resolvePlaylistBatches(
    tracks: List<HyperSonaTrack>,
    arrangement: PlaylistArrangement,
): List<ResolvedPlaylistBatch> {
    if (tracks.isEmpty()) return emptyList()
    val byId = LinkedHashMap<String, HyperSonaTrack>()
    tracks.forEach { byId.putIfAbsent(it.id, it) }
    val allKeys = tracks.map { it.id }.distinct()
    val sourceBatches = arrangement.batches.ifEmpty {
        listOf(
            PlaylistBatch(
                id = DEFAULT_PLAYLIST_BATCH_ID,
                name = DEFAULT_PLAYLIST_BATCH_NAME,
                mode = PlaylistSortMode.CUSTOM,
                trackKeys = allKeys,
            ),
        )
    }
    val covered = mutableSetOf<String>()
    val normalized = sourceBatches.mapNotNull { batch ->
        val keys = batch.trackKeys.filter { it in byId && covered.add(it) }
        if (keys.isEmpty() && sourceBatches.size > 1) null else batch.copy(trackKeys = keys)
    }.toMutableList()
    if (normalized.isEmpty()) {
        normalized += PlaylistBatch(DEFAULT_PLAYLIST_BATCH_ID, DEFAULT_PLAYLIST_BATCH_NAME, PlaylistSortMode.CUSTOM, allKeys)
        covered.clear()
        covered.addAll(allKeys)
    }
    val leftovers = allKeys.filter { it !in covered }
    if (leftovers.isNotEmpty()) {
        val last = normalized.last()
        normalized[normalized.lastIndex] = last.copy(trackKeys = last.trackKeys + leftovers)
    }
    var startIndex = 0
    return normalized.map { batch ->
        val ordered = sortPlaylistTrackKeys(batch.trackKeys, byId, arrangement.addedAtMs, batch.mode)
        val batchTracks = ordered.mapNotNull(byId::get)
        val resolved = ResolvedPlaylistBatch(batch, batchTracks, startIndex)
        startIndex += batchTracks.size
        resolved
    }
}

fun arrangePlaylistTracks(
    tracks: List<HyperSonaTrack>,
    arrangement: PlaylistArrangement,
): List<HyperSonaTrack> = resolvePlaylistBatches(tracks, arrangement).flatMap { it.tracks }

/** Switch every batch to [mode]. Choosing CUSTOM freezes the currently visible order first. */
fun setPlaylistAllBatchesMode(
    arrangement: PlaylistArrangement,
    mode: PlaylistSortMode,
    tracks: List<HyperSonaTrack>,
): PlaylistArrangement {
    if (arrangement.batches.isEmpty()) return arrangement
    val byId = tracks.associateBy { it.id }
    val updated = arrangement.batches.map { batch ->
        when {
            mode == PlaylistSortMode.CUSTOM && batch.mode != PlaylistSortMode.CUSTOM ->
                batch.copy(mode = mode, trackKeys = playlistBatchDisplayedKeys(batch, byId, arrangement))
            else -> batch.copy(mode = mode)
        }
    }
    return arrangement.copy(batches = updated)
}

fun setPlaylistBatchMode(
    arrangement: PlaylistArrangement,
    batchId: String,
    mode: PlaylistSortMode,
    tracks: List<HyperSonaTrack>,
): PlaylistArrangement {
    val index = arrangement.batches.indexOfFirst { it.id == batchId }
    if (index < 0) return arrangement
    val batch = arrangement.batches[index]
    if (batch.mode == mode) return arrangement
    val byId = tracks.associateBy { it.id }
    val updated = arrangement.batches.toMutableList()
    updated[index] = if (mode == PlaylistSortMode.CUSTOM) {
        batch.copy(mode = mode, trackKeys = playlistBatchDisplayedKeys(batch, byId, arrangement))
    } else {
        batch.copy(mode = mode)
    }
    return arrangement.copy(batches = updated)
}

fun renamePlaylistBatch(
    arrangement: PlaylistArrangement,
    batchId: String,
    rawName: String,
): PlaylistArrangement {
    val name = rawName.trim().take(MAX_BATCH_NAME_LENGTH)
    if (name.isEmpty()) return arrangement
    val index = arrangement.batches.indexOfFirst { it.id == batchId }
    if (index < 0) return arrangement
    val updated = arrangement.batches.toMutableList()
    updated[index] = updated[index].copy(name = name)
    return arrangement.copy(batches = updated)
}

private fun uniqueBatchName(used: Set<String>): String {
    var index = 1
    while (true) {
        val candidate = "批次 $index"
        if (candidate !in used) return candidate
        index++
    }
}

private fun uniqueBatchId(arrangement: PlaylistArrangement, newId: () -> String): String {
    val used = arrangement.batches.mapTo(mutableSetOf()) { it.id }
    var id = newId()
    while (!used.add(id)) id = newId()
    return id
}

/** Split [batchId] before its [boundaryIndex]-th visible track (1..size-1). */
fun splitPlaylistBatch(
    arrangement: PlaylistArrangement,
    batchId: String,
    boundaryIndex: Int,
    tracks: List<HyperSonaTrack>,
    newBatchName: String? = null,
    newId: () -> String = ::newPlaylistBatchId,
): PlaylistArrangement {
    val index = arrangement.batches.indexOfFirst { it.id == batchId }
    if (index < 0) return arrangement
    val batch = arrangement.batches[index]
    val byId = tracks.associateBy { it.id }
    val displayed = playlistBatchDisplayedKeys(batch, byId, arrangement).filter { it in byId }.distinct()
    if (boundaryIndex <= 0 || boundaryIndex >= displayed.size) return arrangement
    val usedNames = arrangement.batches.mapTo(mutableSetOf()) { it.name }
    val rightName = newBatchName?.trim()?.take(MAX_BATCH_NAME_LENGTH)?.takeIf { it.isNotEmpty() }
        ?: uniqueBatchName(usedNames)
    val left = batch.copy(trackKeys = displayed.subList(0, boundaryIndex).toList())
    val right = PlaylistBatch(
        id = uniqueBatchId(arrangement, newId),
        name = rightName,
        mode = batch.mode,
        trackKeys = displayed.subList(boundaryIndex, displayed.size).toList(),
    )
    val updated = arrangement.batches.toMutableList().also {
        it[index] = left
        it.add(index + 1, right)
    }
    return arrangement.copy(batches = updated)
}

fun mergePlaylistBatchWithPrevious(
    arrangement: PlaylistArrangement,
    batchId: String,
    tracks: List<HyperSonaTrack>,
): PlaylistArrangement {
    val index = arrangement.batches.indexOfFirst { it.id == batchId }
    if (index <= 0) return arrangement
    val byId = tracks.associateBy { it.id }
    val previous = arrangement.batches[index - 1]
    val current = arrangement.batches[index]
    val mergedKeys = (
        playlistBatchDisplayedKeys(previous, byId, arrangement) +
            playlistBatchDisplayedKeys(current, byId, arrangement)
        ).filter { it in byId }.distinct()
    val mode = if (previous.mode == current.mode) previous.mode else PlaylistSortMode.CUSTOM
    val updated = arrangement.batches.toMutableList()
    updated[index - 1] = PlaylistBatch(previous.id, previous.name, mode, mergedKeys)
    updated.removeAt(index)
    return arrangement.copy(batches = updated)
}

fun movePlaylistBatch(
    arrangement: PlaylistArrangement,
    fromIndex: Int,
    toIndex: Int,
): PlaylistArrangement {
    if (fromIndex == toIndex) return arrangement
    val items = arrangement.batches.toMutableList()
    if (fromIndex !in items.indices || toIndex !in items.indices) return arrangement
    val moved = items.removeAt(fromIndex)
    items.add(toIndex, moved)
    return arrangement.copy(batches = items)
}

/** Turn a sorted batch into CUSTOM using the currently visible order as the base. */
fun ensurePlaylistBatchCustom(
    arrangement: PlaylistArrangement,
    batchId: String,
    tracks: List<HyperSonaTrack>,
): PlaylistArrangement {
    val index = arrangement.batches.indexOfFirst { it.id == batchId }
    if (index < 0) return arrangement
    val batch = arrangement.batches[index]
    if (batch.mode == PlaylistSortMode.CUSTOM) return arrangement
    val byId = tracks.associateBy { it.id }
    val displayed = playlistBatchDisplayedKeys(batch, byId, arrangement).filter { it in byId }
    val updated = arrangement.batches.toMutableList()
    updated[index] = batch.copy(mode = PlaylistSortMode.CUSTOM, trackKeys = displayed)
    return arrangement.copy(batches = updated)
}

/** Move one track up/down inside its batch; dragging automatically switches the batch to CUSTOM. */
fun movePlaylistTrackInBatchBy(
    arrangement: PlaylistArrangement,
    batchId: String,
    trackId: String,
    direction: Int,
    tracks: List<HyperSonaTrack>,
): PlaylistArrangement {
    if (direction == 0) return arrangement
    val custom = ensurePlaylistBatchCustom(arrangement, batchId, tracks)
    val index = custom.batches.indexOfFirst { it.id == batchId }
    if (index < 0) return custom
    val batch = custom.batches[index]
    val keys = batch.trackKeys.toMutableList()
    val from = keys.indexOf(trackId)
    if (from < 0) return custom
    val to = (from + direction).coerceIn(0, keys.lastIndex)
    if (from == to) return custom
    val moved = keys.removeAt(from)
    keys.add(to, moved)
    val updated = custom.batches.toMutableList()
    updated[index] = batch.copy(mode = PlaylistSortMode.CUSTOM, trackKeys = keys)
    return custom.copy(batches = updated)
}

fun resetPlaylistArrangement(
    tracks: List<HyperSonaTrack>,
    existing: PlaylistArrangement?,
    fallbackAddedAt: Map<String, Long> = emptyMap(),
    nowMs: Long = System.currentTimeMillis(),
    defaultBatchName: String = DEFAULT_PLAYLIST_BATCH_NAME,
): PlaylistArrangement {
    val keys = tracks.map { it.id }.distinct()
    if (keys.isEmpty()) return PlaylistArrangement()
    val addedAt = reconcileAddedTimes(existing?.addedAtMs.orEmpty(), keys, fallbackAddedAt, nowMs)
    return PlaylistArrangement(
        batches = listOf(PlaylistBatch(DEFAULT_PLAYLIST_BATCH_ID, defaultBatchName, PlaylistSortMode.CUSTOM, keys)),
        addedAtMs = addedAt,
    )
}

fun localPlaylistAddedAt(playlist: LocalPlaylist, songs: List<LocalSong>): Map<String, Long> =
    songs.mapIndexedNotNull { index, song ->
        val stored = playlist.addedAtBySongId[song.id]?.takeIf { it > 0L }
        val fallback = playlist.createdAtMs.takeIf { it > 0L }?.plus(index)
        (stored ?: fallback)?.let { song.id to it }
    }.toMap()

fun aggregatePlaylistAddedAt(
    playlist: AggregatePlaylist,
    entries: List<AggregatePlaylistTrack>,
): Map<String, Long> = entries.mapIndexedNotNull { index, entry ->
    val stored = entry.addedAtMs.takeIf { it > 0L }
    val fallback = playlist.createdAtMs.takeIf { it > 0L }?.plus(index)
    (stored ?: fallback)?.let { entry.track.id to it }
}.toMap()
