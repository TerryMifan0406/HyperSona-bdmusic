package com.musicfusion.ui.library

import com.musicfusion.playback.api.MediaSourceType
import com.musicfusion.playback.api.PlaybackMedia
import com.musicfusion.ui.lyrics.Lyrics
import com.musicfusion.ui.lyrics.LyricsParser
import com.musicfusion.ui.model.LibrarySnapshot
import com.musicfusion.ui.model.Playlist
import com.musicfusion.ui.model.Track
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

interface LocalFileStore {
    suspend fun scanExisting(): List<LocalAudioFile>
    suspend fun readState(): String?
    suspend fun writeState(text: String)
}

class LocalLibraryRepository(private val store: LocalFileStore) {

    private val _snapshot = MutableStateFlow(LibrarySnapshot())
    val snapshot: StateFlow<LibrarySnapshot> = _snapshot.asStateFlow()

    private var filesById: Map<String, LocalAudioFile> = emptyMap()
    private val artworkCache = ArtworkCache()
    private val parsedCache = mutableMapOf<String, ParsedAudio>()
    private var lyricsById: Map<String, String> = emptyMap()
    private val lyricsCache = mutableMapOf<String, Lyrics?>()
    private val mutationMutex = Mutex()

    suspend fun initialize() {
        val files = store.scanExisting()
        val persisted = LibraryCodec.decode(store.readState())
        val favorites = persisted.favoriteIds
        val nextFiles = files.associateBy { it.id }
        val tracks = rebuildTracks(nextFiles, favorites)
        val trackIds = tracks.map { it.id }.toSet()
        val playlists = persisted.playlists.map { playlist ->
            playlist.copy(trackIds = playlist.trackIds.filter { trackIds.contains(it) })
        }.filter { it.name.isNotBlank() }
        val recentIds = trackIds + persisted.recentRemoteTracks.map { it.id }
        val recent = persisted.recentTrackIds.filter { recentIds.contains(it) }.distinct().take(50)
        val added = (persisted.addedTrackIds.filter { trackIds.contains(it) } +
            tracks.map { it.id }.filterNot { persisted.addedTrackIds.contains(it) })
            .distinct().take(50)
        filesById = nextFiles
        _snapshot.value = LibrarySnapshot(
            tracks = tracks,
            playlists = playlists,
            favoriteIds = favorites.filter { trackIds.contains(it) }.toSet(),
            recentTrackIds = recent,
            addedTrackIds = added,
            importedAtEpochMillis = 0L,
            recentRemoteTracks = persisted.recentRemoteTracks.filter { it.id in recent },
        )
        if (tracks.isNotEmpty() && persisted.tracks.isEmpty()) persist()
    }

    suspend fun importFiles(files: List<LocalAudioFile>) {
        if (files.isEmpty()) return
        val merged = filesById.toMutableMap()
        files.forEach {
            parsedCache.remove(it.id)
            artworkCache.remove(it.id)
            merged[it.id] = it
        }
        val current = _snapshot.value
        val tracks = rebuildTracks(merged, current.favoriteIds)
        val ids = tracks.map { it.id }.toSet()
        val knownIds = current.tracks.map { it.id }.toSet()
        val newlyAdded = files.map { it.id }.filterNot { knownIds.contains(it) }
        val added = (newlyAdded + current.addedTrackIds).filter { ids.contains(it) }.distinct().take(50)
        filesById = merged
        _snapshot.value = current.copy(
            tracks = tracks,
            favoriteIds = current.favoriteIds.filter { ids.contains(it) }.toSet(),
            playlists = current.playlists.map { it.copy(trackIds = it.trackIds.filter(ids::contains)) },
            recentTrackIds = current.recentTrackIds.filter { it in ids || current.recentRemoteTracks.any { remote -> remote.id == it } },
            addedTrackIds = added,
            importedAtEpochMillis = 0L
        )
        persist()
    }

