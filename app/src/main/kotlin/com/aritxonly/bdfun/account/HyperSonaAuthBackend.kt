package com.aritxonly.bdfun.account

import android.content.Context
import android.net.Uri
import com.musicfusion.core.security.AuthorizedCredentialAccess
import com.musicfusion.core.security.CredentialId
import com.musicfusion.core.security.CredentialStore
import com.musicfusion.core.security.CredentialStoreResult
import com.musicfusion.core.security.AndroidKeystoreCredentialStore
import com.musicfusion.core.security.SecretValue
import com.musicfusion.network.createPlatformHttpTransport
import com.musicfusion.platform.kugou.KugouAccountService
import com.musicfusion.platform.kugou.KugouCloudAccountVerifier
import com.musicfusion.platform.kugou.KugouCloudApi
import com.musicfusion.platform.kugou.KugouCloudPlaylist
import com.musicfusion.platform.kugou.KugouCloudRepository
import com.musicfusion.platform.kugou.KugouCloudResult
import com.musicfusion.platform.kugou.KugouCloudTrack
import com.musicfusion.platform.kugou.KugouQrAuthProvider
import com.musicfusion.platform.kugou.KugouQrLoginCoordinator
import com.musicfusion.platform.netease.NeteaseAccountGateway
import com.musicfusion.platform.netease.NeteaseAccountService
import com.musicfusion.platform.netease.NeteaseAccountVerifierImpl
import com.musicfusion.platform.netease.NeteaseCloudApi
import com.musicfusion.platform.netease.NeteaseCloudRepository
import com.musicfusion.auth.QrEncoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

private val QQ_COOKIE_NAMES = setOf(
    "uin", "wxuin", "wxopenid", "qqmusic_uin", "qqmusicuin", "qm_keyst",
    "qqmusic_key", "musickey", "p_uin", "skey", "p_skey", "p_lskey", "lskey",
    "login_type", "tmelogintype",
)

enum class HyperSonaProvider { KUGOU, NETEASE, QQ }

data class HyperSonaTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long? = null,
    val coverUrl: String? = null,
    val playbackId: String? = null,
    val kugouAlbumId: String? = null,
    val kugouAlbumAudioId: String? = null,
    val qqMediaMid: String? = null,
    val qqSongType: Int = 0,
    /** Raw QQ catalog type (Song.type) used to derive PlaylistDetailWrite songType. */
    val qqCatalogType: Int = 0,
    /** Primary artist identifier for the track's provider; used by the artist page. */
    val artistId: String? = null,
    /** Provider marks this track as VIP or paid (Netease fee, Kugou payType, QQ pay_play). */
    val isVip: Boolean = false,
)

data class HyperSonaArtist(
    val id: String,
    val name: String,
    val provider: HyperSonaProvider,
    val avatarUrl: String? = null,
    val alias: String? = null,
    val description: String? = null,
    val songCount: Int? = null,
    val albumCount: Int? = null,
    val followers: Long? = null,
)

data class HyperSonaArtistPage(
    val artist: HyperSonaArtist,
    val songs: List<HyperSonaTrack>,
    val totalSongs: Int = songs.size,
)

sealed interface HyperSonaArtistResult {
    data class Success(val page: HyperSonaArtistPage) : HyperSonaArtistResult
    data class Failed(val message: String) : HyperSonaArtistResult
}

data class HyperSonaLyrics(val text: String, val translation: String? = null, val romanization: String? = null)

data class HyperSonaComment(
    val id: String,
    val userName: String,
    val avatarUrl: String?,
    val content: String,
    val timeMs: Long?,
    val likedCount: Int,
    val isHot: Boolean = false,
)

data class HyperSonaCommentPage(val comments: List<HyperSonaComment>, val total: Int)

data class QqAccountSnapshot(
    val connected: Boolean,
    val displayName: String? = null,
    val detail: String? = null,
    val avatarUrl: String? = null,
)

private class QqCredentialRejected : IOException()
private class QqProfileProtocolError : Exception()

private data class QqPlaybackAttempt(
    val name: String,
    val module: String,
    val method: String,
    val param: JSONObject,
    val comm: JSONObject,
    val filenameHint: String? = null,
    val qualityHint: MusicQuality? = null,
    val preview: Boolean = false,
)

private data class QqPlaybackAnswer(val url: String?, val summary: String, val isTrial: Boolean = false)

private data class QqAttemptRun(
    val source: ResolvedMusicSource?,
    val lastSummary: String,
)

