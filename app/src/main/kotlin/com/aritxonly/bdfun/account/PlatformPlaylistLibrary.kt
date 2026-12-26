package com.aritxonly.bdfun.account

/** Source label for playlists returned by the current signed-in account. */
enum class PlatformPlaylistCategory { LIKED, CREATED, COLLECTED, OTHER }

/** A remote playlist owned or collected by the active platform account. */
data class PlatformPlaylistSummary(
    val id: String,
    val title: String,
    val coverUrl: String? = null,
    val trackCount: Int = 0,
    val category: PlatformPlaylistCategory = PlatformPlaylistCategory.OTHER,
    /** Kugou's account-owned list id. */
    val listId: String? = null,
    /** Kugou's public/collected collection id. */
    val collectionId: String? = null,
)

sealed interface PlatformPlaylistsResult {
    data class Available(val playlists: List<PlatformPlaylistSummary>) : PlatformPlaylistsResult
    data object NotConnected : PlatformPlaylistsResult
    data class Failed(val message: String) : PlatformPlaylistsResult
}

/** Result of adding one song into an online account playlist. */
sealed interface AddTrackToPlaylistResult {
    data object Success : AddTrackToPlaylistResult
    data object NotConnected : AddTrackToPlaylistResult
    data class Failed(val message: String) : AddTrackToPlaylistResult
}

/** Result of removing songs from an online account playlist; partial removals are reported. */
data class PlaylistTrackRemovalResult(
    val removedIds: Set<String> = emptySet(),
    val notConnected: Boolean = false,
    val errorMessage: String? = null,
)
