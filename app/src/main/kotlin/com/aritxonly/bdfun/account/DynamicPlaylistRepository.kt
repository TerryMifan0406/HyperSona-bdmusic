package com.aritxonly.bdfun.account

/** Platform-neutral shortcut identity for the five music collections on the home page. */
enum class DynamicPlaylistKind {
    RANKING,
    RADAR_RECOMMENDATION,
    DAILY_RECOMMENDATION,
    LIKED_SONGS,
    HEART_RADIO,
}

data class DynamicPlaylist(
    val id: String,
    val title: String,
    val tracks: List<HyperSonaTrack>,
    val nextPageToken: String? = null,
)

sealed interface DynamicPlaylistResult {
    data class Available(val playlist: DynamicPlaylist) : DynamicPlaylistResult
    data object NotConnected : DynamicPlaylistResult
    data object NotImplemented : DynamicPlaylistResult
    data class Failed(val message: String) : DynamicPlaylistResult
}

/**
 * Provider adapter boundary. Implementations must use the matching provider's authenticated
 * account/session and return NotImplemented until that provider endpoint is genuinely wired.
 */
fun interface DynamicPlaylistProviderAdapter {
    suspend fun load(kind: DynamicPlaylistKind, pageToken: String?): DynamicPlaylistResult
}

/**
 * Routing seam for the home shortcuts. Provider selection is resolved at call time, so a
 * platform switch immediately changes the account used by the next request.
 */
class DynamicPlaylistRepository(
    private val activeProvider: () -> HyperSonaProvider,
    private val adapters: Map<HyperSonaProvider, DynamicPlaylistProviderAdapter>,
) {
    suspend fun load(kind: DynamicPlaylistKind, pageToken: String? = null): DynamicPlaylistResult =
        adapters[activeProvider()]?.load(kind, pageToken) ?: DynamicPlaylistResult.NotImplemented

    companion object {
        fun forAccountStore(
            store: HyperSonaAccountStore,
            adapters: Map<HyperSonaProvider, DynamicPlaylistProviderAdapter>,
        ) = DynamicPlaylistRepository(activeProvider = store::activeProvider, adapters = adapters)
    }
}
 