/** The real HyperSona account graph, backed by Android Keystore credentials. */
class HyperSonaAuthBackend private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val transport = createPlatformHttpTransport()
    val credentialStore: CredentialStore = AndroidKeystoreCredentialStore(context.applicationContext)

    private val kugouApi = KugouCloudApi(transport)
    val kugouAccount = KugouAccountService(
        credentialStore,
        verifier = KugouCloudAccountVerifier(kugouApi),
    )
    private val kugouRepository = KugouCloudRepository(
        kugouAccount,
        kugouApi,
        Md3RustKugouTransport(RustKugouCore(context.applicationContext)),
    )

    private val neteaseApi = NeteaseCloudApi(transport)
    private val neteaseService = NeteaseAccountService(
        credentialStore,
        verifier = NeteaseAccountVerifierImpl(neteaseApi),
    )
    val neteaseAccount: NeteaseAccountGateway = neteaseService
    private val neteaseRepository = NeteaseCloudRepository(neteaseService, neteaseApi)
    private val kugouDiscovery = com.musicfusion.platform.kugou.KugouDiscoveryRepository(
        kugouAccount,
        com.musicfusion.platform.kugou.KugouDiscoveryApi(transport),
    )

    val qqAccount = QqMusicAccountService(credentialStore)

    private fun vipTrackFilterEnabled(): Boolean = appContext
        .getSharedPreferences("settings", Context.MODE_PRIVATE)
        .getBoolean(com.aritxonly.bdfun.core.domain.VIP_TRACK_FILTER_PREF_KEY, false)

    private fun filterVipTracks(tracks: List<HyperSonaTrack>): List<HyperSonaTrack> =
        com.aritxonly.bdfun.core.domain.filterVipTracks(vipTrackFilterEnabled(), tracks) { it.isVip }

    private fun filterVipPlaylistResult(result: DynamicPlaylistResult): DynamicPlaylistResult {
        if (result !is DynamicPlaylistResult.Available || !vipTrackFilterEnabled()) return result
        return DynamicPlaylistResult.Available(
            result.playlist.copy(tracks = result.playlist.tracks.filterNot { it.isVip }),
        )
    }

    private fun filterVipArtistResult(result: HyperSonaArtistResult): HyperSonaArtistResult {
        if (result !is HyperSonaArtistResult.Success || !vipTrackFilterEnabled()) return result
        return HyperSonaArtistResult.Success(
            result.page.copy(songs = result.page.songs.filterNot { it.isVip }),
        )
    }

    /** Load a real authenticated home collection using the active provider's own cloud service. */
    suspend fun homePlaylist(provider: HyperSonaProvider, kind: DynamicPlaylistKind): DynamicPlaylistResult = withContext(Dispatchers.IO) {
        val result = when (provider) {
            HyperSonaProvider.NETEASE -> loadNeteaseHomePlaylist(kind)
            HyperSonaProvider.KUGOU -> loadKugouHomePlaylist(kind)
            HyperSonaProvider.QQ -> qqAccount.homePlaylist(kind)
        }
        filterVipPlaylistResult(result)
    }

    /** All account playlists: liked, user-created and collected lists of the active platform. */
    suspend fun allPlaylists(provider: HyperSonaProvider): PlatformPlaylistsResult = withContext(Dispatchers.IO) {
        when (provider) {
            HyperSonaProvider.NETEASE -> loadNeteaseAllPlaylists()
            HyperSonaProvider.KUGOU -> loadKugouAllPlaylists()
            HyperSonaProvider.QQ -> qqAccount.allPlaylists()
        }
    }

    /** Load the tracks of one playlist returned by [allPlaylists]. */
    suspend fun platformPlaylistTracks(
        provider: HyperSonaProvider,
        playlistId: String,
        listId: String? = null,
        collectionId: String? = null,
        title: String = "",
    ): DynamicPlaylistResult = withContext(Dispatchers.IO) {
        when (provider) {
            HyperSonaProvider.NETEASE -> {
                val state = neteaseAccount.validate()
                if (state.state != com.musicfusion.platform.netease.NeteaseAccountState.CONNECTED) {
                    return@withContext DynamicPlaylistResult.NotConnected
                }
                if (playlistId.isBlank()) return@withContext DynamicPlaylistResult.Failed("歌单 ID 无效")
                when (val tracks = neteaseRepository.playlistTracks(playlistId)) {
                    is com.musicfusion.platform.netease.NeteaseCloudResult.Success -> DynamicPlaylistResult.Available(
                        DynamicPlaylist(
                            id = "netease:playlist:$playlistId",
                            title = title.ifBlank { "歌单" },
                            tracks = mapNeteaseTracks(tracks.value),
                        ),
                    )
                    is com.musicfusion.platform.netease.NeteaseCloudResult.Failure ->
                        DynamicPlaylistResult.Failed(tracks.reason)
                    is com.musicfusion.platform.netease.NeteaseCloudResult.NoCredential ->
                        DynamicPlaylistResult.NotConnected
                }
            }
            HyperSonaProvider.KUGOU -> {
                val state = kugouAccount.validate()
                if (state.state != com.musicfusion.platform.kugou.KugouAccountState.CONNECTED &&
                    state.state != com.musicfusion.platform.kugou.KugouAccountState.IDENTITY_VERIFIED
                ) return@withContext DynamicPlaylistResult.NotConnected
                val safeListId = listId?.trim()?.takeIf { it.isNotBlank() && it != "0" }
                val safeCollectionId = collectionId?.trim()?.takeIf { it.isNotBlank() && it != "0" }
                val playlist = KugouCloudPlaylist(
                    name = title.ifBlank { "歌单" },
                    count = 0,
                    listId = safeListId,
                    globalCollectionId = safeCollectionId
                        ?: playlistId.trim().takeIf { safeListId == null && it.isNotBlank() && it != "0" },
                    coverUrl = null,
                )
                val all = mutableListOf<KugouCloudTrack>()
                var page = 1
                while (page <= 20) {
                    when (val result = kugouRepository.playlistTracks(playlist, page, 300)) {
                        is KugouCloudResult.Success -> {
                            all += result.value
                            if (result.value.size < 300) break
                            page++
                        }
                        is KugouCloudResult.Failure -> return@withContext DynamicPlaylistResult.Failed(result.reason)
                        is KugouCloudResult.NoCredential -> return@withContext DynamicPlaylistResult.NotConnected
                    }
                }
                DynamicPlaylistResult.Available(
                    DynamicPlaylist(
                        id = "kugou:playlist:$playlistId",
                        title = title.ifBlank { "歌单" },
                        // Kugou's cloud playlist list returns newest-added first; reverse to the
                        // same display order used by the home "我喜欢" shortcut.
                        tracks = normalizeKugouTracks(all.asReversed()),
                    ),
                )
            }
            HyperSonaProvider.QQ -> filterVipPlaylistResult(qqAccount.playlistTracks(playlistId, title))
        }
    }

    /** Add a remote track into one of the signed-in account's online playlists. */
    suspend fun addTrackToPlaylist(
        provider: HyperSonaProvider,
        track: HyperSonaTrack,
        playlist: PlatformPlaylistSummary,
    ): AddTrackToPlaylistResult = withContext(Dispatchers.IO) {
        when (provider) {
            HyperSonaProvider.NETEASE -> addNeteaseTrackToPlaylist(track, playlist)
            HyperSonaProvider.KUGOU -> addKugouTrackToPlaylist(track, playlist)
            HyperSonaProvider.QQ -> qqAccount.addTrackToPlaylist(playlist, track)
        }
    }

    /** Remove songs from one of the signed-in account's online playlists. */
    suspend fun removeTracksFromPlaylist(
        provider: HyperSonaProvider,
        tracks: List<HyperSonaTrack>,
        playlist: PlatformPlaylistSummary,
    ): PlaylistTrackRemovalResult = withContext(Dispatchers.IO) {
        if (tracks.isEmpty()) return@withContext PlaylistTrackRemovalResult()
        when (provider) {
            HyperSonaProvider.NETEASE -> removeNeteaseTracksFromPlaylist(tracks, playlist)
            HyperSonaProvider.KUGOU -> removeKugouTracksFromPlaylist(tracks, playlist)
            HyperSonaProvider.QQ -> removeQqTracksFromPlaylist(tracks, playlist)
        }
    }

    private suspend fun addNeteaseTrackToPlaylist(
        track: HyperSonaTrack,
        playlist: PlatformPlaylistSummary,
    ): AddTrackToPlaylistResult {
        val state = neteaseAccount.validate()
        if (state.state != com.musicfusion.platform.netease.NeteaseAccountState.CONNECTED) {
            return AddTrackToPlaylistResult.NotConnected
        }
        val playlistId = playlist.id.trim()
        val trackId = track.id.trim()
        if (playlistId.isBlank()) return AddTrackToPlaylistResult.Failed("歌单 ID 无效")
        if (trackId.isBlank()) return AddTrackToPlaylistResult.Failed("歌曲 ID 无效")
        return when (val result = neteaseRepository.addTrackToPlaylist(playlistId, trackId)) {
            is com.musicfusion.platform.netease.NeteaseCloudResult.Success -> AddTrackToPlaylistResult.Success
            is com.musicfusion.platform.netease.NeteaseCloudResult.Failure ->
                AddTrackToPlaylistResult.Failed(result.reason)
            is com.musicfusion.platform.netease.NeteaseCloudResult.NoCredential ->
                AddTrackToPlaylistResult.NotConnected
        }
    }

    private suspend fun addKugouTrackToPlaylist(
        track: HyperSonaTrack,
        playlist: PlatformPlaylistSummary,
    ): AddTrackToPlaylistResult {
        val state = kugouAccount.validate()
        if (state.state != com.musicfusion.platform.kugou.KugouAccountState.CONNECTED &&
            state.state != com.musicfusion.platform.kugou.KugouAccountState.IDENTITY_VERIFIED
        ) return AddTrackToPlaylistResult.NotConnected
        val hash = track.playbackId?.takeIf(String::isNotBlank)
            ?: track.id.takeIf(String::isNotBlank)
            ?: return AddTrackToPlaylistResult.Failed("歌曲缺少酷狗标识，无法收藏")
        val known = (kugouRepository.playlists() as? KugouCloudResult.Success)?.value.orEmpty()
        val target = known.firstOrNull { candidate ->
            (!playlist.listId.isNullOrBlank() && candidate.listId == playlist.listId) ||
                (!playlist.collectionId.isNullOrBlank() && candidate.globalCollectionId == playlist.collectionId)
        } ?: KugouCloudPlaylist(
            name = playlist.title.ifBlank { "歌单" },
            count = playlist.trackCount,
            listId = playlist.listId,
            globalCollectionId = playlist.collectionId,
            coverUrl = playlist.coverUrl,
            isDefaultFavorite = playlist.category == PlatformPlaylistCategory.LIKED,
        )
        if (target.listId.isNullOrBlank() || target.listId == "0") {
            return AddTrackToPlaylistResult.Failed("该酷狗歌单不支持直接收藏歌曲")
        }
        val cloudTrack = KugouCloudTrack(
            title = track.title,
            artist = track.artist,
            hash = hash,
            albumAudioId = track.kugouAlbumAudioId,
            album = track.album,
            albumId = track.kugouAlbumId,
            durationMs = track.durationMs,
            coverUrl = track.coverUrl,
        )
        return when (val result = kugouRepository.addTrackToPlaylist(target, cloudTrack)) {
            is KugouCloudResult.Success -> AddTrackToPlaylistResult.Success
            is KugouCloudResult.NoCredential -> AddTrackToPlaylistResult.NotConnected
            is KugouCloudResult.Failure -> AddTrackToPlaylistResult.Failed(result.reason)
        }
    }

    private suspend fun removeNeteaseTracksFromPlaylist(
        tracks: List<HyperSonaTrack>,
        playlist: PlatformPlaylistSummary,
    ): PlaylistTrackRemovalResult {
        val state = neteaseAccount.validate()
        if (state.state != com.musicfusion.platform.netease.NeteaseAccountState.CONNECTED) {
            return PlaylistTrackRemovalResult(notConnected = true, errorMessage = "网易云登录态已失效")
        }
        val playlistId = playlist.id.trim()
        val ids = tracks.map { it.id.trim() }.filter(String::isNotBlank).distinct()
        if (playlistId.isBlank()) return PlaylistTrackRemovalResult(errorMessage = "歌单 ID 无效")
        if (ids.isEmpty()) return PlaylistTrackRemovalResult(errorMessage = "歌曲 ID 无效")
        return when (val result = neteaseRepository.removeTracksFromPlaylist(playlistId, ids)) {
            is com.musicfusion.platform.netease.NeteaseCloudResult.Success ->
                PlaylistTrackRemovalResult(removedIds = ids.toSet())
            is com.musicfusion.platform.netease.NeteaseCloudResult.Failure ->
                PlaylistTrackRemovalResult(errorMessage = result.reason)
            is com.musicfusion.platform.netease.NeteaseCloudResult.NoCredential ->
                PlaylistTrackRemovalResult(notConnected = true, errorMessage = "网易云登录态已失效")
        }
    }

    private suspend fun removeKugouTracksFromPlaylist(
        tracks: List<HyperSonaTrack>,
        playlist: PlatformPlaylistSummary,
    ): PlaylistTrackRemovalResult {
        val state = kugouAccount.validate()
        if (state.state != com.musicfusion.platform.kugou.KugouAccountState.CONNECTED &&
            state.state != com.musicfusion.platform.kugou.KugouAccountState.IDENTITY_VERIFIED
        ) return PlaylistTrackRemovalResult(notConnected = true, errorMessage = "酷狗登录态已失效")
        val known = (kugouRepository.playlists() as? KugouCloudResult.Success)?.value.orEmpty()
        val target = known.firstOrNull { candidate ->
            (!playlist.listId.isNullOrBlank() && candidate.listId == playlist.listId) ||
                (!playlist.collectionId.isNullOrBlank() && candidate.globalCollectionId == playlist.collectionId)
        } ?: KugouCloudPlaylist(
            name = playlist.title.ifBlank { "歌单" },
            count = playlist.trackCount,
            listId = playlist.listId,
            globalCollectionId = playlist.collectionId,
            coverUrl = playlist.coverUrl,
            isDefaultFavorite = playlist.category == PlatformPlaylistCategory.LIKED,
        )
        if (target.listId.isNullOrBlank() || target.listId == "0") {
            return PlaylistTrackRemovalResult(errorMessage = "该酷狗歌单不支持直接删除歌曲")
        }
        val removed = mutableSetOf<String>()
        var current = target
        var error: String? = null
        for (track in tracks) {
            val hash = track.playbackId?.takeIf(String::isNotBlank)
                ?: track.id.takeIf(String::isNotBlank)
            if (hash == null) {
                error = "歌曲缺少酷狗标识，无法删除"
                break
            }
            when (val result = kugouRepository.removeTrackFromPlaylist(current, hash)) {
                is KugouCloudResult.Success -> {
                    removed += track.id
                    current = KugouCloudPlaylist(
                        name = current.name,
                        count = (current.count - 1).coerceAtLeast(0),
                        listId = current.listId,
                        globalCollectionId = current.globalCollectionId,
                        coverUrl = current.coverUrl,
                        isDefaultFavorite = current.isDefaultFavorite,
                    )
                }
                is KugouCloudResult.NoCredential -> return PlaylistTrackRemovalResult(
                    removedIds = removed,
                    notConnected = true,
                    errorMessage = "酷狗登录态已失效",
                )
                is KugouCloudResult.Failure -> {
                    error = result.reason
                    break
                }
            }
        }
        return PlaylistTrackRemovalResult(removedIds = removed, errorMessage = error)
    }

    private suspend fun removeQqTracksFromPlaylist(
        tracks: List<HyperSonaTrack>,
        playlist: PlatformPlaylistSummary,
    ): PlaylistTrackRemovalResult {
        val removed = mutableSetOf<String>()
        var error: String? = null
        for (track in tracks) {
            when (val result = qqAccount.removeTrackFromPlaylist(playlist, track)) {
                AddTrackToPlaylistResult.Success -> removed += track.id
                AddTrackToPlaylistResult.NotConnected -> return PlaylistTrackRemovalResult(
                    removedIds = removed,
                    notConnected = true,
                    errorMessage = "QQ 音乐登录态已失效",
                )
                is AddTrackToPlaylistResult.Failed -> {
                    error = result.message
                    break
                }
            }
        }
        return PlaylistTrackRemovalResult(removedIds = removed, errorMessage = error)
    }

    private suspend fun loadNeteaseAllPlaylists(): PlatformPlaylistsResult {
        val state = neteaseAccount.validate()
        if (state.state != com.musicfusion.platform.netease.NeteaseAccountState.CONNECTED) {
            return PlatformPlaylistsResult.NotConnected
        }
        val ownUserId = (neteaseRepository.profile() as? com.musicfusion.platform.netease.NeteaseCloudResult.Success)?.value?.userId
        val result = mutableListOf<PlatformPlaylistSummary>()
        var pageNumber = 1
        while (pageNumber <= 10) {
            when (val page = neteaseRepository.playlistPage(pageNumber, 100)) {
                is com.musicfusion.platform.netease.NeteaseCloudResult.Success -> {
                    val items = page.value.items
                    items.forEach { playlist ->
                        val category = when {
                            playlist.isLiked -> PlatformPlaylistCategory.LIKED
                            playlist.subscribed == true -> PlatformPlaylistCategory.COLLECTED
                            ownUserId != null && playlist.creatorUserId == ownUserId -> PlatformPlaylistCategory.CREATED
                            playlist.subscribed == false -> PlatformPlaylistCategory.CREATED
                            else -> PlatformPlaylistCategory.OTHER
                        }
                        result += PlatformPlaylistSummary(
                            id = playlist.id,
                            title = playlist.name.ifBlank { "未命名歌单" },
                            coverUrl = playlist.coverUrl,
                            trackCount = playlist.count,
                            category = category,
                        )
                    }
                    if (items.isEmpty() || items.size < 100) break
                    pageNumber++
                }
                is com.musicfusion.platform.netease.NeteaseCloudResult.Failure ->
                    return PlatformPlaylistsResult.Failed(page.reason)
                is com.musicfusion.platform.netease.NeteaseCloudResult.NoCredential ->
                    return PlatformPlaylistsResult.NotConnected
            }
        }
        return PlatformPlaylistsResult.Available(result.distinctBy { it.id })
    }

    private suspend fun loadKugouAllPlaylists(): PlatformPlaylistsResult {
        val state = kugouAccount.validate()
        if (state.state != com.musicfusion.platform.kugou.KugouAccountState.CONNECTED &&
            state.state != com.musicfusion.platform.kugou.KugouAccountState.IDENTITY_VERIFIED
        ) return PlatformPlaylistsResult.NotConnected
        val result = mutableListOf<PlatformPlaylistSummary>()
        var page = 1
        while (page <= 10) {
            when (val pageResult = kugouRepository.playlistPage(page, 100)) {
                is KugouCloudResult.Success -> {
                    val items = pageResult.value.items
                    items.forEach { playlist ->
                        val listId = playlist.listId?.trim()?.takeIf { it.isNotBlank() && it != "0" }
                        val collectionId = playlist.globalCollectionId?.trim()?.takeIf { it.isNotBlank() && it != "0" }
                        val id = listId ?: collectionId ?: "kugou:${result.size}:${playlist.name}"
                        result += PlatformPlaylistSummary(
                            id = id,
                            title = playlist.name.ifBlank { "未命名歌单" },
                            coverUrl = normalizeKugouCover(playlist.coverUrl),
                            trackCount = playlist.count,
                            category = when {
                                playlist.isFavoritePlaylist() -> PlatformPlaylistCategory.LIKED
                                listId != null -> PlatformPlaylistCategory.CREATED
                                collectionId != null -> PlatformPlaylistCategory.COLLECTED
                                else -> PlatformPlaylistCategory.OTHER
                            },
                            listId = listId,
                            collectionId = collectionId,
                        )
                    }
                    if (items.isEmpty() || items.size < 100) break
                    page++
                }
                is KugouCloudResult.Failure -> return PlatformPlaylistsResult.Failed(pageResult.reason)
                is KugouCloudResult.NoCredential -> return PlatformPlaylistsResult.NotConnected
            }
        }
        return PlatformPlaylistsResult.Available(result.distinctBy { it.id })
    }

    private fun mapNeteaseTracks(
        tracks: List<com.musicfusion.platform.netease.NeteaseTrack>,
        applyVipFilter: Boolean = true,
    ): List<HyperSonaTrack> =
        tracks.map {
            HyperSonaTrack(
                it.id, it.title, it.artist, it.album, it.durationMs, it.coverUrl,
                artistId = it.artistId,
                isVip = it.fee > 0,
            )
        }.let { if (applyVipFilter) filterVipTracks(it) else it }

    private fun normalizeKugouTracks(orderedTracks: List<KugouCloudTrack>): List<HyperSonaTrack> {
        val normalized = orderedTracks.map {
            HyperSonaTrack(
                it.songId.orEmpty().ifBlank { it.hash.orEmpty() },
                it.title,
                it.artist,
                it.album,
                it.durationMs,
                normalizeKugouCover(it.coverUrl),
                it.hash,
                it.albumId,
                it.albumAudioId,
                artistId = it.artistId,
                isVip = it.payType > 0,
            )
        }
        val filterVip = vipTrackFilterEnabled()
        return normalized.mapIndexedNotNull { index, mapped ->
            if (filterVip && mapped.isVip) return@mapIndexedNotNull null
            if (!mapped.coverUrl.isNullOrBlank()) mapped
            else orderedTracks.getOrNull(index)?.let(::fetchKugouCover)?.let { mapped.copy(coverUrl = it) } ?: mapped
        }
    }

    private suspend fun loadNeteaseHomePlaylist(kind: DynamicPlaylistKind): DynamicPlaylistResult {
        val state = neteaseAccount.validate()
        if (state.state != com.musicfusion.platform.netease.NeteaseAccountState.CONNECTED) return DynamicPlaylistResult.NotConnected
        val title = when (kind) {
            DynamicPlaylistKind.RANKING -> "网易云排行榜"
            DynamicPlaylistKind.RADAR_RECOMMENDATION -> "雷达推荐"
            DynamicPlaylistKind.DAILY_RECOMMENDATION -> "每日推荐"
            DynamicPlaylistKind.LIKED_SONGS -> "我喜欢"
            DynamicPlaylistKind.HEART_RADIO -> "红心电台"
        }
        val tracks = when (kind) {
            DynamicPlaylistKind.RANKING -> {
                val charts = neteaseRepository.hotCharts() as? com.musicfusion.platform.netease.NeteaseCloudResult.Success ?: return DynamicPlaylistResult.Failed("排行榜暂时不可用")
                val chart = charts.value.firstOrNull() ?: return DynamicPlaylistResult.Failed("当前没有可用排行榜")
                (neteaseRepository.chartTracks(chart.id) as? com.musicfusion.platform.netease.NeteaseCloudResult.Success)?.value.orEmpty()
            }
            DynamicPlaylistKind.RADAR_RECOMMENDATION -> {
                val playlists = neteaseRepository.radarPlaylists() as? com.musicfusion.platform.netease.NeteaseCloudResult.Success ?: return DynamicPlaylistResult.Failed("雷达推荐暂时不可用")
                val playlist = playlists.value.firstOrNull() ?: return DynamicPlaylistResult.Failed("当前没有雷达歌单")
                (neteaseRepository.playlistTracks(playlist.id) as? com.musicfusion.platform.netease.NeteaseCloudResult.Success)?.value.orEmpty()
            }
            DynamicPlaylistKind.DAILY_RECOMMENDATION -> (neteaseRepository.dailyRecommendations() as? com.musicfusion.platform.netease.NeteaseCloudResult.Success)?.value.orEmpty()
            DynamicPlaylistKind.LIKED_SONGS -> {
                var pageNumber = 1
                var liked: com.musicfusion.platform.netease.NeteasePlaylist? = null
                while (pageNumber <= 10 && liked == null) {
                    val page = neteaseRepository.playlistPage(pageNumber, 100) as? com.musicfusion.platform.netease.NeteaseCloudResult.Success
                        ?: return DynamicPlaylistResult.Failed("无法读取账号歌单")
                    liked = page.value.items.firstOrNull { it.isLiked }
                    if (page.value.items.isEmpty() || pageNumber * page.value.pageSize >= page.value.total) break
                    pageNumber++
                }
                val selected = liked ?: return DynamicPlaylistResult.Failed("账号中未找到“我喜欢的音乐”歌单")
                (neteaseRepository.playlistTracks(selected.id) as? com.musicfusion.platform.netease.NeteaseCloudResult.Success)?.value.orEmpty()
            }
            DynamicPlaylistKind.HEART_RADIO -> (neteaseRepository.personalFm() as? com.musicfusion.platform.netease.NeteaseCloudResult.Success)?.value.orEmpty()
        }
        return DynamicPlaylistResult.Available(DynamicPlaylist(
            id = "netease:${kind.name.lowercase()}", title = title,
            tracks = mapNeteaseTracks(tracks),
        ))
    }

    private suspend fun loadKugouHomePlaylist(kind: DynamicPlaylistKind): DynamicPlaylistResult {
        val state = kugouAccount.validate()
        if (state.state != com.musicfusion.platform.kugou.KugouAccountState.CONNECTED &&
            state.state != com.musicfusion.platform.kugou.KugouAccountState.IDENTITY_VERIFIED) return DynamicPlaylistResult.NotConnected
        val title = when (kind) {
            DynamicPlaylistKind.RANKING -> "酷狗排行榜"
            DynamicPlaylistKind.RADAR_RECOMMENDATION -> "雷达推荐"
            DynamicPlaylistKind.DAILY_RECOMMENDATION -> "每日推荐"
            DynamicPlaylistKind.LIKED_SONGS -> "我喜欢"
            DynamicPlaylistKind.HEART_RADIO -> "红心电台"
        }
        val tracks = when (kind) {
            DynamicPlaylistKind.DAILY_RECOMMENDATION ->
                (kugouRepository.dailyRecommendations() as? com.musicfusion.platform.kugou.KugouCloudResult.Success)?.value.orEmpty()
            DynamicPlaylistKind.LIKED_SONGS -> {
                val playlists = kugouRepository.playlists() as? com.musicfusion.platform.kugou.KugouCloudResult.Success
                    ?: return DynamicPlaylistResult.Failed("无法读取酷狗账号歌单")
                val playlist = playlists.value.firstOrNull { it.isFavoritePlaylist() }
                    ?: return DynamicPlaylistResult.Failed("账号中暂未找到“我喜欢”歌单")
                (kugouRepository.playlistTracks(playlist, 1, 100) as? com.musicfusion.platform.kugou.KugouCloudResult.Success)?.value.orEmpty()
            }
            DynamicPlaylistKind.RANKING, DynamicPlaylistKind.RADAR_RECOMMENDATION, DynamicPlaylistKind.HEART_RADIO ->
                return DynamicPlaylistResult.NotImplemented
        }
        val orderedTracks = if (kind == DynamicPlaylistKind.LIKED_SONGS) tracks.asReversed() else tracks
        return DynamicPlaylistResult.Available(DynamicPlaylist(
            id = "kugou:${kind.name.lowercase()}", title = title,
            tracks = normalizeKugouTracks(orderedTracks),
        ))
    }

    private fun normalizeKugouCover(raw: String?): String? = raw?.trim()?.takeIf(String::isNotBlank)
        ?.replace("{size}", "400", ignoreCase = true)
        ?.replace("%7Bsize%7D", "400", ignoreCase = true)
        ?.let { if (it.startsWith("//")) "https:$it" else it.replaceFirst("http://", "https://") }

    private fun fetchKugouCover(track: com.musicfusion.platform.kugou.KugouCloudTrack): String? {
        val hash = track.hash?.takeIf(String::isNotBlank) ?: return null
        // Playlist and recommendation payloads often omit the image. Resolve the
        // exact FileHash through Kugou's search metadata before trying play data.
        val searchCover = runCatching {
            val uri = Uri.parse("https://songsearch.kugou.com/song_search_v2").buildUpon()
                .appendQueryParameter("keyword", "${track.title} ${track.artist}".trim())
                .appendQueryParameter("page", "1")
                .appendQueryParameter("pagesize", "10")
                .build()
            val rows = httpJson(uri.toString()).optJSONObject("data")?.optJSONArray("lists")
            (0 until (rows?.length() ?: 0)).firstNotNullOfOrNull { index ->
                val row = rows?.optJSONObject(index) ?: return@firstNotNullOfOrNull null
                val rowHash = row.optString("FileHash").ifBlank { row.optString("HQFileHash") }
                if (!rowHash.equals(hash, ignoreCase = true)) return@firstNotNullOfOrNull null
                normalizeKugouCover(row.optString("Image"))
            }
        }.getOrNull()
        if (!searchCover.isNullOrBlank()) return searchCover
        val uri = Uri.parse("https://wwwapi.kugou.com/yy/index.php").buildUpon()
            .appendQueryParameter("r", "play/getdata")
            .appendQueryParameter("hash", hash)
            .appendQueryParameter("album_id", track.albumId.orEmpty())
            .appendQueryParameter("mid", "1")
            .appendQueryParameter("platid", "4")
            .build()
        return runCatching {
            val text = URL(uri.toString()).openConnection().apply {
                connectTimeout = 7_000
                readTimeout = 7_000
                setRequestProperty("User-Agent", "Mozilla/5.0")
                setRequestProperty("Referer", "https://www.kugou.com/")
            }.getInputStream().bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = text.substringAfter('(', text).substringBeforeLast(')').let(::JSONObject)
            val data = json.optJSONObject("data") ?: json
            normalizeKugouCover(data.optString("album_img").ifBlank { data.optString("img") })
        }.getOrNull()
    }

    suspend fun search(
        provider: HyperSonaProvider,
        keyword: String,
        applyVipFilter: Boolean = true,
    ): List<HyperSonaTrack> = withContext(Dispatchers.IO) {
        val query = keyword.trim()
        if (query.isBlank()) return@withContext emptyList()
        when (provider) {
            HyperSonaProvider.NETEASE -> {
                when (val result = neteaseRepository.searchSongs(query, limit = 20, offset = 0)) {
                    is com.musicfusion.platform.netease.NeteaseCloudResult.Success ->
                        mapNeteaseTracks(result.value, applyVipFilter)
                    else -> emptyList()
                }
            }
            HyperSonaProvider.KUGOU -> searchKugou(query, applyVipFilter)
            HyperSonaProvider.QQ -> searchQq(query, applyVipFilter)
        }
    }

    /** Resolve a platform-authenticated stream using the same HyperSona cloud adapters as playlists. */
    suspend fun resolvePlayback(
        provider: HyperSonaProvider,
        track: HyperSonaTrack,
        quality: MusicQuality = MusicQuality.STANDARD,
    ): ResolvedMusicSource? = withContext(Dispatchers.IO) {
        when (provider) {
            HyperSonaProvider.NETEASE -> {
                val level = MusicQualitySettings.providerLevel(provider, quality)
                val result = neteaseRepository.trackUrl(track.id, level)
                val source = (result as? com.musicfusion.platform.netease.NeteaseCloudResult.Success)?.value
                    ?: return@withContext null
                val url = source.url.takeIf(String::isNotBlank) ?: return@withContext null
                val actual = MusicQuality.entries.firstOrNull {
                    it.level == (source.quality?.lowercase() ?: level)
                } ?: quality
                val codec = source.extension.orEmpty().uppercase().ifBlank {
                    if (actual in MUSIC_LOSSLESS_QUALITIES) "FLAC" else ""
                }
                ResolvedMusicSource(url, actual, codec, source.bitrate ?: 0, isTrial = source.isTrial)
            }
            HyperSonaProvider.KUGOU -> {
                val source = kugouPlaybackTrack(track)
                val level = MusicQualitySettings.providerLevel(provider, quality)
                val result = kugouRepository.trackUrl(source, level)
                val resolved = (result as? KugouCloudResult.Success)?.value
                    ?: return@withContext null
                val url = resolved.url.takeIf(String::isNotBlank) ?: return@withContext null
                val actual = kugouQualityFromLevel(resolved.quality) ?: quality
                val bitrate = resolved.bitrate?.let { if (it >= 1000) it else it * 1000 } ?: 0
                val codec = resolved.extension?.uppercase().orEmpty().ifBlank {
                    if (actual == MusicQuality.LOSSLESS) "FLAC" else "MP3"
                }
                ResolvedMusicSource(url, actual, codec, bitrate, isTrial = resolved.isTrial)
            }
            HyperSonaProvider.QQ -> qqAccount.resolvePlayback(track, quality)
        }
    }

    suspend fun playbackUrl(
        provider: HyperSonaProvider,
        track: HyperSonaTrack,
        quality: MusicQuality = MusicQuality.STANDARD,
    ): String? = resolvePlayback(provider, track, quality)?.url

    /** Query the current track's real available quality catalogue for the player menu. */
    suspend fun qualityOptions(provider: HyperSonaProvider, track: HyperSonaTrack): List<MusicQualityOption> =
        withContext(Dispatchers.IO) {
            val options = when (provider) {
                HyperSonaProvider.NETEASE -> {
                    val result = neteaseRepository.songQualityDetails(track.id)
                    val details = (result as? com.musicfusion.platform.netease.NeteaseCloudResult.Success)?.value.orEmpty()
                    val failure = result as? com.musicfusion.platform.netease.NeteaseCloudResult.Failure
                    logQuality(
                        "provider=NETEASE stage=options details=${details.size} " +
                            "failure=${failure?.reason ?: "none"} kinds=${details.map { it.level }}",
                    )
                    details.mapNotNull { detail ->
                        val quality = MusicQuality.entries.firstOrNull { it.level == detail.level }
                            ?: return@mapNotNull null
                        MusicQualityOption(
                            quality = quality,
                            codec = detail.codec,
                            sampleRate = detail.sampleRate,
                            bits = detail.bits,
                            bitrate = detail.bitrate,
                        )
                    }
                }
                HyperSonaProvider.KUGOU -> {
                    val source = kugouPlaybackTrack(track)
                    val probes = listOf(
                        Triple(MusicQuality.LOSSLESS, "flac", "FLAC"),
                        Triple(MusicQuality.HIGHER, "320", "MP3"),
                        Triple(MusicQuality.STANDARD, "128", "MP3"),
                    )
                    val result = probes.mapNotNull { (quality, level, fallbackCodec) ->
                        val probe = kugouRepository.trackUrl(source, level)
                        val success = probe as? KugouCloudResult.Success ?: return@mapNotNull null
                        val actual = kugouQualityFromLevel(success.value.quality) ?: return@mapNotNull null
                        if (actual != quality) return@mapNotNull null
                        val bitrate = success.value.bitrate?.let { if (it >= 1000) it else it * 1000 }
                            ?: when (quality) {
                                MusicQuality.HIGHER -> 320_000
                                MusicQuality.STANDARD -> 128_000
                                else -> 0
                            }
                        MusicQualityOption(
                            quality = quality,
                            codec = success.value.extension?.uppercase().orEmpty().ifBlank { fallbackCodec },
                            bitrate = bitrate,
                        )
                    }.sortedBy { it.quality.ordinal }
                    logQuality(
                        "provider=KUGOU stage=options hashPresent=${!(track.playbackId ?: track.id).isBlank()} " +
                            "options=${result.map { it.quality.name }}",
                    )
                    result
                }
                HyperSonaProvider.QQ -> qqAccount.qualityOptions(track).also { options ->
                    logQuality(
                        "provider=QQ stage=options trackIdPresent=${track.id.isNotBlank()} " +
                            "options=${options.map { it.quality.name }}",
                    )
                }
            }
            options.distinctBy { it.quality }.sortedBy { it.quality.ordinal }
        }

    private fun kugouPlaybackTrack(track: HyperSonaTrack): KugouCloudTrack = KugouCloudTrack(
        title = track.title,
        artist = track.artist,
        hash = track.playbackId?.takeIf(String::isNotBlank) ?: track.id,
        albumAudioId = track.kugouAlbumAudioId,
        album = track.album,
        albumId = track.kugouAlbumId,
        durationMs = track.durationMs,
        coverUrl = track.coverUrl,
    )

    /** Write a song's favorite state through the currently connected provider. */
    suspend fun setTrackLiked(provider: HyperSonaProvider, track: HyperSonaTrack, liked: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            when (provider) {
                HyperSonaProvider.NETEASE -> neteaseRepository.setTrackLiked(track.id, liked) is
                    com.musicfusion.platform.netease.NeteaseCloudResult.Success
                HyperSonaProvider.QQ -> qqAccount.setTrackLiked(
                    songId = track.playbackId.orEmpty(),
                    catalogType = track.qqCatalogType,
                    liked = liked,
                )
                HyperSonaProvider.KUGOU -> {
                    val action = if (liked) "add" else "del"
                    val playlists = kugouRepository.playlists() as? KugouCloudResult.Success
                    if (playlists == null) {
                        logFavorite("provider=KUGOU action=$action stage=playlists result=failed")
                        return@withContext false
                    }
                    val favoritePlaylist = playlists.value.firstOrNull { it.isFavoritePlaylist() }
                    if (favoritePlaylist == null) {
                        logFavorite(
                            "provider=KUGOU action=$action stage=playlists result=no_favorite " +
                                "rows=${playlists.value.size} names=${playlists.value.take(5).map { it.name }}",
                        )
                        return@withContext false
                    }
                    val hash = track.playbackId?.takeIf(String::isNotBlank)
                        ?: track.id.takeIf(String::isNotBlank)
                        ?: run {
                            logFavorite("provider=KUGOU action=$action stage=track result=missing_hash")
                            return@withContext false
                        }
                    val cloudTrack = KugouCloudTrack(
                        title = track.title,
                        artist = track.artist,
                        hash = hash,
                        albumAudioId = track.kugouAlbumAudioId,
                        album = track.album,
                        albumId = track.kugouAlbumId,
                        durationMs = track.durationMs,
                        coverUrl = track.coverUrl,
                    )
                    val result = if (liked) {
                        kugouRepository.addTrackToPlaylist(favoritePlaylist, cloudTrack)
                    } else {
                        kugouRepository.removeTrackFromPlaylist(favoritePlaylist, hash)
                    }
                    val failure = result as? KugouCloudResult.Failure
                    logFavorite(
                        "provider=KUGOU action=$action listId=${favoritePlaylist.listId} " +
                            "listCount=${favoritePlaylist.count} defaultFavorite=${favoritePlaylist.isDefaultFavorite} " +
                            "hashLength=${hash.length} albumIdPresent=${!track.kugouAlbumId.isNullOrBlank()} " +
                            "albumAudioIdPresent=${!track.kugouAlbumAudioId.isNullOrBlank()} " +
                            "result=${if (result is KugouCloudResult.Success) "success" else "failure"} " +
                            "kind=${failure?.kind?.name ?: "none"} reason=${failure?.reason ?: "none"}",
                    )
                    result is KugouCloudResult.Success
                }
            }
        }

    /** Fetch timed lyrics through the same provider account/session used for playback. */
    suspend fun lyrics(provider: HyperSonaProvider, track: HyperSonaTrack): HyperSonaLyrics? = withContext(Dispatchers.IO) {
        when (provider) {
            HyperSonaProvider.NETEASE -> {
                val payload = (neteaseRepository.lyrics(track.id) as? com.musicfusion.platform.netease.NeteaseCloudResult.Success)?.value
                    ?: return@withContext null
                val yrcText = payload.yrc?.takeIf(String::isNotBlank)?.let(::normalizeNeteaseYrcText)
                val lrcText = payload.lrc?.takeIf(String::isNotBlank)?.let(::normalizeNeteaseYrcText)
                val normalized = when {
                    yrcText != null && yrcText.contains("]<") -> yrcText
                    lrcText != null -> lrcText
                    yrcText != null -> yrcText
                    else -> payload.lrc
                }
                normalized?.let { HyperSonaLyrics(it, payload.translation) }
            }
            HyperSonaProvider.KUGOU -> {
                // Kugou's FileHash and EMixSongID are different identifiers.
                // Search results also use the hash as track.id, so treating
                // that same value as album_audio_id can poison lyric lookup.
                val hashes = listOfNotNull(track.playbackId?.takeIf(String::isNotBlank))
                    .ifEmpty { listOf(track.id).filter(String::isNotBlank) }
                    .distinct()
                // EMixSongID is optional in several Kugou result sources. The
                // MD3 lyric route can search by FileHash/title without it, so
                // always retain a hash-only fallback instead of letting an
                // empty audio-ID list skip the request loop entirely.
                val audioIds: List<String?> = listOfNotNull(
                    track.kugouAlbumAudioId?.trim()?.takeIf(String::isNotBlank),
                ).distinct() + listOf(null)
                var payload: com.musicfusion.platform.kugou.KugouLyricPayload? = null
                val failureKinds = linkedSetOf<String>()
                var attempts = 0
                for (hash in hashes) {
                    for (audioId in audioIds) {
                        attempts++
                        val lyricResult = try {
                            kugouRepository.lyrics(
                                hash = hash,
                                songName = track.title,
                                albumAudioId = audioId,
                                durationMs = track.durationMs,
                            )
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (error: Exception) {
                            failureKinds += "exception_${error.javaClass.simpleName}"
                            null
                        }
                        when (val result = lyricResult) {
                            is com.musicfusion.platform.kugou.KugouCloudResult.Success -> {
                                payload = result.value
                                if (!payload.preferredText.isNullOrBlank()) break
                                failureKinds += "empty_payload"
                            }
                            is com.musicfusion.platform.kugou.KugouCloudResult.Failure -> failureKinds += result.kind.name
                            is com.musicfusion.platform.kugou.KugouCloudResult.NoCredential -> failureKinds += "no_credential"
                            null -> Unit
                        }
                    }
                    if (!payload?.preferredText.isNullOrBlank()) break
                }
                val result = payload?.takeIf { !it.preferredText.isNullOrBlank() }
                if (com.aritxonly.bdfun.BuildConfig.DEBUG) {
                    com.aritxonly.bdfun.data.LogCollector.record(
                        "MUSIC_LYRICS",
                        "provider=kugou result=${if (result == null) "empty" else "available"} attempts=$attempts " +
                            "hashCandidates=${hashes.size} audioIdCandidates=${audioIds.count { it != null }} " +
                            "hashOnlyFallback=true " +
                            "textChars=${result?.preferredText?.length ?: 0} " +
                            "hasTimedPayload=${result?.preferredText?.contains(Regex("""(?m)^\[(?:\d{1,3}:|\d+,\d+])""")) == true} " +
                            "failures=${failureKinds.joinToString(",").ifBlank { "none" }}",
                    )
                }
                result ?: return@withContext null
                // The upstream payload can contain non-empty but undecodable
                // KRC text alongside a valid LRC fallback. Selecting only
                // preferredText (KRC-first) made the player say "暂无歌词"
                // even though the same response carried usable LRC.
                listOfNotNull(result.decodedKrc, result.decodedLrc)
                    .distinct()
                    .firstNotNullOfOrNull { text ->
                        val parsed = com.musicfusion.ui.lyrics.LyricsParser.parse(
                            text = text,
                            source = if (text === result.decodedKrc) "KRC" else "LRC",
                            translationText = result.translationLrc,
                            romaText = result.romaLrc,
                        )
                        text.takeIf { !parsed.isEmpty }
                    }
                    ?.let { HyperSonaLyrics(it, result.translationLrc, result.romaLrc) }
            }
            HyperSonaProvider.QQ -> {
                val cookie = qqAccount.cookieHeader()
                val uri = Uri.parse("https://c.y.qq.com/lyric/fcgi-bin/fcg_query_lyric_new.fcg").buildUpon()
                    .appendQueryParameter("songmid", track.id)
                    .appendQueryParameter("nobase64", "1")
                    .appendQueryParameter("format", "json")
                    .appendQueryParameter("inCharset", "utf8")
                    .appendQueryParameter("outCharset", "utf-8")
                    .appendQueryParameter("notice", "0")
                    .appendQueryParameter("platform", "yqq.json")
                    .appendQueryParameter("needNewCode", "0")
                    .appendQueryParameter("g_tk", (cookie?.qqToken() ?: 5381).toString())
                    .build()
                val payload = httpJson(uri.toString(), cookie)
                if (com.aritxonly.bdfun.BuildConfig.DEBUG) {
                    com.aritxonly.bdfun.data.LogCollector.record(
                        "MUSIC_LYRICS",
                        "provider=qq response retcode=${payload.optInt("retcode", -1)} " +
                            "code=${payload.optInt("code", -1)} " +
                            "lyricChars=${payload.optString("lyric").length} " +
                            "transChars=${payload.optString("trans").length}",
                    )
                }
                fun text(name: String): String? = payload.optString(name).trim().takeIf(String::isNotBlank)?.let { value ->
                    val raw = value.removePrefix("\uFEFF")
                    if (raw.startsWith("[") || raw.startsWith("<?xml", ignoreCase = true)) raw
                    else runCatching {
                        android.util.Base64.decode(raw, android.util.Base64.DEFAULT).toString(Charsets.UTF_8)
                    }.getOrNull()?.takeIf { decoded -> decoded.any(Char::isLetter) }
                        ?: raw
                }
                text("lyric")?.let { HyperSonaLyrics(it, text("trans")) }
            }
        }
    }

    /** Read comments from the active music provider; never falls back to bdFun's video comments. */
    suspend fun comments(provider: HyperSonaProvider, track: HyperSonaTrack): HyperSonaCommentPage? = withContext(Dispatchers.IO) {
        when (provider) {
            HyperSonaProvider.NETEASE -> {
                val result = neteaseRepository.comments(track.id, limit = 80, offset = 0)
                val rows = (result as? com.musicfusion.platform.netease.NeteaseCloudResult.Success)?.value
                    ?: return@withContext null
                HyperSonaCommentPage(rows.map {
                    HyperSonaComment(it.id, it.userName, it.avatarUrl, it.content, it.time, it.likedCount)
                }, rows.size)
            }
            HyperSonaProvider.KUGOU -> {
                val discovery = com.musicfusion.platform.kugou.KugouDiscoveryRepository(
                    kugouAccount,
                    com.musicfusion.platform.kugou.KugouDiscoveryApi(transport),
                )
                // Kugou's comment endpoint requires MixSongID, not FileHash.
                // Search results use FileHash as track.id and keep MixSongID
                // separately in kugouAlbumAudioId, so passing track.id here
                // silently requests comments for the wrong song identifier.
                val mixSongIds = listOf(track.kugouAlbumAudioId, track.playbackId, track.id)
                    .filterNotNull().map(String::trim).filter(String::isNotBlank).distinct()
                var page: com.musicfusion.platform.kugou.KugouCommentPage? = null
                val failures = mutableListOf<String>()
                for (mixSongId in mixSongIds) {
                    when (val result = discovery.songComments(mixSongId, page = 1, pageSize = 50)) {
                        is com.musicfusion.platform.kugou.KugouCloudResult.Success -> {
                            page = result.value
                            if (page.comments.isNotEmpty() || page.hotComments.isNotEmpty()) break
                        }
                        is com.musicfusion.platform.kugou.KugouCloudResult.Failure -> failures += result.kind.name
                        is com.musicfusion.platform.kugou.KugouCloudResult.NoCredential -> failures += "no_credential"
                    }
                }
                if (com.aritxonly.bdfun.BuildConfig.DEBUG) {
                    com.aritxonly.bdfun.data.LogCollector.record(
                        "MUSIC_COMMENTS",
                        "provider=kugou result=${if (page == null) "failure" else "success"} " +
                            "idCandidates=${mixSongIds.size} rows=${page?.comments?.size ?: 0} " +
                            "hotRows=${page?.hotComments?.size ?: 0} " +
                            "failures=${failures.joinToString(",").ifBlank { "none" }}",
                    )
                }
                val resolvedPage = page ?: return@withContext null
                val rows = (resolvedPage.hotComments + resolvedPage.comments).distinctBy { it.id }
                HyperSonaCommentPage(rows.map {
                    HyperSonaComment(it.id, it.username, it.avatarUrl, it.content,
                        it.createdSeconds?.times(1_000), it.likes, it.isHot)
                }, maxOf(resolvedPage.total, rows.size))
            }
            HyperSonaProvider.QQ -> null
        }
    }

    /** Load an artist's public profile and hot songs from the active provider. */
    suspend fun artistPage(
        provider: HyperSonaProvider,
        artistId: String? = null,
        artistName: String = "",
    ): HyperSonaArtistResult = withContext(Dispatchers.IO) {
        try {
            when (provider) {
                HyperSonaProvider.KUGOU -> loadKugouArtistPage(artistId.orEmpty(), artistName)
                HyperSonaProvider.NETEASE -> loadNeteaseArtistPage(artistId.orEmpty(), artistName)
                HyperSonaProvider.QQ -> filterVipArtistResult(qqAccount.artistPage(artistId.orEmpty(), artistName))
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            HyperSonaArtistResult.Failed("读取歌手主页失败，请稍后重试")
        }
    }

    private fun resolveKugouArtist(keyword: String): Pair<String, com.musicfusion.platform.kugou.KugouArtistSummary?> {
        val query = keyword.trim()
        if (query.isBlank()) return "" to null
        val search = kugouDiscovery.searchArtists(query, page = 1, pageSize = 10)
        val items = (search as? com.musicfusion.platform.kugou.KugouCloudResult.Success)?.value?.items.orEmpty()
        val matched = items.firstOrNull { it.name.equals(query, ignoreCase = true) } ?: items.firstOrNull()
        if (matched != null) return matched.id to matched
        val fallbackTrack = runCatching { searchKugou(query) }.getOrDefault(emptyList())
            .firstOrNull { it.artist.equals(query, ignoreCase = true) || it.artist.contains(query) }
        return fallbackTrack?.artistId.orEmpty() to null
    }

    private fun loadKugouArtistPage(artistIdInput: String, nameHint: String): HyperSonaArtistResult {
        var artistId = artistIdInput.trim()
        var summary: com.musicfusion.platform.kugou.KugouArtistSummary? = null
        if (artistId.isBlank()) {
            if (nameHint.isBlank()) return HyperSonaArtistResult.Failed("缺少歌手信息")
            val resolved = resolveKugouArtist(nameHint)
            artistId = resolved.first
            summary = resolved.second
            if (artistId.isBlank()) return HyperSonaArtistResult.Failed("未找到该歌手")
        }
        val detailResult = kugouDiscovery.artistDetail(artistId)
        val detail = (detailResult as? com.musicfusion.platform.kugou.KugouCloudResult.Success)?.value
        if (detail == null && summary == null && nameHint.isNotBlank()) {
            val resolved = resolveKugouArtist(nameHint)
            if (resolved.first == artistId) summary = resolved.second
        }
        val songsResult = kugouDiscovery.artistSongs(artistId, page = 1, pageSize = 50)
        val songItems = (songsResult as? com.musicfusion.platform.kugou.KugouCloudResult.Success)?.value?.items.orEmpty()
        val songs = normalizeKugouTracks(songItems).map {
            if (it.artistId.isNullOrBlank()) it.copy(artistId = artistId) else it
        }
        val songFailure = (songsResult as? com.musicfusion.platform.kugou.KugouCloudResult.Failure)?.reason
        if (detail == null && summary == null && songs.isEmpty()) {
            return HyperSonaArtistResult.Failed(songFailure ?: "未找到该歌手的公开资料")
        }
        val profile = HyperSonaArtist(
            id = artistId,
            name = detail?.name ?: summary?.name ?: nameHint.ifBlank { "歌手" },
            provider = HyperSonaProvider.KUGOU,
            avatarUrl = detail?.coverUrl ?: summary?.coverUrl ?: songs.firstOrNull()?.coverUrl,
            description = detail?.intro,
            songCount = detail?.songCount ?: summary?.songCount ?: songs.size,
            albumCount = detail?.albumCount ?: summary?.albumCount,
            followers = detail?.followers ?: summary?.followers,
        )
        val total = detail?.songCount ?: summary?.songCount ?: songs.size
        return HyperSonaArtistResult.Success(HyperSonaArtistPage(profile, songs, maxOf(total, songs.size)))
    }

    private fun searchNeteaseArtistByName(keyword: String): HyperSonaArtist? {
        val query = keyword.trim()
        if (query.isBlank()) return null
        val root = runCatching {
            httpJson(
                "https://music.163.com/api/search/get/web?s=${Uri.encode(query)}&type=100&limit=20&offset=0",
                referer = "https://music.163.com/",
                origin = "https://music.163.com",
            )
        }.getOrNull() ?: return null
        val rows = root.optJSONObject("result")?.optJSONArray("artists") ?: return null
        val candidates = (0 until rows.length()).mapNotNull { index ->
            val row = rows.optJSONObject(index) ?: return@mapNotNull null
            val id = row.optString("id").trim().takeIf(String::isNotBlank) ?: return@mapNotNull null
            val name = row.optString("name").trim().takeIf(String::isNotBlank) ?: return@mapNotNull null
            val aliasArray = row.optJSONArray("alias")
            val alias = if (aliasArray == null) null else {
                (0 until aliasArray.length()).mapNotNull { i ->
                    aliasArray.optString(i).trim().takeIf(String::isNotBlank)
                }.joinToString(" / ").takeIf(String::isNotBlank)
            }
            HyperSonaArtist(
                id = id,
                name = name,
                provider = HyperSonaProvider.NETEASE,
                avatarUrl = row.optString("picUrl").trim().takeIf(String::isNotBlank)
                    ?: row.optString("img1v1Url").trim().takeIf(String::isNotBlank),
                alias = alias,
                songCount = row.optInt("musicSize").takeIf { it > 0 },
                albumCount = row.optInt("albumSize").takeIf { it > 0 },
            )
        }
        return candidates.firstOrNull { candidate ->
            candidate.name.equals(query, ignoreCase = true) ||
                candidate.alias?.split("/")?.any { it.trim().equals(query, ignoreCase = true) } == true
        } ?: candidates.firstOrNull()
    }

    private fun loadNeteaseArtistPage(artistIdInput: String, nameHint: String): HyperSonaArtistResult {
        var artistId = artistIdInput.trim()
        var summary: HyperSonaArtist? = null
        if (artistId.isBlank()) {
            if (nameHint.isBlank()) return HyperSonaArtistResult.Failed("缺少歌手信息")
            summary = searchNeteaseArtistByName(nameHint)
            artistId = summary?.id.orEmpty()
            if (artistId.isBlank()) return HyperSonaArtistResult.Failed("未找到该歌手")
        }
        val detail = runCatching {
            httpJson(
                "https://music.163.com/api/artist/$artistId",
                referer = "https://music.163.com/",
                origin = "https://music.163.com",
            ).optJSONObject("artist")
        }.getOrNull()
        if (detail == null && summary == null && nameHint.isNotBlank()) {
            summary = searchNeteaseArtistByName(nameHint)?.takeIf { it.id == artistId }
        }
        val songsResult = neteaseRepository.artistSongs(artistId, 50, 0)
        val songs = when (songsResult) {
            is com.musicfusion.platform.netease.NeteaseCloudResult.Success ->
                mapNeteaseTracks(songsResult.value).map {
                    if (it.artistId.isNullOrBlank()) it.copy(artistId = artistId) else it
                }
            else -> emptyList()
        }
        val songFailure = (songsResult as? com.musicfusion.platform.netease.NeteaseCloudResult.Failure)?.reason
        if (detail == null && summary == null && songs.isEmpty()) {
            return HyperSonaArtistResult.Failed(songFailure ?: "未找到该歌手的公开资料")
        }
        val aliases = detail?.optJSONArray("alias")?.let { array ->
            (0 until array.length()).mapNotNull { index ->
                array.optString(index).trim().takeIf(String::isNotBlank)
            }.joinToString(" / ").takeIf(String::isNotBlank)
        } ?: summary?.alias
        val description = detail?.optString("briefDesc")?.trim()?.takeIf(String::isNotBlank)
            ?: detail?.optString("trans")?.trim()?.takeIf(String::isNotBlank)
        val musicSize = detail?.optInt("musicSize")?.takeIf { it > 0 } ?: summary?.songCount
        val albumSize = detail?.optInt("albumSize")?.takeIf { it > 0 } ?: summary?.albumCount
        val profile = HyperSonaArtist(
            id = artistId,
            name = detail?.optString("name")?.trim()?.takeIf(String::isNotBlank)
                ?: summary?.name ?: nameHint.ifBlank { "歌手" },
            provider = HyperSonaProvider.NETEASE,
            avatarUrl = detail?.optString("picUrl")?.trim()?.takeIf(String::isNotBlank)
                ?: detail?.optString("img1v1Url")?.trim()?.takeIf(String::isNotBlank)
                ?: summary?.avatarUrl ?: songs.firstOrNull()?.coverUrl,
            alias = aliases,
            description = description,
            songCount = musicSize ?: songs.size,
            albumCount = albumSize,
        )
        val total = musicSize ?: songs.size
        return HyperSonaArtistResult.Success(HyperSonaArtistPage(profile, songs, maxOf(total, songs.size)))
    }

    private fun searchKugou(query: String, applyVipFilter: Boolean = true): List<HyperSonaTrack> {
        val uri = Uri.parse("https://songsearch.kugou.com/song_search_v2").buildUpon()
            .appendQueryParameter("keyword", query)
            .appendQueryParameter("page", "1")
            .appendQueryParameter("pagesize", "20")
            .appendQueryParameter("platform", "WebFilter")
            .appendQueryParameter("tag", "em")
            .appendQueryParameter("filter", "2")
            .appendQueryParameter("iscorrection", "1")
            .appendQueryParameter("privilege_filter", "0")
            .appendQueryParameter("userid", "-1")
            .appendQueryParameter("clientver", "2000")
            .build()
        val root = httpJson(
            uri.toString(),
            referer = "https://www.kugou.com/",
            origin = "https://www.kugou.com",
        )
        val rows = root.optJSONObject("data")?.optJSONArray("lists") ?: return emptyList()
        return buildList {
            for (i in 0 until rows.length()) {
                val row = rows.optJSONObject(i) ?: continue
                val fileHash = row.optString("FileHash").trim().takeIf(String::isNotBlank)
                val mixId = row.optString("EMixSongID").trim().ifBlank { row.optString("MixSongID").trim() }
                    .takeIf(String::isNotBlank)
                val id = fileHash ?: mixId ?: continue
                add(HyperSonaTrack(
                    id = id,
                    title = cleanKugouSearchText(row.optString("SongName")).ifBlank { "未知歌曲" },
                    artist = cleanKugouSearchText(row.optString("SingerName")),
                    album = cleanKugouSearchText(row.optString("AlbumName")),
                    durationMs = row.optLong("Duration").takeIf { it > 0 }?.times(1000),
                    coverUrl = normalizeKugouCover(row.optString("Image")),
                    playbackId = fileHash,
                    kugouAlbumId = row.optString("AlbumID").trim().takeIf(String::isNotBlank),
                    kugouAlbumAudioId = mixId,
                    artistId = row.kugouArtistId(),
                    isVip = row.optInt("PayType", row.optInt("pay_type", row.optInt("HQPayType", 0))) > 0,
                ))
            }
        }.let { if (applyVipFilter) filterVipTracks(it) else it }
    }

    private fun searchQq(query: String, applyVipFilter: Boolean = true): List<HyperSonaTrack> {
        val uri = Uri.parse("https://c.y.qq.com/soso/fcgi-bin/client_search_cp").buildUpon()
            .appendQueryParameter("format", "json").appendQueryParameter("p", "1")
            .appendQueryParameter("n", "20").appendQueryParameter("w", query)
            .appendQueryParameter("inCharset", "utf8")
            .appendQueryParameter("outCharset", "utf-8")
            .appendQueryParameter("notice", "0")
            .appendQueryParameter("platform", "yqq.json")
            .appendQueryParameter("needNewCode", "0")
            .appendQueryParameter("remoteplace", "txt.yqq.song")
            .appendQueryParameter("t", "0")
            .appendQueryParameter("aggr", "1")
            .appendQueryParameter("cr", "1")
            .appendQueryParameter("catZhida", "1")
            .appendQueryParameter("lossless", "0")
            .appendQueryParameter("flag_qc", "0")
            .build()
        val root = httpJson(uri.toString(), qqAccount.cookieHeader())
        val rows = root.optJSONObject("data")?.optJSONObject("song")?.optJSONArray("list") ?: return emptyList()
        return buildList {
            for (i in 0 until rows.length()) {
                val row = rows.optJSONObject(i) ?: continue
                val singers = row.optJSONArray("singer")
                val artist = singers?.optJSONObject(0)?.optString("name").orEmpty()
                val artistMid = singers?.optJSONObject(0)?.optString("mid").orEmpty()
                    .ifBlank { row.optString("singer_mid") }.takeIf(String::isNotBlank)
                val albumObj = row.optJSONObject("album")
                val album = albumObj?.optString("name").orEmpty().ifBlank { row.optString("albumname") }
                val albumMid = albumObj?.optString("mid").orEmpty().ifBlank { row.optString("albummid") }
                val id = row.optString("mid").ifBlank { row.optString("songmid") }
                if (id.isBlank()) continue
                val cover = albumMid.trim().takeIf(String::isNotBlank)
                    ?.let { "https://y.gtimg.cn/music/photo_new/T002R300x300M000$it.jpg" }
                val file = row.optJSONObject("file")
                val numericSongId = listOf("songid", "id").firstNotNullOfOrNull { key ->
                    row.optString(key).trim().takeIf { value ->
                        value.toLongOrNull()?.let { it > 0 } == true
                    }
                }
                add(HyperSonaTrack(
                    id = id,
                    title = row.optString("songname").ifBlank { "未知歌曲" },
                    artist = artist,
                    album = album,
                    durationMs = row.optLong("interval").takeIf { it > 0 }?.times(1000),
                    coverUrl = cover,
                    playbackId = numericSongId,
                    qqMediaMid = file?.optString("media_mid").orEmpty()
                        .ifBlank { row.optString("media_mid") }.takeIf(String::isNotBlank),
                    qqSongType = row.optInt("songtype", 0),
                    qqCatalogType = row.optInt("type", row.optInt("songtype", 0)),
                    artistId = artistMid,
                    isVip = row.qqPayVip(),
                ))
            }
        }.let { if (applyVipFilter) filterVipTracks(it) else it }
    }

    private fun httpJson(
        url: String,
        cookie: String? = null,
        referer: String = "https://y.qq.com/",
        origin: String = "https://y.qq.com",
    ): JSONObject {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            connection.setRequestProperty("Referer", referer)
            connection.setRequestProperty("Origin", origin)
            connection.setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36",
            )
            if (!cookie.isNullOrBlank()) connection.setRequestProperty("Cookie", cookie)
            if (connection.responseCode !in 200..299) throw IOException("HTTP ${connection.responseCode}")
            return JSONObject(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
        } finally { connection.disconnect() }
    }

    fun newKugouQrLogin(encoder: QrEncoder): KugouQrLoginCoordinator =
        KugouQrLoginCoordinator(
            KugouQrAuthProvider(transport, encoder = encoder),
            kugouAccount,
        )

    companion object {
        private val lock = Any()
        @Volatile private var instance: HyperSonaAuthBackend? = null

        fun get(context: Context): HyperSonaAuthBackend =
            instance ?: synchronized(lock) {
                instance ?: HyperSonaAuthBackend(context.applicationContext).also { instance = it }
            }
    }
}

/** Minimal QQ Music account service used by the real WebView login flow. */
class QqMusicAccountService(private val store: CredentialStore) {
    private val access = AuthorizedCredentialAccess(store)
    @Volatile private var userPlaylistCache: UserPlaylistCache? = null

    private data class UserPlaylistCache(val userId: String, val loadedAtMs: Long, val rows: List<JSONObject>)
    private data class QqChart(val id: String, val period: String, val title: String, val count: Int)

    suspend fun snapshot(): QqAccountSnapshot = withContext(Dispatchers.IO) {
        val cookie = loadCookie() ?: return@withContext QqAccountSnapshot(false, detail = "尚未登录 QQ 音乐")
        try {
            if (!hasLogin(cookie)) return@withContext QqAccountSnapshot(false, detail = "QQ 音乐登录凭证不完整，请重新登录")
            val data = profile(cookie)
            val profile = data.optJSONObject("creator") ?: data
            val name = profile.optString("nick").ifBlank { profile.optString("nickname") }
            val avatar = profile.optString("headpic")
                .ifBlank { profile.optString("logo") }
                .ifBlank { profile.optString("avatarUrl") }
                .ifBlank { profile.optString("avatar") }
                .takeIf { it.isNotBlank() }
            QqAccountSnapshot(
                connected = true,
                displayName = name.takeIf { it.isNotBlank() } ?: "QQ 音乐用户",
                detail = if (name.isBlank()) "QQ 音乐登录有效，昵称暂不可用" else "QQ 音乐登录态有效",
                avatarUrl = avatar,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: QqCredentialRejected) {
            QqAccountSnapshot(false, detail = "QQ 音乐服务器拒绝了登录凭证，请重新登录")
        } catch (_: QqProfileProtocolError) {
            QqAccountSnapshot(false, detail = "QQ 音乐账号信息返回格式无法识别")
        } catch (e: Exception) {
            QqAccountSnapshot(false, detail = "暂时无法连接 QQ 音乐验证登录态")
        }
    }

    suspend fun importCookie(raw: String): QqAccountSnapshot = withContext(Dispatchers.IO) {
        if (!hasLogin(raw)) return@withContext QqAccountSnapshot(false, detail = "Cookie 中未找到 QQ 音乐会话密钥")
        val normalized = raw.qqCookies().entries.joinToString("; ") { (key, value) ->
            val name = when (key) {
                "qqmusicuin" -> "qqmusicUin"
                "tmelogintype" -> "tmeLoginType"
                else -> key
            }
            "$name=$value"
        }
        val secret = SecretValue.fromUtf8(normalized)
        val saved = try { store.save(CredentialId.QQ_MUSIC_COOKIE, secret) } finally { secret.clear() }
        if (saved is CredentialStoreResult.Success) snapshot()
        else QqAccountSnapshot(false, detail = "安全存储不可用，QQ 音乐登录态未保存")
    }

    suspend fun clear(): QqAccountSnapshot = withContext(Dispatchers.IO) {
        store.delete(CredentialId.QQ_MUSIC_COOKIE)
        QqAccountSnapshot(false, detail = "QQ 音乐登录态已清除")
    }

    private fun loadCookie(): String? =
        (access.withBytes(CredentialId.QQ_MUSIC_COOKIE) { it.decodeToString() } as? CredentialStoreResult.Success)?.value

    fun cookieHeader(): String? = loadCookie()

    private val qqTrackInfoCache = java.util.concurrent.ConcurrentHashMap<String, JSONObject>()

    /** Query QQ track_info.file sizes to expose only real available levels. */
    suspend fun qualityOptions(track: HyperSonaTrack): List<MusicQualityOption> = withContext(Dispatchers.IO) {
        val cookie = loadCookie() ?: return@withContext emptyList()
        if (track.id.isBlank() || !hasLogin(cookie)) return@withContext emptyList()
        try {
            val trackInfo = qqTrackInfo(cookie, track.id) ?: return@withContext emptyList()
            parseQqQualityOptions(trackInfo)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun qqTrackInfo(cookie: String, songmid: String, force: Boolean = false): JSONObject? {
        if (songmid.isBlank()) return null
        if (!force) qqTrackInfoCache[songmid]?.let { return it }
        val data = rpc(cookie, "music.pf_song_detail_svr", "get_song_detail_yqq", mapOf(
            "song_mid" to songmid,
            "song_type" to 0,
        ))
        val trackInfo = data.optJSONObject("track_info") ?: return null
        qqTrackInfoCache[songmid] = trackInfo
        return trackInfo
    }

    private fun parseQqQualityOptions(trackInfo: JSONObject): List<MusicQualityOption> {
        val file = trackInfo.optJSONObject("file") ?: trackInfo
        val durationSec = trackInfo.optLong("interval", 0L).coerceAtLeast(0L)
        fun estBitrate(bytes: Long): Int =
            if (bytes > 0L && durationSec > 0L) ((bytes * 8L) / durationSec).toInt() else 0
        val size128 = file.optLong("size_128mp3", file.optLong("size_128", 0L))
        val size96aac = file.optLong("size_96aac", file.optLong("size_48aac", 0L))
        val size192ogg = file.optLong("size_192ogg", 0L)
        val size192aac = file.optLong("size_192aac", 0L)
        val size320 = file.optLong("size_320mp3", file.optLong("size_320", 0L))
        val sizeFlac = file.optLong("size_flac", 0L)
        val sizeApe = file.optLong("size_ape", 0L)
        val sizeHires = file.optLong("size_hires", 0L)
        val sizeNew = file.optJSONArray("size_new")
        val sizeMaster = sizeNew?.optLong(0, 0L) ?: 0L
        val sizeSpatial = sizeNew?.optLong(1, 0L) ?: 0L
        val sizeVivid = sizeNew?.optLong(2, 0L) ?: 0L
        return buildList {
            if (size128 > 0L) add(MusicQualityOption(MusicQuality.STANDARD, "MP3", bitrate = 128_000))
            else if (size96aac > 0L) add(MusicQualityOption(MusicQuality.STANDARD, "AAC", bitrate = 96_000))
            if (size192ogg > 0L) add(MusicQualityOption(MusicQuality.HIGHER, "OGG", bitrate = 192_000))
            else if (size192aac > 0L) add(MusicQualityOption(MusicQuality.HIGHER, "AAC", bitrate = 192_000))
            if (size320 > 0L) add(MusicQualityOption(MusicQuality.HIGH, "MP3", bitrate = 320_000))
            if (sizeFlac > 0L) add(MusicQualityOption(MusicQuality.LOSSLESS, "FLAC", bitrate = estBitrate(sizeFlac)))
            else if (sizeApe > 0L) add(MusicQualityOption(MusicQuality.LOSSLESS, "APE", bitrate = estBitrate(sizeApe)))
            if (sizeHires > 0L) add(MusicQualityOption(MusicQuality.HIRES, "FLAC", bitrate = estBitrate(sizeHires)))
            if (sizeSpatial > 0L) add(MusicQualityOption(MusicQuality.SPATIAL, "FLAC", bitrate = estBitrate(sizeSpatial)))
            if (sizeVivid > 0L) add(MusicQualityOption(MusicQuality.VIVID, "FLAC", bitrate = estBitrate(sizeVivid)))
            if (sizeMaster > 0L) add(MusicQualityOption(MusicQuality.MASTER, "FLAC", bitrate = estBitrate(sizeMaster)))
        }
    }

    /** Resolve a QQ Music stream with the signed-in cookie and provider vkey endpoints. */
    suspend fun resolvePlayback(
        track: HyperSonaTrack,
        quality: MusicQuality = MusicQuality.STANDARD,
    ): ResolvedMusicSource? = withContext(Dispatchers.IO) {
        val cookie = loadCookie() ?: return@withContext null
        if (track.id.isBlank() || !hasLogin(cookie)) return@withContext null
        runCatching {
            val fields = cookie.qqCookies()
            val trackInfo = if (quality != MusicQuality.STANDARD || track.qqMediaMid.isNullOrBlank()) {
                runCatching { qqTrackInfo(cookie, track.id) }.getOrNull()
            } else null
            val file = trackInfo?.optJSONObject("file")
            val mediaMid = track.qqMediaMid?.trim()?.takeIf(String::isNotBlank)
                ?: file?.optString("media_mid")?.trim()?.takeIf(String::isNotBlank)
                ?: track.id
            val candidates = qqPlaybackFilenames(quality, track.id, mediaMid, file)
            val attempts = qqPlaybackAttempts(cookie, fields, track, candidates, quality)
            if (com.aritxonly.bdfun.BuildConfig.DEBUG) {
                com.aritxonly.bdfun.data.LogCollector.record(
                    "QQ_PLAYBACK",
                    "result=request_prepared quality=${quality.name} candidates=${candidates.size} attempts=${attempts.size} " +
                        "mediaMidPresent=${mediaMid.isNotBlank()} hasMusicKey=${fields.keys.any { it in QQ_MUSIC_KEY_NAMES }} " +
                        "hasSkey=${fields.containsKey("skey")} hasPSkey=${fields.containsKey("p_skey")} " +
                        "hasUin=${cookie.qqUser() != "0"} keyNames=${fields.keys.filter { it.contains("key") }.sorted()}",
                )
            }
            val full = qqTryAttempts(cookie, attempts, quality, candidates.size)
            if (full.source != null) return@runCatching full.source
            var lastSummary = full.lastSummary
            // Full-quality requests return an empty purl for VIP tracks without VIP permission.
            // QQ still hands out the official preview stream if the RS02 filename is requested
            // explicitly; without this fallback the track resolves to null and is skipped.
            if (track.isVip) {
                val previewInfo = trackInfo ?: runCatching { qqTrackInfo(cookie, track.id) }.getOrNull()
                val previewAttempts = qqPreviewPlaybackAttempts(cookie, fields, track, previewInfo)
                if (previewAttempts.isNotEmpty()) {
                    val preview = qqTryAttempts(cookie, previewAttempts, quality, candidates.size)
                    if (preview.source != null) return@runCatching preview.source
                    lastSummary = preview.lastSummary
                }
            }
            if (com.aritxonly.bdfun.BuildConfig.DEBUG) {
                com.aritxonly.bdfun.data.LogCollector.record(
                    "QQ_PLAYBACK",
                    "result=empty_purl quality=${quality.name} attempts=${attempts.size} candidates=${candidates.size} last=$lastSummary",
                )
            }
            null
        }.onFailure { error ->
            if (com.aritxonly.bdfun.BuildConfig.DEBUG) {
                com.aritxonly.bdfun.data.LogCollector.record(
                    "QQ_PLAYBACK", "result=request_error quality=${quality.name} type=${error.javaClass.simpleName}"
                )
            }
        }.getOrNull()
    }

    private fun qqTryAttempts(
        cookie: String,
        attempts: List<QqPlaybackAttempt>,
        requestedQuality: MusicQuality,
        candidateCount: Int,
    ): QqAttemptRun {
        var lastSummary = "none"
        for (attempt in attempts) {
            val answer = try {
                qqPlaybackAttempt(cookie, attempt)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                QqPlaybackAnswer(null, "result=request_error type=${error.javaClass.simpleName}")
            }
            lastSummary = answer.summary
            if (com.aritxonly.bdfun.BuildConfig.DEBUG) {
                com.aritxonly.bdfun.data.LogCollector.record("QQ_PLAYBACK", "attempt=${attempt.name} ${answer.summary}")
            }
            if (!answer.url.isNullOrBlank()) {
                val resolved = qqResolvedSource(answer.url, attempt, answer.isTrial)
                if (com.aritxonly.bdfun.BuildConfig.DEBUG) {
                    com.aritxonly.bdfun.data.LogCollector.record(
                        "QQ_PLAYBACK",
                        "result=url_available strategy=${attempt.name} requested=${requestedQuality.name} " +
                            "actual=${resolved.quality.name} codec=${resolved.codec} candidates=$candidateCount " +
                            "trial=${resolved.isTrial} purlName=${qqPurlName(answer.url).take(32)} " +
                            "scheme=${answer.url.substringBefore("://", "unknown")}",
                    )
                }
                return QqAttemptRun(resolved, lastSummary)
            }
        }
        return QqAttemptRun(null, lastSummary)
    }

    private fun qqPlaybackFilenames(
        quality: MusicQuality,
        songId: String,
        mediaMid: String,
        file: JSONObject?,
    ): List<String?> {
        fun hasSize(vararg keys: String): Boolean {
            if (file == null) return true
            val present = keys.any { file.has(it) }
            return !present || keys.any { file.optLong(it, 0L) > 0L }
        }
        fun hasNewSize(index: Int): Boolean {
            if (file == null || !file.has("size_new")) return true
            val sizes = file.optJSONArray("size_new") ?: return true
            return sizes.optLong(index, 0L) > 0L
        }
        // QQ expects prefix + songmid + media_mid; a single media_mid segment still gets a purl
        // but the CDN answers 403 when the stream is opened.
        fun full(prefix: String, extension: String): String =
            qqFullPlaybackFilename(prefix, songId, mediaMid, extension)
        return buildList {
            when (quality) {
                MusicQuality.MASTER -> {
                    if (hasNewSize(0)) add(full("AI00", ".flac"))
                    if (hasSize("size_hires")) add(full("RS01", ".flac"))
                    if (hasSize("size_flac")) add(full("F000", ".flac"))
                    if (hasSize("size_320mp3", "size_320")) add(full("M800", ".mp3"))
                    if (hasSize("size_192ogg")) add(full("O600", ".ogg"))
                    if (hasSize("size_128mp3", "size_128")) add(full("M500", ".mp3"))
                    add(null)
                }
                MusicQuality.VIVID -> {
                    if (hasNewSize(2)) add(full("Q001", ".flac"))
                    if (hasNewSize(1)) add(full("Q000", ".flac"))
                    if (hasSize("size_hires")) add(full("RS01", ".flac"))
                    if (hasSize("size_flac")) add(full("F000", ".flac"))
                    if (hasSize("size_320mp3", "size_320")) add(full("M800", ".mp3"))
                    if (hasSize("size_128mp3", "size_128")) add(full("M500", ".mp3"))
                    add(null)
                }
                MusicQuality.SPATIAL -> {
                    if (hasNewSize(1)) add(full("Q000", ".flac"))
                    if (hasSize("size_hires")) add(full("RS01", ".flac"))
                    if (hasSize("size_flac")) add(full("F000", ".flac"))
                    if (hasSize("size_320mp3", "size_320")) add(full("M800", ".mp3"))
                    if (hasSize("size_128mp3", "size_128")) add(full("M500", ".mp3"))
                    add(null)
                }
                MusicQuality.HIRES, MusicQuality.SURROUND, MusicQuality.DOLBY -> {
                    if (hasSize("size_hires")) add(full("RS01", ".flac"))
                    if (hasSize("size_flac")) add(full("F000", ".flac"))
                    if (hasSize("size_320mp3", "size_320")) add(full("M800", ".mp3"))
                    if (hasSize("size_192ogg")) add(full("O600", ".ogg"))
                    if (hasSize("size_128mp3", "size_128")) add(full("M500", ".mp3"))
                    add(null)
                }
                MusicQuality.LOSSLESS -> {
                    if (hasSize("size_flac")) add(full("F000", ".flac"))
                    if (hasSize("size_ape")) add(full("A000", ".ape"))
                    if (hasSize("size_320mp3", "size_320")) add(full("M800", ".mp3"))
                    if (hasSize("size_192ogg")) add(full("O600", ".ogg"))
                    if (hasSize("size_128mp3", "size_128")) add(full("M500", ".mp3"))
                    add(null)
                }
                MusicQuality.HIGH -> {
                    if (hasSize("size_320mp3", "size_320")) add(full("M800", ".mp3"))
                    if (hasSize("size_192ogg")) add(full("O600", ".ogg"))
                    if (hasSize("size_128mp3", "size_128")) add(full("M500", ".mp3"))
                    add(null)
                }
                MusicQuality.HIGHER -> {
                    if (hasSize("size_192ogg")) add(full("O600", ".ogg"))
                    if (hasSize("size_192aac")) add(full("C600", ".m4a"))
                    if (hasSize("size_128mp3", "size_128")) add(full("M500", ".mp3"))
                    add(null)
                }
                else -> {
                    if (hasSize("size_128mp3", "size_128")) add(full("M500", ".mp3"))
                    if (hasSize("size_96aac", "size_48aac")) add(full("C400", ".m4a"))
                    add(null)
                }
            }
        }.distinct()
    }

    private fun qqPlaybackAttempts(
        cookie: String,
        fields: Map<String, String>,
        track: HyperSonaTrack,
        candidates: List<String?>,
        quality: MusicQuality,
    ): List<QqPlaybackAttempt> {
        val user = cookie.qqUser()
        val keys = qqPlaybackKeys(fields)
        val attempts = mutableListOf<QqPlaybackAttempt>()
        // Android client identity with the signed-in music key is QQ's canonical vkey path.
        val androidComm = qqAndroidPlaybackComm(user, keys.first(), fields)
        candidates.forEachIndexed { index, filename ->
            if (filename == null) return@forEachIndexed
            val hint = qqStreamInfo(filename)?.first ?: quality
            attempts += QqPlaybackAttempt(
                name = "android_vkey_${quality.name.lowercase()}_$index",
                module = "music.vkey.GetVkey",
                method = "UrlGetVkey",
                param = qqPlaybackParam(user, track, filename),
                comm = androidComm,
                filenameHint = filename,
                qualityHint = hint,
            )
        }
        val referenceComm = JSONObject().apply {
            put("ct", 24)
            put("cv", 0)
            put("format", "json")
            put("uin", user)
            put("g_tk", cookie.qqToken())
            put("g_tk_new_20200303", cookie.qqToken(modern = true))
        }
        fun singleQualityAttempt(name: String, filename: String?): QqPlaybackAttempt {
            val hint = qqStreamInfo(filename.orEmpty())?.first ?: quality
            return QqPlaybackAttempt(
                name = name,
                module = "vkey.GetVkeyServer",
                method = "CgiGetVkey",
                param = JSONObject().apply {
                    put("guid", QQ_PLAYBACK_GUID)
                    put("songmid", JSONArray().put(track.id))
                    put("songtype", JSONArray().put(0))
                    put("uin", user)
                    put("loginflag", 1)
                    put("platform", "20")
                    if (filename != null) put("filename", JSONArray().put(filename))
                },
                comm = referenceComm,
                filenameHint = filename,
                qualityHint = hint,
            )
        }
        candidates.forEachIndexed { index, filename ->
            attempts += singleQualityAttempt("cgi_vkey_${quality.name.lowercase()}_$index", filename)
        }
        val singleMids = JSONArray().put(track.id)
        val singleTypes = JSONArray().put(0)
        attempts += QqPlaybackAttempt(
            "url_vkey_reference",
            "music.vkey.GetVkey",
            "UrlGetVkey",
            JSONObject().apply {
                put("uin", user)
                put("guid", QQ_PLAYBACK_GUID)
                put("songmid", singleMids)
                put("songtype", singleTypes)
                put("ctx", 0)
            },
            referenceComm,
            qualityHint = quality,
        )
        val nonNullCandidates = candidates.filterNotNull()
            .ifEmpty {
                listOf(
                    qqFullPlaybackFilename(
                        "M500",
                        track.id,
                        track.qqMediaMid?.takeIf(String::isNotBlank) ?: track.id,
                        ".mp3",
                    )
                )
            }
        val songMids = JSONArray().apply { nonNullCandidates.forEach { put(track.id) } }
        val songTypes = JSONArray().apply { nonNullCandidates.forEach { put(track.qqSongType) } }
        val filenames = JSONArray().apply { nonNullCandidates.forEach(::put) }
        keys.forEachIndexed { index, key ->
            val comm = qqWebKeyComm(user, key)
            attempts += QqPlaybackAttempt(
                "url_vkey_key${index + 1}",
                "music.vkey.GetVkey",
                "UrlGetVkey",
                JSONObject().apply {
                    put("uin", user)
                    put("filename", filenames)
                    put("guid", QQ_PLAYBACK_GUID)
                    put("songmid", songMids)
                    put("songtype", songTypes)
                    put("ctx", 0)
                },
                comm,
                qualityHint = quality,
            )
            attempts += QqPlaybackAttempt(
                "cgi_vkey_key${index + 1}",
                "vkey.GetVkeyServer",
                "CgiGetVkey",
                JSONObject().apply {
                    put("guid", QQ_PLAYBACK_GUID)
                    put("songmid", songMids)
                    put("songtype", songTypes)
                    put("uin", user)
                    put("loginflag", 1)
                    put("platform", "20")
                    put("filename", filenames)
                },
                comm,
                qualityHint = quality,
            )
        }
        return attempts
    }

    /**
     * QQ grants the official preview stream (RS02 + 14-char media_mid) to accounts without VIP.
     * Only ask for it when the song detail does not explicitly say size_try=0, because such a
     * filename returns a URL that the CDN answers with 404.
     */
    private fun qqPreviewPlaybackAttempts(
        cookie: String,
        fields: Map<String, String>,
        track: HyperSonaTrack,
        trackInfo: JSONObject?,
    ): List<QqPlaybackAttempt> {
        val file = trackInfo?.optJSONObject("file")
        if (file != null && file.has("size_try") && file.optLong("size_try", 1L) <= 0L) return emptyList()
        val mediaId = validQqMediaId(track.qqMediaMid) ?: validQqMediaId(file?.optString("media_mid"))
            ?: return emptyList()
        val filename = qqPreviewPlaybackFilename(mediaId) ?: return emptyList()
        val user = cookie.qqUser()
        val keys = qqPlaybackKeys(fields)
        val attempts = mutableListOf<QqPlaybackAttempt>()
        attempts += QqPlaybackAttempt(
            name = "preview_rs02_android",
            module = "music.vkey.GetVkey",
            method = "UrlGetVkey",
            param = qqPlaybackParam(user, track, filename),
            comm = qqAndroidPlaybackComm(user, keys.first(), fields),
            filenameHint = filename,
            qualityHint = MusicQuality.STANDARD,
            preview = true,
        )
        keys.forEachIndexed { index, key ->
            attempts += QqPlaybackAttempt(
                name = "preview_rs02_key${index + 1}",
                module = "music.vkey.GetVkey",
                method = "UrlGetVkey",
                param = qqPlaybackParam(user, track, filename),
                comm = qqWebKeyComm(user, key),
                filenameHint = filename,
                qualityHint = MusicQuality.STANDARD,
                preview = true,
            )
        }
        return attempts
    }

    private fun qqPlaybackParam(user: String, track: HyperSonaTrack, filename: String): JSONObject =
        JSONObject().apply {
            put("filename", JSONArray().put(filename))
            put("guid", QQ_PLAYBACK_GUID)
            put("songmid", JSONArray().put(track.id))
            put("songtype", JSONArray().put(track.qqSongType))
            put("uin", user)
            put("ctx", 0)
        }

    private fun qqPlaybackKeys(fields: Map<String, String>): List<String> =
        (QQ_MUSIC_KEY_NAMES + listOf("p_skey", "skey", "p_lskey", "lskey"))
            .mapNotNull { fields[it]?.takeIf(String::isNotBlank) }
            .distinct()
            .take(2)
            .ifEmpty { listOf("") }

    private fun qqAndroidPlaybackComm(
        user: String,
        key: String,
        fields: Map<String, String>,
    ): JSONObject = JSONObject().apply {
        put("ct", 11)
        put("cv", 14090008)
        put("v", 14090008)
        put("chid", "10003505")
        put("tmeAppID", "qqmusic")
        put("qq", user)
        put("authst", key)
        put("tmeLoginType", qqLoginType(fields))
        put("format", "json")
    }

    private fun qqWebKeyComm(user: String, key: String): JSONObject {
        val token = qqTokenHash(key)
        return JSONObject().apply {
            put("uin", user)
            put("authst", key)
            put("format", "json")
            put("ct", 24)
            put("cv", 4747474)
            put("platform", "yqq.json")
            put("g_tk", token)
            put("g_tk_new_20200303", token)
            put("inCharset", "utf-8")
            put("outCharset", "utf-8")
            put("notice", 0)
            put("needNewCode", 1)
        }
    }

    private fun qqResolvedSource(url: String, attempt: QqPlaybackAttempt, isTrial: Boolean = false): ResolvedMusicSource {
        val purlName = qqPurlName(url)
        val detected = qqStreamInfo(purlName) ?: attempt.filenameHint?.let(::qqStreamInfo)
        val quality = detected?.first ?: attempt.qualityHint ?: MusicQuality.STANDARD
        val codec = detected?.second?.takeIf(String::isNotBlank)
            ?: qqCodecFromName(purlName.ifBlank { attempt.filenameHint.orEmpty() })
        val bitrate = detected?.third ?: 0
        val trial = isTrial || attempt.preview || qqPlaybackFileNameIsTrial(purlName)
        return ResolvedMusicSource(url, quality, codec, bitrate, isTrial = trial)
    }

    private fun qqCodecFromName(name: String): String = when (name.substringAfterLast('.', "").uppercase()) {
        "FLAC" -> "FLAC"
        "MP3" -> "MP3"
        "M4A", "AAC" -> "AAC"
        "OGG" -> "OGG"
        "APE" -> "APE"
        else -> ""
    }

    private fun qqStreamInfo(nameOrFilename: String): Triple<MusicQuality, String, Int>? {
        val upper = nameOrFilename.trim().uppercase()
        if (upper.isEmpty()) return null
        return when {
            upper.startsWith("AI00") -> Triple(MusicQuality.MASTER, "FLAC", 0)
            upper.startsWith("RS01") -> Triple(MusicQuality.HIRES, "FLAC", 0)
            upper.startsWith("RS02") -> Triple(MusicQuality.STANDARD, "MP3", 128_000)
            upper.startsWith("Q000") -> Triple(MusicQuality.SPATIAL, "FLAC", 0)
            upper.startsWith("Q001") || upper.startsWith("Q003") -> Triple(MusicQuality.VIVID, "FLAC", 0)
            upper.startsWith("F000") -> Triple(MusicQuality.LOSSLESS, "FLAC", 0)
            upper.startsWith("A000") -> Triple(MusicQuality.LOSSLESS, "APE", 0)
            upper.startsWith("M800") -> Triple(MusicQuality.HIGH, "MP3", 320_000)
            upper.startsWith("O600") -> Triple(MusicQuality.HIGHER, "OGG", 192_000)
            upper.startsWith("C600") -> Triple(MusicQuality.HIGHER, "AAC", 192_000)
            upper.startsWith("M500") -> Triple(MusicQuality.STANDARD, "MP3", 128_000)
            upper.startsWith("C400") -> Triple(MusicQuality.STANDARD, "AAC", 96_000)
            upper.startsWith("C200") -> Triple(MusicQuality.STANDARD, "AAC", 48_000)
            else -> null
        }
    }

    private fun qqPlaybackAttempt(cookie: String, attempt: QqPlaybackAttempt): QqPlaybackAnswer {
        val envelope = JSONObject().apply {
            put("comm", attempt.comm)
            put("req_0", JSONObject().apply {
                put("module", attempt.module)
                put("method", attempt.method)
                put("param", attempt.param)
            })
        }
        val root = JSONObject(request("https://u.y.qq.com/cgi-bin/musicu.fcg", cookie, envelope.toString()))
        val parsed = parseQqPlaybackEnvelope(root, previewRequested = attempt.preview)
        return QqPlaybackAnswer(parsed.url, parsed.summary, parsed.isTrial)
    }

    /** Add/remove a QQ song from the account's built-in "我喜欢" directory. */
    suspend fun setTrackLiked(songId: String, catalogType: Int, liked: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            val action = if (liked) "add" else "del"
            val numericId = songId.trim().toLongOrNull()?.takeIf { it > 0 }
            if (numericId == null) {
                logFavorite(
                    "provider=QQ action=$action result=invalid_song_id " +
                        "songIdPresent=${songId.isNotBlank()} songIdLength=${songId.trim().length}",
                )
                return@withContext false
            }
            val cookie = loadCookie()
            if (cookie == null || !hasLogin(cookie)) {
                logFavorite("provider=QQ action=$action songId=$numericId result=not_logged_in")
                return@withContext false
            }
            val writeType = qqSonglistWriteType(catalogType)
            try {
                val payload = JSONObject().apply {
                    // dirId=201 rejects the PC/web envelope with business code 80105;
                    // QQ's "我喜欢" write only accepts the Android client context.
                    put("comm", qqAndroidWriteComm(cookie))
                    put("req_0", JSONObject().apply {
                        put("module", "music.musicasset.PlaylistDetailWrite")
                        put("method", if (liked) "AddSonglist" else "DelSonglist")
                        put("param", JSONObject().apply {
                            put("dirId", 201)
                            put("tid", 0)
                            put("bFmtUtf8", true)
                            put("v_songInfo", JSONArray().put(JSONObject().apply {
                                put("songId", numericId)
                                put("songType", writeType)
                            }))
                        })
                    })
                }
                val root = JSONObject(request("https://u.y.qq.com/cgi-bin/musicu.fcg", cookie, payload.toString()))
                val rootCode = root.optInt("code", 0)
                val response = root.optJSONObject("req_0")
                val responseCode = response?.optInt("code", -1) ?: -1
                val data = response?.optJSONObject("data")
                val retCode = data?.optInt("retCode", -1) ?: -1
                val success = rootCode == 0 && responseCode == 0 && retCode == 0
                logFavorite(
                    "provider=QQ action=$action songId=$numericId catalogType=$catalogType " +
                        "writeType=$writeType rootCode=$rootCode responseCode=$responseCode " +
                        "retCode=$retCode loginTypePresent=" +
                        "${cookie.qqCookies().let { it["login_type"] ?: it["tmelogintype"] } != null} " +
                        "success=$success",
                )
                success
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                logFavorite(
                    "provider=QQ action=$action songId=$numericId catalogType=$catalogType " +
                        "writeType=$writeType result=error type=${error.javaClass.simpleName}",
                )
                false
            }
        }

    /** Add a song into a QQ online playlist. Only the built-in "我喜欢" list is verified writable. */
    suspend fun addTrackToPlaylist(
        playlist: PlatformPlaylistSummary,
        track: HyperSonaTrack,
    ): AddTrackToPlaylistResult = withContext(Dispatchers.IO) {
        val cookie = loadCookie() ?: return@withContext AddTrackToPlaylistResult.NotConnected
        if (!hasLogin(cookie)) return@withContext AddTrackToPlaylistResult.NotConnected
        val likedPlaylist = playlist.category == PlatformPlaylistCategory.LIKED ||
            playlist.id.trim() == "201"
        if (!likedPlaylist) {
            return@withContext AddTrackToPlaylistResult.Failed("QQ 音乐暂不支持向该歌单收藏歌曲，请先选择「我喜欢」")
        }
        val rawSongId = track.playbackId?.takeIf(String::isNotBlank) ?: track.id
        val numericId = rawSongId.trim().toLongOrNull()?.takeIf { it > 0 }
            ?: return@withContext AddTrackToPlaylistResult.Failed("歌曲 ID 无效，无法收藏")
        val writeType = qqSonglistWriteType(track.qqCatalogType)
        try {
            val payload = JSONObject().apply {
                put("comm", qqAndroidWriteComm(cookie))
                put("req_0", JSONObject().apply {
                    put("module", "music.musicasset.PlaylistDetailWrite")
                    put("method", "AddSonglist")
                    put("param", JSONObject().apply {
                        put("dirId", 201)
                        put("tid", 0)
                        put("bFmtUtf8", true)
                        put("v_songInfo", JSONArray().put(JSONObject().apply {
                            put("songId", numericId)
                            put("songType", writeType)
                        }))
                    })
                })
            }
            val root = JSONObject(request("https://u.y.qq.com/cgi-bin/musicu.fcg", cookie, payload.toString()))
            val rootCode = root.optInt("code", 0)
            val response = root.optJSONObject("req_0")
            val responseCode = response?.optInt("code", -1) ?: -1
            val data = response?.optJSONObject("data")
            val retCode = data?.optInt("retCode", -1) ?: -1
            logFavorite(
                "provider=QQ action=add_playlist songId=$numericId dirId=201 writeType=$writeType " +
                    "rootCode=$rootCode responseCode=$responseCode retCode=$retCode",
            )
            if (rootCode == 0 && responseCode == 0 && retCode == 0) {
                AddTrackToPlaylistResult.Success
            } else {
                AddTrackToPlaylistResult.Failed("QQ 音乐收藏失败，请稍后重试")
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: QqCredentialRejected) {
            AddTrackToPlaylistResult.Failed("QQ 音乐登录凭证已失效，请重新登录")
        } catch (_: QqProfileProtocolError) {
            AddTrackToPlaylistResult.Failed("QQ 音乐返回了无法识别的数据")
        } catch (_: IOException) {
            AddTrackToPlaylistResult.Failed("QQ 音乐网络请求失败，请检查网络后重试")
        } catch (_: Exception) {
            AddTrackToPlaylistResult.Failed("暂时无法收藏到 QQ 音乐歌单，请稍后重试")
        }
    }

    /** Remove a song from the QQ built-in "我喜欢" playlist. */
    suspend fun removeTrackFromPlaylist(
        playlist: PlatformPlaylistSummary,
        track: HyperSonaTrack,
    ): AddTrackToPlaylistResult = withContext(Dispatchers.IO) {
        val cookie = loadCookie() ?: return@withContext AddTrackToPlaylistResult.NotConnected
        if (!hasLogin(cookie)) return@withContext AddTrackToPlaylistResult.NotConnected
        val likedPlaylist = playlist.category == PlatformPlaylistCategory.LIKED ||
            playlist.id.trim() == "201"
        if (!likedPlaylist) {
            return@withContext AddTrackToPlaylistResult.Failed("QQ 音乐暂不支持从该歌单删除歌曲，目前仅支持「我喜欢」")
        }
        val rawSongId = track.playbackId?.takeIf(String::isNotBlank) ?: track.id
        val numericId = rawSongId.trim().toLongOrNull()?.takeIf { it > 0 }
            ?: return@withContext AddTrackToPlaylistResult.Failed("歌曲 ID 无效，无法删除")
        val writeType = qqSonglistWriteType(track.qqCatalogType)
        try {
            val payload = JSONObject().apply {
                put("comm", qqAndroidWriteComm(cookie))
                put("req_0", JSONObject().apply {
                    put("module", "music.musicasset.PlaylistDetailWrite")
                    put("method", "DelSonglist")
                    put("param", JSONObject().apply {
                        put("dirId", 201)
                        put("tid", 0)
                        put("bFmtUtf8", true)
                        put("v_songInfo", JSONArray().put(JSONObject().apply {
                            put("songId", numericId)
                            put("songType", writeType)
                        }))
                    })
                })
            }
            val root = JSONObject(request("https://u.y.qq.com/cgi-bin/musicu.fcg", cookie, payload.toString()))
            val rootCode = root.optInt("code", 0)
            val response = root.optJSONObject("req_0")
            val responseCode = response?.optInt("code", -1) ?: -1
            val data = response?.optJSONObject("data")
            val retCode = data?.optInt("retCode", -1) ?: -1
            logFavorite(
                "provider=QQ action=del_playlist songId=$numericId dirId=201 writeType=$writeType " +
                    "rootCode=$rootCode responseCode=$responseCode retCode=$retCode",
            )
            if (rootCode == 0 && responseCode == 0 && retCode == 0) {
                AddTrackToPlaylistResult.Success
            } else {
                AddTrackToPlaylistResult.Failed("QQ 音乐删除失败，请稍后重试")
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: QqCredentialRejected) {
            AddTrackToPlaylistResult.Failed("QQ 音乐登录凭证已失效，请重新登录")
        } catch (_: QqProfileProtocolError) {
            AddTrackToPlaylistResult.Failed("QQ 音乐返回了无法识别的数据")
        } catch (_: IOException) {
            AddTrackToPlaylistResult.Failed("QQ 音乐网络请求失败，请检查网络后重试")
        } catch (_: Exception) {
            AddTrackToPlaylistResult.Failed("暂时无法从 QQ 音乐歌单删除歌曲，请稍后重试")
        }
    }

    /** Routes each shortcut to the QQ endpoint that actually owns that kind of content. */
    suspend fun homePlaylist(kind: DynamicPlaylistKind): DynamicPlaylistResult = withContext(Dispatchers.IO) {
        val cookie = loadCookie() ?: return@withContext DynamicPlaylistResult.NotConnected
        if (!hasLogin(cookie)) return@withContext DynamicPlaylistResult.NotConnected
        try {
            when (kind) {
                DynamicPlaylistKind.DAILY_RECOMMENDATION -> dailyRecommendations(cookie)
                DynamicPlaylistKind.RADAR_RECOMMENDATION -> radarRecommendations(cookie)
                DynamicPlaylistKind.RANKING -> ranking(cookie)
                DynamicPlaylistKind.LIKED_SONGS -> likedSongs(cookie)
                DynamicPlaylistKind.HEART_RADIO -> DynamicPlaylistResult.NotImplemented
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: QqCredentialRejected) {
            DynamicPlaylistResult.Failed("QQ 音乐登录凭证已失效，请重新登录")
        } catch (_: QqProfileProtocolError) {
            DynamicPlaylistResult.Failed("QQ 音乐返回了无法识别的歌单数据")
        } catch (_: IOException) {
            DynamicPlaylistResult.Failed("QQ 音乐网络请求失败，请检查网络后重试")
        } catch (_: Exception) {
            DynamicPlaylistResult.Failed("暂时无法读取 QQ 音乐歌单，请稍后重试")
        }
    }

    /** All QQ playlists: profile likes, user-created directories and collected/saved lists. */
    suspend fun allPlaylists(): PlatformPlaylistsResult = withContext(Dispatchers.IO) {
        val cookie = loadCookie() ?: return@withContext PlatformPlaylistsResult.NotConnected
        if (!hasLogin(cookie)) return@withContext PlatformPlaylistsResult.NotConnected
        try {
            val result = mutableListOf<PlatformPlaylistSummary>()
            var availableSources = 0
            try {
                val rows = profile(cookie, includePlaylists = true).optJSONArray("mymusic").jsonObjects()
                availableSources++
                rows.forEach { row -> row.toPlatformPlaylist(PlatformPlaylistCategory.LIKED)?.let(result::add) }
            } catch (e: QqCredentialRejected) {
                throw e
            } catch (_: Exception) {
            }
            try {
                val rows = userPlaylists(cookie)
                availableSources++
                rows.forEach { row -> row.toPlatformPlaylist(PlatformPlaylistCategory.CREATED)?.let(result::add) }
            } catch (e: QqCredentialRejected) {
                throw e
            } catch (_: Exception) {
            }
            try {
                val rows = savedPlaylists(cookie)
                availableSources++
                rows.forEach { row -> row.toPlatformPlaylist(PlatformPlaylistCategory.COLLECTED)?.let(result::add) }
            } catch (e: QqCredentialRejected) {
                throw e
            } catch (_: Exception) {
            }
            if (availableSources == 0) throw QqProfileProtocolError()
            PlatformPlaylistsResult.Available(result.distinctBy { it.id })
        } catch (e: CancellationException) {
            throw e
        } catch (_: QqCredentialRejected) {
            PlatformPlaylistsResult.Failed("QQ 音乐登录凭证已失效，请重新登录")
        } catch (_: QqProfileProtocolError) {
            PlatformPlaylistsResult.Failed("QQ 音乐返回了无法识别的歌单数据")
        } catch (_: IOException) {
            PlatformPlaylistsResult.Failed("QQ 音乐网络请求失败，请检查网络后重试")
        } catch (_: Exception) {
            PlatformPlaylistsResult.Failed("暂时无法读取 QQ 音乐歌单，请稍后重试")
        }
    }

    suspend fun playlistTracks(playlistId: String, title: String): DynamicPlaylistResult = withContext(Dispatchers.IO) {
        val cookie = loadCookie() ?: return@withContext DynamicPlaylistResult.NotConnected
        if (!hasLogin(cookie)) return@withContext DynamicPlaylistResult.NotConnected
        val id = playlistId.trim()
        if (id.isBlank()) return@withContext DynamicPlaylistResult.Failed("歌单 ID 无效")
        try {
            val tracks = allPlaylistTracks(cookie, id, 0)
            DynamicPlaylistResult.Available(
                DynamicPlaylist(
                    id = "qq:playlist:$id",
                    title = title.ifBlank { "歌单" },
                    tracks = tracks,
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: QqCredentialRejected) {
            DynamicPlaylistResult.Failed("QQ 音乐登录凭证已失效，请重新登录")
        } catch (_: QqProfileProtocolError) {
            DynamicPlaylistResult.Failed("QQ 音乐返回了无法识别的歌单数据")
        } catch (_: IOException) {
            DynamicPlaylistResult.Failed("QQ 音乐网络请求失败，请检查网络后重试")
        } catch (_: Exception) {
            DynamicPlaylistResult.Failed("暂时无法读取 QQ 音乐歌单，请稍后重试")
        }
    }

    private fun savedPlaylists(cookie: String): List<JSONObject> {
        val out = mutableListOf<JSONObject>()
        val seen = mutableSetOf<String>()
        var start = 0
        while (start < 300) {
            val rows = web("fav/fcgi-bin/fcg_get_profile_order_asset.fcg", mapOf(
                "ct" to "24",
                "cv" to "4747474",
                "cid" to "205360956",
                "userid" to cookie.qqUser(),
                "reqtype" to "3",
                "sin" to start.toString(),
                "ein" to "50",
            ), cookie).optJSONObject("data")?.optJSONArray("cdlist").jsonObjects()
            if (rows.isEmpty()) break
            var added = 0
            rows.forEach { row ->
                val key = playlistId(row) ?: row.toString()
                if (seen.add(key)) {
                    out += row
                    added++
                }
            }
            if (rows.size < 50 || added == 0) break
            start += 50
        }
        return out
    }

    private fun JSONObject.toPlatformPlaylist(category: PlatformPlaylistCategory): PlatformPlaylistSummary? {
        val id = playlistId(this)
            ?: if (category == PlatformPlaylistCategory.LIKED) "201" else return null
        val title = listOf("dissname", "diss_name", "title", "name")
            .firstNotNullOfOrNull { key -> optString(key).trim().takeIf(String::isNotBlank) }
            ?: if (category == PlatformPlaylistCategory.LIKED) "我喜欢" else "未命名歌单"
        val cover = listOf("diss_cover", "imgurl", "logo", "picurl", "cover")
            .firstNotNullOfOrNull { key -> optString(key).trim().takeIf(String::isNotBlank) }
            ?.let { url ->
                when {
                    url.startsWith("//") -> "https:$url"
                    url.startsWith("http://") -> "https://${url.removePrefix("http://")}"
                    else -> url
                }
            }
        return PlatformPlaylistSummary(
            id = id,
            title = title,
            coverUrl = cover,
            trackCount = playlistCount(this),
            category = category,
        )
    }

    private fun dailyRecommendations(cookie: String): DynamicPlaylistResult {
        // Current QQ clients expose personalized recommendations through the feed
        // RPC. Resolve its private playlist card first; older HTML/new-song routes
        // below remain fallbacks for accounts without that card.
        val feed = runCatching {
            rpc(cookie, "music.recommend.RecommendFeed", "get_recommend_feed")
        }.getOrNull()
        val feedPlaylist = feed?.findQqDailyPlaylistId()
        if (feedPlaylist != null) {
            val tracks = runCatching { allPlaylistTracks(cookie, feedPlaylist, 0) }.getOrDefault(emptyList())
            if (tracks.isNotEmpty()) return DynamicPlaylistResult.Available(
                DynamicPlaylist("qq:daily:$feedPlaylist", "每日推荐", tracks)
            )
        }
        val html = try {
            request("https://c.y.qq.com/node/musicmac/v6/index.html", cookie)
        } catch (e: QqCredentialRejected) {
            throw e
        } catch (_: Exception) {
            ""
        }
        val section = html.substringAfter("mod_for_u", "").substringBefore("</ul>")
        val item = Regex("<li\\b[^>]*>.*?</li>", RegexOption.DOT_MATCHES_ALL)
            .findAll(section)
            .firstOrNull { it.value.contains(Regex("今日私享|每日推荐|每日30首|Daily\\s*30", RegexOption.IGNORE_CASE)) }
        val playlistId = item?.value?.let { Regex("""data-rid\s*=\s*[\"'](\d+)[\"']""").find(it)?.groupValues?.get(1) }
        if (!playlistId.isNullOrBlank()) {
            val tracks = allPlaylistTracks(cookie, playlistId, 0)
            if (tracks.isNotEmpty()) return DynamicPlaylistResult.Available(
                DynamicPlaylist("qq:daily:$playlistId", "每日推荐", tracks)
            )
        }

        // HyperSona falls back to new songs when QQ no longer exposes the personalized list.
        val response = rpc(cookie, "newsong.NewSongServer", "get_new_song_info", mapOf("type" to 5))
        val tracks = response.optJSONArray("songlist").trackRows() + response.optJSONArray("list").trackRows()
        return if (tracks.isNotEmpty()) DynamicPlaylistResult.Available(
            DynamicPlaylist("qq:new-songs", "QQ 音乐新歌（每日推荐暂不可用）", tracks.take(30).distinctBy { it.id })
        ) else DynamicPlaylistResult.Failed("QQ 音乐暂未返回每日推荐歌曲")
    }

    private fun radarRecommendations(cookie: String): DynamicPlaylistResult {
        val response = rpc(cookie, "music.recommend.TrackRelationServer", "GetRadarSong", mapOf(
            "Page" to 0, "ReqType" to 0, "FavSongs" to JSONArray(), "EntranceSongs" to JSONArray(),
        ))
        val tracks = response.optJSONArray("VecSongs").trackRows()
        return if (tracks.isEmpty()) DynamicPlaylistResult.Failed("QQ 音乐暂未返回雷达推荐歌曲")
        else DynamicPlaylistResult.Available(DynamicPlaylist("qq:radar", "雷达推荐", tracks))
    }

    private fun ranking(cookie: String): DynamicPlaylistResult {
        val response = rpc(cookie, "musicToplist.ToplistInfoServer", "GetAll")
        val charts = mutableListOf<QqChart>()
        response.optJSONArray("group").jsonObjects().forEach { group ->
            group.optJSONArray("toplist").jsonObjects().forEach { row ->
                val id = row.optString("topId").ifBlank { row.optString("value") }
                val period = row.optString("period")
                val title = row.optString("title").ifBlank { row.optString("label") }
                if (id.isNotBlank() && period.isNotBlank() && title.isNotBlank()) {
                    charts += QqChart(id, period, title, row.optInt("totalNum"))
                }
            }
        }
        val chart = charts.firstOrNull { it.title.contains("热歌榜") } ?: charts.firstOrNull()
            ?: return DynamicPlaylistResult.Failed("QQ 音乐暂未返回可用排行榜")
        val detail = rpc(cookie, "musicToplist.ToplistInfoServer", "GetDetail", mapOf(
            "topId" to (chart.id.toLongOrNull() ?: throw QqProfileProtocolError()),
            "period" to chart.period, "offset" to 0, "num" to 100,
        ))
        val tracks = (detail.optJSONArray("songInfoList") ?: detail.optJSONArray("list")).trackRows()
        return if (tracks.isEmpty()) DynamicPlaylistResult.Failed("QQ 音乐排行榜暂时没有可显示的歌曲")
        else DynamicPlaylistResult.Available(DynamicPlaylist("qq:chart:${chart.id}:${chart.period}", chart.title, tracks))
    }

    private fun likedSongs(cookie: String): DynamicPlaylistResult {
        val candidates = mutableListOf<JSONObject>()
        var anySourceAvailable = false
        try {
            candidates += profile(cookie, includePlaylists = true).optJSONArray("mymusic").jsonObjects()
            anySourceAvailable = true
        } catch (e: QqCredentialRejected) {
            throw e
        } catch (_: Exception) {
            // Other QQ playlist endpoints may still expose the built-in liked directory.
        }
        try {
            candidates += userPlaylists(cookie)
            anySourceAvailable = true
        } catch (e: QqCredentialRejected) {
            throw e
        } catch (_: Exception) {
            // Continue with the profile-order asset endpoint below.
        }
        val saved = try {
            web("fav/fcgi-bin/fcg_get_profile_order_asset.fcg", mapOf(
                "ct" to "24", "cv" to "4747474", "cid" to "205360956", "userid" to cookie.qqUser(),
                "reqtype" to "3", "sin" to "0", "ein" to "50",
            ), cookie).optJSONObject("data")?.optJSONArray("cdlist").jsonObjects()
                .also { anySourceAvailable = true }
        } catch (e: QqCredentialRejected) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        candidates += saved
        if (!anySourceAvailable) throw QqProfileProtocolError()
        val liked = candidates.firstOrNull(::isLikedPlaylist)
            ?: return DynamicPlaylistResult.Failed("QQ 音乐账号中未找到我喜欢的音乐歌单")
        val id = playlistId(liked)
            ?: return DynamicPlaylistResult.Failed("QQ 音乐我喜欢歌单缺少有效 ID")
        val title = liked.optString("dissname").ifBlank { liked.optString("title") }.ifBlank { "我喜欢" }
        val tracks = allPlaylistTracks(cookie, id, playlistCount(liked))
        return if (tracks.isEmpty()) DynamicPlaylistResult.Failed("QQ 音乐我喜欢歌单当前为空")
        else DynamicPlaylistResult.Available(DynamicPlaylist("qq:liked:$id", title, tracks))
    }

    private fun userPlaylists(cookie: String): List<JSONObject> {
        val userId = cookie.qqUser()
        val now = System.currentTimeMillis()
        userPlaylistCache?.takeIf { it.userId == userId && now - it.loadedAtMs < 30_000 }
            ?.let { return it.rows }
        val uin = cookie.qqUser()
        val root = web("rsc/fcgi-bin/fcg_user_created_diss", mapOf(
            "hostuin" to uin,
            "sin" to "0",
            "size" to "100",
            "categoryId" to "10000000",
            "sortId" to "5",
        ), cookie)
        val data = root.optJSONObject("data") ?: throw QqProfileProtocolError()
        val rows = data.optJSONArray("disslist") ?: data.optJSONArray("list") ?: throw QqProfileProtocolError()
        val result = rows.jsonObjects()
        userPlaylistCache = UserPlaylistCache(userId, now, result)
        return result
    }

    private fun allPlaylistTracks(cookie: String, playlistId: String, declaredCount: Int): List<HyperSonaTrack> {
        val tracks = mutableListOf<HyperSonaTrack>()
        val target = declaredCount.takeIf { it > 0 } ?: Int.MAX_VALUE
        var offset = 0
        while (offset < target && offset < 10_000) {
            val rows = playlistTracksPage(cookie, playlistId, offset, minOf(100, target - offset))
            tracks += rows.trackRows()
            if (rows.length() < 100) break
            offset += rows.length()
        }
        return tracks.distinctBy { it.id }
    }

    private fun playlistTracksPage(cookie: String, playlistId: String, offset: Int, size: Int): JSONArray {
        val numericId = playlistId.toLongOrNull() ?: throw QqProfileProtocolError()
        val primary = try {
            rpc(cookie, "music.srfDissInfo.aiDissInfo", "uniform_get_Dissinfo", mapOf(
                "disstid" to numericId, "login_uin" to cookie.qqUser().toLong(), "tag" to 1,
                "userinfo" to 1, "song_begin" to offset, "song_num" to size,
            )).optJSONArray("songlist")?.takeIf { it.length() > 0 }
        } catch (e: QqCredentialRejected) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (primary != null) return primary

        val root = web("qzone/fcg-bin/fcg_ucc_getcdinfo_byids_cp.fcg", mapOf(
            "type" to "1", "json" to "1", "utf8" to "1", "new_format" to "1",
            "disstid" to playlistId, "song_begin" to "$offset", "song_num" to "$size",
        ), cookie)
        val data = root.optJSONArray("cdlist")?.optJSONObject(0)
            ?: root.optJSONObject("data")
            ?: throw QqProfileProtocolError()
        return data.optJSONArray("songlist") ?: throw QqProfileProtocolError()
    }

    private fun qqComm(cookie: String): JSONObject {
        val token = cookie.qqToken()
        val fields = cookie.qqCookies()
        val authst = listOf("qm_keyst", "qqmusic_key", "musickey", "p_skey", "skey")
            .firstNotNullOfOrNull(fields::get).orEmpty()
        return JSONObject().apply {
            put("ct", 24); put("cv", 4747474); put("format", "json")
            put("uin", cookie.qqUser()); put("g_tk", token); put("g_tk_new_20200303", cookie.qqToken(modern = true))
            put("authst", authst); put("platform", "20")
        }
    }

    private fun qqAndroidWriteComm(cookie: String): JSONObject {
        val fields = cookie.qqCookies()
        val authst = listOf("qm_keyst", "qqmusic_key", "musickey", "p_skey", "skey")
            .firstNotNullOfOrNull(fields::get).orEmpty()
        val loginType = (fields["login_type"] ?: fields["tmelogintype"])
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
        return JSONObject().apply {
            put("ct", "11")
            put("cv", "14090008")
            put("v", "14090008")
            put("chid", "10003505")
            put("qq", cookie.qqUser())
            put("authst", authst)
            put("tmeAppID", "qqmusic")
            loginType?.let { put("tmeLoginType", it) }
            put("format", "json")
        }
    }

    private fun rpc(
        cookie: String?,
        module: String,
        method: String,
        parameters: Map<String, Any> = emptyMap(),
    ): JSONObject {
        val payload = JSONObject().apply {
            put("comm", if (cookie != null) qqComm(cookie) else qqPublicComm())
            put("req_0", JSONObject().apply {
                put("module", module); put("method", method); put("param", JSONObject(parameters))
            })
        }
        val root = checked(JSONObject(request("https://u.y.qq.com/cgi-bin/musicu.fcg", cookie.orEmpty(), payload.toString())))
        val result = root.optJSONObject("req_0") ?: throw QqProfileProtocolError()
        checked(result)
        return result.optJSONObject("data") ?: throw QqProfileProtocolError()
    }

    private fun qqPublicComm(): JSONObject = JSONObject().apply {
        put("ct", 24); put("cv", 4747474); put("format", "json"); put("uin", "0")
    }

    /** QQ singer detail and hot songs work both signed in and anonymously. */
    suspend fun artistPage(artistMid: String, fallbackName: String): HyperSonaArtistResult = withContext(Dispatchers.IO) {
        val mid = artistMid.trim()
        if (mid.isBlank()) return@withContext HyperSonaArtistResult.Failed("缺少歌手信息")
        val cookie = loadCookie()?.takeIf { hasLogin(it) }
        try {
            val detail = rpc(
                cookie,
                "music.musichallSinger.SingerInfoInter",
                "GetSingerDetail",
                mapOf(
                    "singer_mids" to JSONArray().put(mid),
                    "pic" to 1,
                    "group_singer" to 1,
                    "wiki_singer" to 1,
                    "ex_singer" to 1,
                ),
            )
            val singer = detail.optJSONArray("singer_list")?.optJSONObject(0)
            val basic = singer?.optJSONObject("basic_info")
            val ex = singer?.optJSONObject("ex_info")
            val pic = singer?.optJSONObject("pic")
            val songsData = rpc(
                cookie,
                "music.musichallSong.SongListInter",
                "GetSingerSongList",
                mapOf("singerMid" to mid, "order" to 1, "number" to 50, "begin" to 0),
            )
            val songs = songsData.optJSONArray("songList")
                .jsonObjects()
                .mapNotNull { it.toHyperSonaTrack() }
                .map { if (it.artistId.isNullOrBlank()) it.copy(artistId = mid) else it }
            val avatar = sequenceOf(
                pic?.optString("big_black"),
                pic?.optString("big_white"),
                pic?.optString("pic"),
            ).mapNotNull { it?.trim()?.takeIf(String::isNotBlank) }
                .map { if (it.startsWith("//")) "https:$it" else it.replaceFirst("http://", "https://") }
                .firstOrNull()
            val name = basic?.optString("name")?.trim()?.takeIf(String::isNotBlank)
                ?: fallbackName.trim().takeIf(String::isNotBlank) ?: "歌手"
            val total = songsData.optInt("totalNum").takeIf { it > 0 } ?: songs.size
            val profile = HyperSonaArtist(
                id = mid,
                name = name,
                provider = HyperSonaProvider.QQ,
                avatarUrl = avatar,
                alias = ex?.optString("foreign_name")?.trim()?.takeIf(String::isNotBlank),
                description = ex?.optString("desc")?.trim()?.takeIf(String::isNotBlank),
                songCount = total,
            )
            HyperSonaArtistResult.Success(HyperSonaArtistPage(profile, songs, maxOf(total, songs.size)))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: QqCredentialRejected) {
            HyperSonaArtistResult.Failed("QQ 音乐登录凭证已失效，请重新登录")
        } catch (_: QqProfileProtocolError) {
            HyperSonaArtistResult.Failed("QQ 音乐返回了无法识别的数据")
        } catch (_: IOException) {
            HyperSonaArtistResult.Failed("网络请求失败，请检查网络后重试")
        } catch (_: Exception) {
            HyperSonaArtistResult.Failed("读取歌手主页失败，请稍后重试")
        }
    }

    private fun profile(cookie: String, includePlaylists: Boolean = false): JSONObject =
        web("rsc/fcgi-bin/fcg_get_profile_homepage.fcg", mapOf(
            "cid" to "205360838",
            "ct" to "24",
            "cv" to "4747474",
            "reqfrom" to "1",
            "reqtype" to "0",
            "hostUin" to "0",
            "loginUin" to cookie.qqUser(),
            "userid" to if (includePlaylists) cookie.qqUser() else "0",
        ), cookie).optJSONObject("data") ?: throw QqProfileProtocolError()

    /** Keep QQ's shared JSONP trimming, headers and error classification from HyperSona. */
    private fun web(path: String, parameters: Map<String, String>, cookie: String): JSONObject {
        val uri = Uri.parse("https://c.y.qq.com/$path").buildUpon()
        (mapOf(
            "format" to "json",
            "inCharset" to "utf8",
            "outCharset" to "utf-8",
            "notice" to "0",
            "platform" to "yqq.json",
            "needNewCode" to "0",
            "g_tk" to cookie.qqToken().toString(),
        ) + parameters).forEach { (key, value) -> uri.appendQueryParameter(key, value) }
        val content = request(uri.build().toString(), cookie).trim()
        val json = content.substringAfter('{', "").let {
            if (it.isEmpty()) content else "{" + it.substringBeforeLast('}') + "}"
        }
        return checked(JSONObject(json))
    }

    private fun request(url: String, cookie: String, body: String? = null): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            connection.setRequestProperty("Referer", "https://y.qq.com/")
            connection.setRequestProperty("Origin", "https://y.qq.com")
            connection.setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36",
            )
            if (cookie.isNotEmpty()) connection.setRequestProperty("Cookie", cookie)
            if (body != null) {
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            if (connection.responseCode == 401 || connection.responseCode == 403) throw QqCredentialRejected()
            if (connection.responseCode !in 200..299) throw IOException()
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun checked(value: JSONObject): JSONObject = when (value.optInt("code")) {
        0 -> value
        1000, 200003, 301 -> throw QqCredentialRejected()
        else -> throw QqProfileProtocolError()
    }

    companion object {
        fun hasLogin(raw: String): Boolean {
            val fields = raw.qqCookies()
            val token = listOf("qm_keyst", "qqmusic_key", "musickey", "p_skey", "skey")
                .firstNotNullOfOrNull { fields[it]?.takeIf(String::isNotBlank) }
            return raw.qqUser() != "0" && !token.isNullOrBlank()
        }

        fun clearWebSession(manager: android.webkit.CookieManager) {
            QQ_COOKIE_NAMES.forEach { key ->
                listOf("https://y.qq.com", "https://c.y.qq.com", "https://u.y.qq.com").forEach { origin ->
                    manager.setCookie(origin, "$key=; Max-Age=0; Path=/")
                }
                manager.setCookie("https://y.qq.com", "$key=; Max-Age=0; Domain=qq.com; Path=/")
            }
            manager.flush()
        }
    }
}

private const val QQ_PLAYBACK_GUID = "1000000000"
private const val QQ_DEFAULT_STREAM_BASE = "http://dl.stream.qqmusic.qq.com/"
private val QQ_MEDIA_ID_REGEX = Regex("^[A-Za-z0-9]{14}$")

internal data class QqParsedPlayback(
    val url: String?,
    val summary: String,
    val isTrial: Boolean,
)

internal fun qqPurlName(url: String): String =
    url.substringBefore('?').substringBefore('#').substringAfterLast('/').uppercase()

internal fun qqPlaybackFileNameIsTrial(filename: String): Boolean =
    qqPurlName(filename).startsWith("RS02")

/** QQ vkey filename is prefix + songmid + media_mid + extension; a one-segment name gets a CDN 403. */
internal fun qqFullPlaybackFilename(
    prefix: String,
    songId: String,
    mediaMid: String,
    extension: String,
): String = "$prefix$songId${mediaMid.trim().ifBlank { songId }}$extension"

/** Official preview stream is RS02 + the 14-character media id; songmid must not be substituted. */
internal fun qqPreviewPlaybackFilename(mediaId: String?): String? {
    val id = mediaId?.trim().orEmpty()
    return if (QQ_MEDIA_ID_REGEX.matches(id)) "RS02$id.mp3" else null
}

private fun validQqMediaId(value: String?): String? =
    value?.trim()?.takeIf { it.isNotEmpty() && QQ_MEDIA_ID_REGEX.matches(it) }

private fun qqLoginType(fields: Map<String, String>): Int =
    (fields["tmelogintype"] ?: fields["login_type"])?.trim()?.toIntOrNull()
        ?: if (fields.containsKey("wxopenid") || fields.containsKey("wxuin")) 2 else 1

internal fun parseQqPlaybackEnvelope(root: JSONObject, previewRequested: Boolean = false): QqParsedPlayback {
    val response = root.optJSONObject("req_0") ?: root.keys().asSequence()
        .mapNotNull { root.optJSONObject(it) }
        .firstOrNull { it.has("code") && (it.has("data") || it.has("message") || it.has("msg")) }
    val data = response?.optJSONObject("data")
    val prefix = "reqCode=${response?.optInt("code", -1) ?: -1} dataCode=${data?.optInt("code", 0) ?: -1}"
    if (data == null) return QqParsedPlayback(null, "$prefix infoCount=0 purlCount=0 hasSip=false", false)
    val sip = data.optJSONArray("sip")?.let { entries ->
        (0 until entries.length()).mapNotNull { entries.optString(it).trim().takeIf(String::isNotBlank) }
    }.orEmpty()
    val infos = when (val midUrlInfo = data.opt("midurlinfo")) {
        is JSONArray -> (0 until midUrlInfo.length()).mapNotNull(midUrlInfo::optJSONObject)
        is JSONObject -> buildList {
            add(midUrlInfo)
            midUrlInfo.optJSONArray("list")?.let { list ->
                (0 until list.length()).mapNotNull(list::optJSONObject).forEach(::add)
            }
        }
        else -> emptyList()
    }
    fun purlValue(info: JSONObject, key: String): String? {
        val raw = info.optString(key).trim().takeIf { it.isNotEmpty() && it != "null" } ?: return null
        if (raw.startsWith("http://", true) || raw.startsWith("https://", true) || raw.contains('?')) return raw
        val vkey = info.optString("vkey").trim().takeIf { it.isNotEmpty() && it != "null" }
        return if (vkey != null) "$raw?vkey=$vkey" else raw
    }
    val purls = infos.mapNotNull { purlValue(it, "purl") }
    // Without VIP permission QQ may only expose the 30s preview URL (opi30surl).
    val trialPurls = if (purls.isEmpty()) infos.mapNotNull { purlValue(it, "opi30surl") } else emptyList()
    val first = infos.firstOrNull()
    val base = sip.firstOrNull { it.startsWith("https://", true) && !it.contains("://ws.", true) }
        ?: sip.firstOrNull { !it.contains("://ws.", true) }
        ?: sip.firstOrNull { it.startsWith("https://", true) }
        ?: sip.firstOrNull()
        ?: QQ_DEFAULT_STREAM_BASE
    val chosen = purls.firstOrNull() ?: trialPurls.firstOrNull()
    val resolved = chosen?.let { purl ->
        if (purl.startsWith("http://", true) || purl.startsWith("https://", true)) purl
        else base.trimEnd('/') + "/" + purl.trimStart('/')
    }
    val isTrial = resolved != null &&
        (purls.isEmpty() || previewRequested || qqPlaybackFileNameIsTrial(resolved))
    val summary = "$prefix infoCount=${infos.size} purlCount=${purls.size} trialPurlCount=${trialPurls.size} " +
        "firstResult=${first?.optInt("result", -1) ?: -1} firstSubcode=${first?.optInt("subcode", -1) ?: -1} " +
        "hasSip=${sip.isNotEmpty()}"
    return QqParsedPlayback(resolved, summary, isTrial)
}

private fun JSONArray?.jsonObjects(): List<JSONObject> = if (this == null) emptyList()
else (0 until length()).mapNotNull(::optJSONObject)

private fun JSONArray?.trackRows(): List<HyperSonaTrack> = jsonObjects()
    .mapNotNull { it.toHyperSonaTrack() }
    .distinctBy { it.id }

private fun JSONObject.toHyperSonaTrack(): HyperSonaTrack? {
    val song = optJSONObject("Track") ?: optJSONObject("songInfo") ?: optJSONObject("musicData") ?: this
    fun text(vararg keys: String): String? = keys.firstNotNullOfOrNull { key ->
        song.optString(key).trim().takeIf { it.isNotEmpty() && it != "null" }
    }
    // QQ vkey requires songmid; numeric songid is a separate write API identifier.
    val mid = text("mid", "songmid", "song_mid", "songMid") ?: return null
    val title = text("title", "name", "songname", "song_name", "songName") ?: return null
    val album = song.optJSONObject("album")
    val albumMid = album?.optString("mid").orEmpty().ifBlank {
        album?.optString("pmid").orEmpty().ifBlank { song.optString("albummid") }
    }
    val singerRows = (song.optJSONArray("singer") ?: song.optJSONArray("singer_list")).jsonObjects()
    val singers = singerRows
        .mapNotNull { row -> row.optString("name").ifBlank { row.optString("title") }.takeIf(String::isNotBlank) }
    val artistId = singerRows.firstOrNull()
        ?.optString("mid")
        ?.trim()
        ?.takeIf { it.isNotBlank() && it != "null" }
        ?: singerRows.firstOrNull()?.optString("singer_mid")?.trim()?.takeIf(String::isNotBlank)
        ?: text("singer_mid", "singerMid")
    return HyperSonaTrack(
        id = mid,
        title = title,
        artist = singers.joinToString("、"),
        album = album?.optString("name").orEmpty().ifBlank { song.optString("albumname") },
        durationMs = song.optLong("interval").takeIf { it > 0 }?.times(1000),
        coverUrl = albumMid.takeIf(String::isNotBlank)
            ?.let { "https://y.gtimg.cn/music/photo_new/T002R500x500M000$it.jpg" },
        playbackId = text("songid", "songId")
            ?: text("id")?.takeIf { raw -> raw.toLongOrNull()?.let { it > 0 } == true },
        qqMediaMid = text("media_mid", "mediaMid", "strMediaMid")
            ?: song.optJSONObject("file")?.optString("media_mid")?.takeIf(String::isNotBlank),
        qqSongType = song.optInt("songtype", 0),
        qqCatalogType = song.optInt("type", song.optInt("songtype", 0)),
        artistId = artistId,
        isVip = song.qqPayVip() || (song !== this && this.qqPayVip()),
    )
}

private fun looksLikeTimedLyrics(raw: String): Boolean =
    raw.lineSequence().any { line ->
        val trimmed = line.trimStart()
        Regex("""^\[\d{1,3}:\d{1,2}""").containsMatchIn(trimmed) ||
            Regex("""^\[\d+,\d+]""").containsMatchIn(trimmed)
    }

/**
 * Netease song/lyric/v1 mixes JSON credit lines with YRC word lines like
 * `[start,duration](wordStart,wordDuration,flag)word ...`.
 * Convert them into the shared parser's KRC dialect (relative word offsets), or plain LRC
 * when a response only carries JSON credit lines.
 */
internal fun normalizeNeteaseYrcText(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isBlank()) return null
    val rawLines = trimmed.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
    val krcLineRegex = Regex("""^\[(\d+),(\d+)](.*)$""")
    val krcWordRegex = Regex("""\((\d+),(\d+)(?:,-?\d+)?\)""")
    val hasKrcLines = rawLines.any { krcLineRegex.matches(it) }
    val out = ArrayList<String>()
    for (line in rawLines) {
        if (line.startsWith("{")) {
            if (hasKrcLines) continue
            val obj = runCatching { JSONObject(line) }.getOrNull() ?: continue
            val time = obj.optLong("t", -1L).takeIf { it >= 0 } ?: continue
            val chunks = obj.optJSONArray("c") ?: continue
            val text = buildString {
                for (index in 0 until chunks.length()) {
                    val chunk = chunks.optJSONObject(index) ?: continue
                    append(chunk.optString("tx"))
                }
            }.trim()
            if (text.isEmpty()) continue
            out += String.format(
                java.util.Locale.ROOT,
                "[%02d:%02d.%03d]%s",
                time / 60_000,
                (time / 1_000) % 60,
                time % 1_000,
                text,
            )
            continue
        }
        val krcLine = krcLineRegex.matchEntire(line)
        if (krcLine != null) {
            val startMs = krcLine.groupValues[1].toLongOrNull() ?: continue
            val durationMs = krcLine.groupValues[2].toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            val rest = krcLine.groupValues[3]
            val matches = krcWordRegex.findAll(rest).toList()
            val converted = buildString {
                append('[').append(startMs).append(',').append(durationMs).append(']')
                if (matches.isEmpty()) {
                    val plain = rest.trim()
                    if (plain.isNotEmpty()) append("<0,").append(durationMs).append(",0>").append(plain)
                } else {
                    for (index in matches.indices) {
                        val match = matches[index]
                        val wordStart = match.groupValues[1].toLongOrNull() ?: startMs
                        val wordDuration = match.groupValues[2].toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                        val textEnd = matches.getOrNull(index + 1)?.range?.first ?: rest.length
                        val word = rest.substring(match.range.last + 1, textEnd)
                        if (word.isEmpty()) continue
                        append('<').append((wordStart - startMs).coerceAtLeast(0L))
                            .append(',').append(wordDuration).append(",0>")
                            .append(word)
                    }
                }
            }
            if (converted.length > startMs.toString().length + durationMs.toString().length + 3) {
                out += converted
            }
            continue
        }
        if (!hasKrcLines && looksLikeTimedLyrics(line)) out += line
    }
    return out.takeIf { it.isNotEmpty() }?.joinToString("\n")
}

private fun cleanKugouSearchText(value: String): String = value
    .replace(Regex("(?i)</?em>"), "")
    .replace("&amp;", "&")
    .replace("&quot;", "\"")
    .replace("&#39;", "'")
    .replace("&lt;", "<")
    .replace("&gt;", ">")
    .replace("&nbsp;", " ")
    .replace(Regex("<[^>]+>"), "")
    .replace(Regex("\\s+"), " ")
    .trim()

private fun JSONObject.qqPayVip(): Boolean {
    val pay = optJSONObject("pay") ?: return false
    return pay.optInt("pay_play", pay.optInt("payplay", 0)) > 0
}

private fun JSONObject.kugouArtistId(): String? {
    fun JSONArray?.firstId(): String? {
        if (this == null) return null
        for (index in 0 until length()) {
            when (val value = opt(index)) {
                is JSONObject -> value.optString("id").takeIf { it.isNotBlank() && it != "0" }?.let { return it }
                is Number -> value.toLong().takeIf { it > 0 }?.let { return it.toString() }
                is String -> value.trim().takeIf { it.isNotBlank() && it != "0" }?.let { return it }
            }
        }
        return null
    }
    listOf("SingerId", "singerid", "Singers", "singers", "SingerInfos", "singerinfo", "authors")
        .forEach { key -> optJSONArray(key).firstId()?.let { return it } }
    optString("author_id").trim().takeIf { it.isNotBlank() && it != "0" }?.let { return it }
    return null
}

private fun qqSonglistWriteType(songType: Int): Int = when (songType) {
    0, 1 -> 0
    5, 111, 112, 113 -> songType
    else -> 1
}

private fun KugouCloudPlaylist.isFavoritePlaylist(): Boolean =
    isDefaultFavorite || name == "我喜欢" || name.contains("我喜欢") || name.contains("红心")

private fun logFavorite(message: String) {
    if (com.aritxonly.bdfun.BuildConfig.DEBUG) {
        com.aritxonly.bdfun.data.LogCollector.record("MUSIC_FAVORITE", message)
    }
}

private fun logQuality(message: String) {
    if (com.aritxonly.bdfun.BuildConfig.DEBUG) {
        com.aritxonly.bdfun.data.LogCollector.record("MUSIC_QUALITY", message)
    }
}

private fun kugouQualityFromLevel(level: String?): MusicQuality? = when (level?.lowercase()) {
    "128" -> MusicQuality.STANDARD
    "320" -> MusicQuality.HIGHER
    "flac", "high" -> MusicQuality.LOSSLESS
    else -> null
}

private val MUSIC_LOSSLESS_QUALITIES = setOf(
    MusicQuality.LOSSLESS,
    MusicQuality.HIRES,
    MusicQuality.SPATIAL,
    MusicQuality.SURROUND,
    MusicQuality.DOLBY,
    MusicQuality.VIVID,
    MusicQuality.MASTER,
)

private fun playlistId(row: JSONObject): String? = listOf("tid", "dissid", "id", "dirid")
    .firstNotNullOfOrNull { key -> row.optString(key).takeIf { it.isNotBlank() && it != "0" && it != "null" } }

private fun playlistCount(row: JSONObject): Int = listOf("songnum", "song_cnt", "num0", "totalNum", "song_count")
    .firstNotNullOfOrNull { row.optString(it).toIntOrNull()?.takeIf { count -> count > 0 } } ?: 0

private fun isLikedPlaylist(row: JSONObject): Boolean {
    val title = row.optString("dissname").ifBlank { row.optString("diss_name") }
        .ifBlank { row.optString("title") }
    val id = playlistId(row)
    return row.optInt("dirid") == 201 || row.optInt("dissid") == 201 || id == "201" ||
        title.contains("我喜欢") || title.contains("我收藏")
}

private fun String.qqCookies(): Map<String, String> = lineSequence().filter { it.isNotBlank() }.take(1)
    .flatMap { it.splitToSequence(';') }
    .mapNotNull {
        val key = it.substringBefore('=').trim().lowercase()
        val value = it.substringAfter('=', "").trim()
        if (key in QQ_COOKIE_NAMES && value.isNotBlank() && value.none(Char::isISOControl)) key to value else null
    }
    .let { pairs -> buildMap { pairs.forEach { (key, value) -> if (key !in this) put(key, value) } } }

private fun String.qqUser(): String {
    val fields = qqCookies()
    val ids = listOf("uin", "p_uin", "qqmusic_uin", "qqmusicuin", "wxuin")
    val priority = if (fields["login_type"] == "2" || fields.containsKey("wxopenid")) listOf("wxuin") + ids else ids
    return priority.firstNotNullOfOrNull {
        fields[it]?.removePrefix("o")?.toLongOrNull()?.takeIf { id -> id > 0 }?.toString()
    } ?: "0"
}

private val QQ_MUSIC_KEY_NAMES = listOf("qm_keyst", "qqmusic_key", "musickey")

private fun qqTokenHash(token: String): Int =
    token.fold(5381) { acc, c -> (acc * 33) + c.code } and Int.MAX_VALUE

private fun String.qqToken(modern: Boolean = false): Int {
    val fields = qqCookies()
    val names = if (modern) listOf("qqmusic_key", "qm_keyst", "musickey", "p_skey", "skey", "p_lskey", "lskey")
        else listOf("skey", "qqmusic_key", "qm_keyst", "musickey")
    return qqTokenHash(names.firstNotNullOfOrNull(fields::get).orEmpty())
}

private fun JSONObject.findQqDailyPlaylistId(): String? {
    val queue = ArrayDeque<JSONObject>()
    queue += this
    while (queue.isNotEmpty()) {
        val current = queue.removeFirst()
        val type = current.optString("subtype").ifBlank { current.optString("type") }
        val title = current.optString("title").ifBlank { current.optString("name") }
        if (type == "510" || title.contains("每日推荐") || title.contains("今日私享")) {
            listOf("id", "dissid", "tid", "playlist_id").firstNotNullOfOrNull { key ->
                current.optString(key).takeIf { it.isNotBlank() && it != "0" && it != "null" }
            }?.let { return it }
        }
        current.keys().forEach { key ->
            when (val value = current.opt(key)) {
                is JSONObject -> queue.addLast(value)
                is JSONArray -> value.jsonObjects().forEach(queue::addLast)
            }
        }
    }
    return null
}

