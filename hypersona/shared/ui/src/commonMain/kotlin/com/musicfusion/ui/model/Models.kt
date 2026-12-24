package com.musicfusion.ui.model

import com.musicfusion.playback.api.PlaybackCapabilities
import com.musicfusion.playback.api.PlaybackDevice
import com.musicfusion.playback.api.PlaybackErrorKind
import com.musicfusion.playback.api.PlaybackState

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val format: String,
    val fileSizeBytes: Long,
    val hasArtwork: Boolean,
    val isFavorite: Boolean = false,
    val isRemote: Boolean = false,
    val remoteHash: String? = null,
    val remoteAlbumAudioId: String? = null,
    val remoteAlbumId: String? = null,
    val remoteCoverUrl: String? = null,
) {
    val sourceLabel: String get() = when {
        id.startsWith("netease:") -> "网易云音乐"
        id.startsWith("qq:") -> "QQ 音乐"
        isRemote -> "酷狗音乐"
        else -> "本地音乐"
    }
    fun safeString(): String = "Track(id=$id,titleLength=${title.length},format=$format)"
    override fun toString(): String = safeString()
}

data class Playlist(
    val id: String,
    val name: String,
    val trackIds: List<String> = emptyList()
)

data class LibrarySnapshot(
    val tracks: List<Track> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val favoriteIds: Set<String> = emptySet(),
    val recentTrackIds: List<String> = emptyList(),
    val addedTrackIds: List<String> = emptyList(),
    val importedAtEpochMillis: Long = 0L,
    val recentRemoteTracks: List<Track> = emptyList(),
) {
    fun track(id: String): Track? = tracks.firstOrNull { it.id == id }
        ?: recentRemoteTracks.firstOrNull { it.id == id }
    fun favorites(): List<Track> = tracks.filter { favoriteIds.contains(it.id) }
    fun playlist(id: String): Playlist? = playlists.firstOrNull { it.id == id }
    fun recentlyAdded(): List<Track> = addedTrackIds.mapNotNull { track(it) }
}

enum class RepeatMode { OFF, ALL, ONE }

enum class AppSection { HOME, SEARCH, DYNAMICS, LIBRARY, PLAYLISTS, FAVORITES, MINE }

data class PlayerUiState(
    val engineAvailable: Boolean = true,
    val playbackState: PlaybackState = PlaybackState.IDLE,
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val queueIndex: Int = -1,
    val positionMs: Long = 0L,
    val durationMs: Long? = null,
    val bufferedPositionMs: Long? = null,
    val isPlaying: Boolean = false,
    val volume: Float = 1f,
    val muted: Boolean = false,
    val speed: Float = 1f,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val shuffle: Boolean = false,
    val capabilities: PlaybackCapabilities = PlaybackCapabilities(false, false, false, false, false),
    val outputDevices: List<PlaybackDevice> = emptyList(),
    val currentLyricIndex: Int = -1,
    val errorKind: PlaybackErrorKind? = null,
    val message: String? = null
) {
    val hasTrack: Boolean get() = currentTrack != null
    val canPlay: Boolean get() = engineAvailable && currentTrack != null

    fun safeString(): String =
        "PlayerUiState(engine=$engineAvailable,state=$playbackState,hasTrack=$hasTrack," +
            "position=$positionMs,queue=${queue.size},index=$queueIndex,error=$errorKind)"
    override fun toString(): String = safeString()
}

data class SearchState(
    val query: String = "",
    val tracks: List<Track> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val isSearching: Boolean = false
)
