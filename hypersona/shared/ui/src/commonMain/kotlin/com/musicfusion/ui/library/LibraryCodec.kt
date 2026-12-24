package com.musicfusion.ui.library

import com.musicfusion.ui.model.LibrarySnapshot
import com.musicfusion.ui.model.Playlist
import com.musicfusion.ui.model.Track

internal data class PersistedLibrary(
    val tracks: List<Track> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val favoriteIds: Set<String> = emptySet(),
    val recentTrackIds: List<String> = emptyList(),
    val addedTrackIds: List<String> = emptyList(),
    val recentRemoteTracks: List<Track> = emptyList(),
)

internal object LibraryCodec {

    fun encode(snapshot: LibrarySnapshot): String {
        val builder = StringBuilder()
        snapshot.tracks.forEach { track ->
            builder.append("T\t")
                .append(escape(track.id)).append('\t')
                .append(escape(track.title)).append('\t')
                .append(escape(track.artist)).append('\t')
                .append(escape(track.album)).append('\t')
                .append(track.durationMs).append('\t')
                .append(escape(track.format)).append('\t')
                .append(track.fileSizeBytes).append('\t')
                .append(if (track.hasArtwork) "1" else "0").append('\n')
        }
        snapshot.favoriteIds.forEach { builder.append("F\t").append(escape(it)).append('\n') }
        snapshot.recentRemoteTracks.forEach { track ->
            builder.append("O\t").append(listOf(
                track.id, track.title, track.artist, track.album, track.durationMs.toString(),
                track.format, track.remoteHash.orEmpty(), track.remoteAlbumAudioId.orEmpty(),
                track.remoteAlbumId.orEmpty(), track.remoteCoverUrl.orEmpty(),
            ).joinToString("\t", transform = ::escape)).append('\n')
        }
        snapshot.recentTrackIds.forEach { builder.append("R\t").append(escape(it)).append('\n') }
        snapshot.addedTrackIds.forEach { builder.append("A\t").append(escape(it)).append('\n') }
        snapshot.playlists.forEach { playlist ->
            builder.append("P\t").append(escape(playlist.id)).append('\t')
                .append(escape(playlist.name)).append('\n')
            playlist.trackIds.forEach { trackId ->
                builder.append("PI\t").append(escape(playlist.id)).append('\t')
                    .append(escape(trackId)).append('\n')
            }
        }
        return builder.toString()
    }

    fun decode(text: String?): PersistedLibrary {
        if (text.isNullOrBlank()) return PersistedLibrary()
        val tracks = mutableListOf<Track>()
        val remote = mutableListOf<Track>()
        val favorites = linkedSetOf<String>()
        val recent = mutableListOf<String>()
        val added = mutableListOf<String>()
        val playlistRows = mutableListOf<Pair<String, String>>()
        val playlistTracks = mutableListOf<Pair<String, String>>()
        text.lineSequence().forEach { line ->
            val parts = line.split('\t')
            when (parts.getOrNull(0)) {
                "O" -> if (parts.size >= 11) {
                    remote += Track(
                        id = unescape(parts[1]), title = unescape(parts[2]),
                        artist = unescape(parts[3]), album = unescape(parts[4]),
                        durationMs = parts[5].toLongOrNull() ?: 0L, format = unescape(parts[6]),
                        fileSizeBytes = 0, hasArtwork = parts[10].isNotBlank(), isRemote = true,
                        remoteHash = unescape(parts[7]).ifBlank { null },
                        remoteAlbumAudioId = unescape(parts[8]).ifBlank { null },
                        remoteAlbumId = unescape(parts[9]).ifBlank { null },
                        remoteCoverUrl = unescape(parts[10]).ifBlank { null },
                    )
                }
                "T" -> if (parts.size >= 9) {
                    tracks += Track(
                        id = unescape(parts[1]),
                        title = unescape(parts[2]),
                        artist = unescape(parts[3]),
                        album = unescape(parts[4]),
                        durationMs = parts[5].toLongOrNull() ?: 0L,
                        format = unescape(parts[6]),
                        fileSizeBytes = parts[7].toLongOrNull() ?: 0L,
                        hasArtwork = parts[8] == "1"
                    )
                }
                "F" -> if (parts.size >= 2) favorites += unescape(parts[1])
                "R" -> if (parts.size >= 2) recent += unescape(parts[1])
                "A" -> if (parts.size >= 2) added += unescape(parts[1])
                "P" -> if (parts.size >= 3) playlistRows += unescape(parts[1]) to unescape(parts[2])
                "PI" -> if (parts.size >= 3) playlistTracks += unescape(parts[1]) to unescape(parts[2])
            }
        }
        val playlists = playlistRows.map { (id, name) ->
            Playlist(id, name, playlistTracks.filter { it.first == id }.map { it.second })
        }
        return PersistedLibrary(tracks, playlists, favorites, recent.distinct().take(50), added.distinct().take(50), remote.distinctBy { it.id }.take(50))
    }

    private fun escape(value: String): String = buildString(value.length) {
        value.forEach { ch ->
            when (ch) {
                '\\' -> append("\\\\")
                '\t' -> append("\\t")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                else -> append(ch)
            }
        }
    }

    private fun unescape(value: String): String = buildString(value.length) {
        var i = 0
        while (i < value.length) {
            val ch = value[i]
            if (ch == '\\' && i + 1 < value.length) {
                when (value[i + 1]) {
                    '\\' -> append('\\')
                    't' -> append('\t')
                    'n' -> append('\n')
                    'r' -> append('\r')
                    else -> append(value[i + 1])
                }
                i += 2
            } else {
                append(ch)
                i++
            }
        }
    }
}