    suspend fun toggleFavorite(trackId: String) = mutationMutex.withLock {
        val current = _snapshot.value
        if (current.track(trackId) == null) return@withLock
        val favorites = if (current.favoriteIds.contains(trackId)) {
            current.favoriteIds - trackId
        } else {
            current.favoriteIds + trackId
        }
        _snapshot.value = current.copy(
            favoriteIds = favorites,
            tracks = current.tracks.map { if (it.id == trackId) it.copy(isFavorite = favorites.contains(trackId)) else it }
        )
        persist()
    }

    suspend fun recordPlayed(trackId: String) = mutationMutex.withLock {
        if (_snapshot.value.track(trackId) == null) return@withLock
        val current = _snapshot.value
        val recent = (listOf(trackId) + current.recentTrackIds.filter { it != trackId }).take(50)
        _snapshot.value = current.copy(
            recentTrackIds = recent,
            recentRemoteTracks = current.recentRemoteTracks.filter { it.id in recent },
        )
        persist()
    }

    suspend fun recordPlayed(track: Track) = mutationMutex.withLock {
        val current = _snapshot.value
        if (!track.isRemote && current.track(track.id) == null) return@withLock
        val recent = (listOf(track.id) + current.recentTrackIds.filter { it != track.id }).take(50)
        val remote = if (track.isRemote) {
            val knownCover = current.recentRemoteTracks.firstOrNull { it.id == track.id }?.remoteCoverUrl
            val updated = if (track.remoteCoverUrl.isNullOrBlank() && !knownCover.isNullOrBlank()) {
                track.copy(remoteCoverUrl = knownCover, hasArtwork = true)
            } else track
            listOf(updated) + current.recentRemoteTracks.filter { it.id != track.id }
        } else current.recentRemoteTracks
        _snapshot.value = current.copy(
            recentTrackIds = recent,
            recentRemoteTracks = remote.filter { it.id in recent },
        )
        persist()
    }

    suspend fun rememberHistoryCover(id: String, url: String) = mutationMutex.withLock {
        val current = _snapshot.value
        val track = current.recentRemoteTracks.firstOrNull { it.id == id } ?: return@withLock
        if (!track.remoteCoverUrl.isNullOrBlank()) return@withLock
        _snapshot.value = current.copy(recentRemoteTracks = current.recentRemoteTracks.map {
            if (it.id == id) it.copy(remoteCoverUrl = url, hasArtwork = true) else it
        })
        persist()
    }

    suspend fun createPlaylist(name: String): Playlist? {
        val safeName = name.trim().take(80)
        if (safeName.isBlank()) return null
        val current = _snapshot.value
        val id = "pl-" + LocalAudioFile.stableTrackId(safeName + current.playlists.size, 0)
        if (current.playlists.any { it.id == id }) return current.playlists.first { it.id == id }
        val playlist = Playlist(id, safeName)
        _snapshot.value = current.copy(playlists = current.playlists + playlist)
        persist()
        return playlist
    }

    suspend fun deletePlaylist(playlistId: String) {
        val current = _snapshot.value
        if (current.playlists.none { it.id == playlistId }) return
        _snapshot.value = current.copy(playlists = current.playlists.filterNot { it.id == playlistId })
        persist()
    }

    suspend fun addToPlaylist(playlistId: String, trackId: String) {
        val current = _snapshot.value
        if (current.track(trackId) == null) return
        val updated = current.playlists.map { playlist ->
            if (playlist.id == playlistId && !playlist.trackIds.contains(trackId)) {
                playlist.copy(trackIds = playlist.trackIds + trackId)
            } else playlist
        }
        _snapshot.value = current.copy(playlists = updated)
        persist()
    }

    suspend fun removeFromPlaylist(playlistId: String, trackId: String) {
        val current = _snapshot.value
        val updated = current.playlists.map { playlist ->
            if (playlist.id == playlistId) {
                playlist.copy(trackIds = playlist.trackIds.filterNot { it == trackId })
            } else playlist
        }
        _snapshot.value = current.copy(playlists = updated)
        persist()
    }

