package com.musicfusion.watch

/**
 * Where a watch track's audio comes from. There is no phone-proxy origin: the
 * watch is an independent client and only plays its own files/cache. Online
 * streaming sources will be added in the dedicated protocol phase.
 */
enum class WatchTrackOrigin { LOCAL_FILE, OFFLINE_CACHE }

data class WatchTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val localPath: String? = null,
    val origin: WatchTrackOrigin = WatchTrackOrigin.LOCAL_FILE
) {
    init {
        require(id.isNotBlank()) { "track id required" }
        require(title.isNotBlank()) { "title required" }
        require(durationMs >= 0) { "duration must be non-negative" }
    }

    fun offlinePlayable(): Boolean = !localPath.isNullOrBlank()

    fun safeString(): String =
        "WatchTrack(idLength=${id.length},titleLength=${title.length},origin=$origin,offline=${offlinePlayable()})"

    override fun toString(): String = safeString()
}

data class WatchPlaylist(
    val id: String,
    val name: String,
    val trackIds: List<String> = emptyList()
) {
    init {
        require(id.isNotBlank()) { "playlist id required" }
        require(name.isNotBlank()) { "playlist name required" }
    }
}

/**
 * Watch-local library: tracks, playlists, favorites, recent playback and search.
 * It holds only logical IDs and local paths; no platform credential ever enters
 * this model.
 */
class WatchLibrary(private val maxRecent: Int = 50) {
    private val tracksById = linkedMapOf<String, WatchTrack>()
    private val playlistsById = linkedMapOf<String, WatchPlaylist>()
    private val favoriteIds = linkedSetOf<String>()
    private val recentIds = mutableListOf<String>()
    private var nextPlaylistSequence = 1

    fun addTrack(track: WatchTrack): Boolean {
        if (tracksById.containsKey(track.id)) return false
        tracksById[track.id] = track
        return true
    }

    fun removeTrack(trackId: String): Boolean {
        val removed = tracksById.remove(trackId) != null
        if (!removed) return false
        favoriteIds.remove(trackId)
        recentIds.remove(trackId)
        playlistsById.keys.toList().forEach { playlistId ->
            val playlist = playlistsById[playlistId] ?: return@forEach
            if (trackId in playlist.trackIds) {
                playlistsById[playlistId] =
                    playlist.copy(trackIds = playlist.trackIds.filterNot { it == trackId })
            }
        }
        return true
    }

    fun track(trackId: String): WatchTrack? = tracksById[trackId]

    fun tracks(): List<WatchTrack> = tracksById.values.toList()

    fun offlineTracks(): List<WatchTrack> = tracksById.values.filter { it.offlinePlayable() }

    fun createPlaylist(name: String): WatchPlaylist {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "playlist name required" }
        val playlist = WatchPlaylist(id = "watch-pl-${nextPlaylistSequence++}", name = trimmed)
        playlistsById[playlist.id] = playlist
        return playlist
    }

    fun renamePlaylist(playlistId: String, name: String): Boolean {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return false
        val playlist = playlistsById[playlistId] ?: return false
        playlistsById[playlistId] = playlist.copy(name = trimmed)
        return true
    }

    fun deletePlaylist(playlistId: String): Boolean = playlistsById.remove(playlistId) != null

    fun playlists(): List<WatchPlaylist> = playlistsById.values.toList()

    fun playlist(playlistId: String): WatchPlaylist? = playlistsById[playlistId]

    fun addToPlaylist(playlistId: String, trackId: String): Boolean {
        val playlist = playlistsById[playlistId] ?: return false
        if (!tracksById.containsKey(trackId)) return false
        if (trackId in playlist.trackIds) return false
        playlistsById[playlistId] = playlist.copy(trackIds = playlist.trackIds + trackId)
        return true
    }

    fun removeFromPlaylist(playlistId: String, trackId: String): Boolean {
        val playlist = playlistsById[playlistId] ?: return false
        if (trackId !in playlist.trackIds) return false
        playlistsById[playlistId] = playlist.copy(trackIds = playlist.trackIds.filterNot { it == trackId })
        return true
    }

    fun playlistTracks(playlistId: String): List<WatchTrack> {
        val playlist = playlistsById[playlistId] ?: return emptyList()
        return playlist.trackIds.mapNotNull { tracksById[it] }
    }

    fun toggleFavorite(trackId: String): Boolean {
        require(tracksById.containsKey(trackId)) { "unknown track" }
        return if (favoriteIds.remove(trackId)) {
            false
        } else {
            favoriteIds += trackId
            true
        }
    }

    fun isFavorite(trackId: String): Boolean = trackId in favoriteIds

    fun favorites(): List<WatchTrack> = favoriteIds.mapNotNull { tracksById[it] }

    fun markPlayed(trackId: String) {
        if (!tracksById.containsKey(trackId)) return
        recentIds.remove(trackId)
        recentIds.add(0, trackId)
        while (recentIds.size > maxRecent) {
            recentIds.removeAt(recentIds.lastIndex)
        }
    }

    fun recent(limit: Int = 20): List<WatchTrack> =
        recentIds.take(limit.coerceAtLeast(0)).mapNotNull { tracksById[it] }

    /**
     * Case-insensitive local search over title, artist and album. A blank query
     * returns the full local library so the watch remains usable offline.
     */
    fun search(query: String): List<WatchTrack> {
        val needle = query.trim()
        if (needle.isEmpty()) return tracks()
        return tracksById.values.filter { track ->
            track.title.contains(needle, ignoreCase = true) ||
                track.artist.contains(needle, ignoreCase = true) ||
                track.album.contains(needle, ignoreCase = true)
        }
    }
}