    suspend fun movePlaylistTrack(playlistId: String, fromIndex: Int, toIndex: Int) {
        val current = _snapshot.value
        val updated = current.playlists.map { playlist ->
            if (playlist.id != playlistId) return@map playlist
            val ids = playlist.trackIds.toMutableList()
            if (fromIndex !in ids.indices || toIndex !in ids.indices) return@map playlist
            val item = ids.removeAt(fromIndex)
            ids.add(toIndex, item)
            playlist.copy(trackIds = ids)
        }
        _snapshot.value = current.copy(playlists = updated)
        persist()
    }

    fun track(id: String): Track? = _snapshot.value.track(id)

    fun tracks(): List<Track> = _snapshot.value.tracks

    fun favorites(): List<Track> = _snapshot.value.favorites()

    fun recentTracks(): List<Track> =
        _snapshot.value.recentTrackIds.mapNotNull { _snapshot.value.track(it) }

    fun playlistTracks(playlist: Playlist): List<Track> =
        playlist.trackIds.mapNotNull { _snapshot.value.track(it) }

    fun playbackMedia(trackId: String): PlaybackMedia? {
        val track = _snapshot.value.track(trackId) ?: return null
        val file = filesById[trackId] ?: return null
        return PlaybackMedia(
            id = track.id,
            title = track.title,
            artist = track.artist,
            album = track.album,
            durationMs = track.durationMs.takeIf { it > 0 },
            mimeType = track.format,
            sourceType = MediaSourceType.LOCAL_FILE,
            localFilePath = file.enginePath()
        )
    }

    fun artworkBytes(trackId: String): ByteArray? = artworkCache.get(trackId)

    fun lyricsFor(trackId: String): Lyrics? {
        if (lyricsCache.containsKey(trackId)) return lyricsCache[trackId]
        val parsed = LyricsParser.parse(lyricsById[trackId])
        lyricsCache[trackId] = parsed
        return parsed
    }

    fun searchTracks(query: String): List<Track> {
        val normalized = query.trim().lowercase()
        if (normalized.isEmpty()) return emptyList()
        return _snapshot.value.tracks.filter {
            it.title.lowercase().contains(normalized) ||
                it.artist.lowercase().contains(normalized) ||
                it.album.lowercase().contains(normalized)
        }
    }

    fun searchPlaylists(query: String): List<Playlist> {
        val normalized = query.trim().lowercase()
        if (normalized.isEmpty()) return emptyList()
        return _snapshot.value.playlists.filter { it.name.lowercase().contains(normalized) }
    }

    private fun rebuildTracks(
        files: Map<String, LocalAudioFile>,
        favorites: Set<String>
    ): List<Track> {
        parsedCache.keys.retainAll(files.keys)
        artworkCache.retainAll(files.keys)
        val lyrics = mutableMapOf<String, String>()
        val tracks = files.values.map { file ->
            val parsed = parsedCache.getOrPut(file.id) {
                val parsedFile = AudioMetadataParser.parse(file)
                parsedFile.artworkBytes?.let { artworkCache.put(file.id, it) }
                parsedFile.artworkBytes = null
                file.releaseMetadataBytes()
                parsedFile
            }
            parsed.lyricsText?.let { lyrics[file.id] = it }
            Track(
                id = file.id,
                title = parsed.title,
                artist = parsed.artist,
                album = parsed.album,
                durationMs = parsed.durationMs,
                format = parsed.format,
                fileSizeBytes = file.sizeBytes,
                hasArtwork = parsed.hasArtwork || artworkCache.get(file.id) != null,
                isFavorite = favorites.contains(file.id)
            )
        }.sortedBy { it.title.lowercase() }
        lyricsById = lyrics
        lyricsCache.clear()
        return tracks
    }

    private suspend fun persist() {
        store.writeState(LibraryCodec.encode(_snapshot.value))
    }
}

