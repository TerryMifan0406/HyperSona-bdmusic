package com.musicfusion.platform.kugou

/**
 * Cloud content for the signed-in account.
 *
 * Keeps the credential inside `shared/platform`: callers only see track and
 * playlist models. Every call fails closed with a fixed user-facing reason.
 */
class KugouCloudRepository(
    private val account: KugouAccountService,
    private val api: KugouCloudApi,
    md3Transport: KugouMd3Transport? = null,
) {
    private val md3Bridge = md3Transport?.let { KugouMd3Bridge(it, account) }

    /** Add a song only when the target account's real favorite playlist is known. */
    fun addTrackToPlaylist(
        playlist: KugouCloudPlaylist,
        track: KugouCloudTrack,
    ): KugouCloudResult<Unit> {
        val credential = account.apiCredential() ?: return KugouCloudResult.NoCredential()
        val listId = playlist.listId?.takeIf { it.isNotBlank() && it != "0" }
            ?: return KugouCloudResult.Failure("我喜欢歌单缺少可写入的 listid")
        val hash = track.hash?.takeIf { it.isNotBlank() }
            ?: return KugouCloudResult.Failure("歌曲缺少酷狗 hash")
        if (findTrack(credential, playlist, hash) != null) {
            return KugouCloudResult.Success(Unit)
        }
        md3Bridge?.let { bridge ->
            when (val added = bridge.addPlaylistTrack(listId, track)) {
                is KugouCloudResult.Success -> return added
                is KugouCloudResult.NoCredential -> return added
                is KugouCloudResult.Failure ->
                    if (added.kind != KugouCloudFailureKind.NETWORK) return added
            }
        }
        val added = api.addPlaylistTrack(credential, listId, track)
        if (added !is KugouCloudResult.Success) return added
        return if (findTrack(credential, playlist, hash) != null) {
            KugouCloudResult.Success(Unit)
        } else {
            KugouCloudResult.Failure("酷狗已接收收藏请求，但歌单中未确认该歌曲")
        }
    }

    /** Remove a song by its current playlist record fileid and verify it disappeared. */
    fun removeTrackFromPlaylist(
        playlist: KugouCloudPlaylist,
        hash: String,
    ): KugouCloudResult<Unit> {
        val credential = account.apiCredential() ?: return KugouCloudResult.NoCredential()
        val listId = playlist.listId?.takeIf { it.isNotBlank() && it != "0" }
            ?: return KugouCloudResult.Failure("我喜欢歌单缺少可删除的 listid")
        val safeHash = hash.trim().takeIf { it.isNotBlank() }
            ?: return KugouCloudResult.Failure("歌曲缺少酷狗 hash")
        val record = findTrack(credential, playlist, safeHash)
            ?: return KugouCloudResult.Failure("未找到该歌曲的酷狗歌单记录")
        val fileId = record.fileId?.takeIf { it.isNotBlank() && it != "0" }
            ?: return KugouCloudResult.Failure("酷狗歌单未返回可删除的 fileid")
        md3Bridge?.let { bridge ->
            when (val deleted = bridge.deletePlaylistTrack(listId, fileId)) {
                is KugouCloudResult.Success -> return deleted
                is KugouCloudResult.NoCredential -> return deleted
                is KugouCloudResult.Failure ->
                    if (deleted.kind != KugouCloudFailureKind.NETWORK) return deleted
            }
        }
        val deleted = api.deletePlaylistTrack(credential, listId, fileId)
        if (deleted !is KugouCloudResult.Success) return deleted
        val shrunk = KugouCloudPlaylist(
            name = playlist.name,
            count = (playlist.count - 1).coerceAtLeast(0),
            listId = playlist.listId,
            globalCollectionId = playlist.globalCollectionId,
            coverUrl = playlist.coverUrl,
            isDefaultFavorite = playlist.isDefaultFavorite,
        )
        return if (findTrack(credential, shrunk, safeHash) == null) {
            KugouCloudResult.Success(Unit)
        } else {
            KugouCloudResult.Failure("酷狗返回删除成功，但歌曲仍在我喜欢歌单中")
        }
    }

    private fun findTrack(
        credential: KugouApiCredential,
        playlist: KugouCloudPlaylist,
        hash: String,
    ): KugouCloudTrack? {
        val listId = playlist.listId?.takeIf { it.isNotBlank() && it != "0" } ?: return null
        val pageSize = 300
        // Account for the record added/removed during this write: the mutated track can
        // spill onto the next page when the previous count was an exact page multiple.
        val lastPage = if (playlist.count > 0) {
            (playlist.count + pageSize) / pageSize
        } else {
            1
        }
        val bridge = md3Bridge
        if (bridge != null) {
            when (val first = bridge.playlistTracks(playlist, 1, pageSize)) {
                is KugouCloudResult.Success -> {
                    first.value.firstOrNull { it.hash.equals(hash, ignoreCase = true) }?.let { return it }
                    if (lastPage <= 1) return null
                    when (val last = bridge.playlistTracks(playlist, lastPage, pageSize)) {
                        is KugouCloudResult.Success ->
                            return last.value.firstOrNull { it.hash.equals(hash, ignoreCase = true) }
                        is KugouCloudResult.Failure ->
                            if (last.kind != KugouCloudFailureKind.NETWORK) return null
                        is KugouCloudResult.NoCredential -> return null
                    }
                }
                is KugouCloudResult.Failure ->
                    if (first.kind != KugouCloudFailureKind.NETWORK) return null
                is KugouCloudResult.NoCredential -> return null
            }
        }
        val first = api.playlistTracksByListId(credential, listId, page = 1, pageSize = pageSize)
            as? KugouCloudResult.Success ?: return null
        first.value.firstOrNull { it.hash.equals(hash, ignoreCase = true) }?.let { return it }
        if (lastPage <= 1) return null
        val last = api.playlistTracksByListId(
            credential,
            listId,
            page = lastPage,
            pageSize = pageSize,
        ) as? KugouCloudResult.Success ?: return null
        return last.value.firstOrNull { it.hash.equals(hash, ignoreCase = true) }
    }

    fun dailyRecommendations(): KugouCloudResult<List<KugouCloudTrack>> {
        md3Bridge?.let { bridge ->
            val result = bridge.dailyRecommendations()
            if (result !is KugouCloudResult.Failure ||
                result.kind != KugouCloudFailureKind.NETWORK
            ) {
                return result
            }
        }
        // Daily recommendations are public and remain useful before login.
        val credential = account.apiCredential() ?: KugouApiCredential(token = "", userId = "0")
        return api.dailyRecommendations(credential)
    }

    fun playlists(): KugouCloudResult<List<KugouCloudPlaylist>> {
        if (md3Bridge != null) {
            val page = md3Bridge.playlistPage(1, 50)
            if (page !is KugouCloudResult.Failure ||
                page.kind != KugouCloudFailureKind.NETWORK
            ) {
                return when (page) {
                    is KugouCloudResult.Success -> KugouCloudResult.Success(page.value.items)
                    is KugouCloudResult.Failure -> page
                    is KugouCloudResult.NoCredential -> page
                }
            }
        }
        val credential = account.apiCredential() ?: return KugouCloudResult.NoCredential()
        return api.playlists(credential)
    }

    fun playlistPage(
        page: Int = 1,
        pageSize: Int = 30,
    ): KugouCloudResult<KugouCloudPlaylistPage> {
        md3Bridge?.let { bridge ->
            val result = bridge.playlistPage(page, pageSize)
            if (result !is KugouCloudResult.Failure ||
                result.kind != KugouCloudFailureKind.NETWORK
            ) {
                return result
            }
        }
        val credential = account.apiCredential() ?: return KugouCloudResult.NoCredential()
        return api.playlistPage(credential, page, pageSize)
    }

    fun playlistTracks(
        globalCollectionId: String,
        page: Int = 1,
        pageSize: Int = 100
    ): KugouCloudResult<List<KugouCloudTrack>> {
        md3Bridge?.let {
            val result = it.playlistTracks(
                playlist = KugouCloudPlaylist(
                    name = "在线歌单",
                    count = 0,
                    listId = null,
                    globalCollectionId = globalCollectionId,
                    coverUrl = null,
                ),
                page = page,
                pageSize = pageSize,
            )
            if (result !is KugouCloudResult.Failure ||
                result.kind != KugouCloudFailureKind.NETWORK
            ) {
                return result
            }
        }
        val credential = account.apiCredential() ?: return KugouCloudResult.NoCredential()
        return api.playlistTracks(credential, globalCollectionId, page, pageSize)
    }

    fun playlistTracks(
        playlist: KugouCloudPlaylist,
        page: Int = 1,
        pageSize: Int = 300
    ): KugouCloudResult<List<KugouCloudTrack>> {
        md3Bridge?.let { bridge ->
            val result = bridge.playlistTracks(playlist, page, pageSize)
            if (result !is KugouCloudResult.Failure ||
                result.kind != KugouCloudFailureKind.NETWORK
            ) {
                return result
            }
        }
        val credential = account.apiCredential() ?: return KugouCloudResult.NoCredential()
        val listId = playlist.listId?.takeIf { it.isNotBlank() && it != "0" }
        if (listId != null) {
            val ownedResult = api.playlistTracksByListId(credential, listId, page, pageSize)
            if (ownedResult is KugouCloudResult.Success) return ownedResult
            playlist.globalCollectionId
                ?.takeIf { it.isNotBlank() }
                ?.let { globalId ->
                    val publicResult = api.playlistTracks(credential, globalId, page, pageSize)
                    if (publicResult is KugouCloudResult.Success) return publicResult
                }
            return ownedResult
        }
        return playlist.globalCollectionId
            ?.takeIf { it.isNotBlank() }
            ?.let { api.playlistTracks(credential, it, page, pageSize) }
            ?: KugouCloudResult.Failure("歌单缺少可读取的 id")
    }

    fun cloudDrivePage(
        page: Int = 1,
        pageSize: Int = 100,
    ): KugouCloudResult<KugouCloudDrivePage> {
        if (account.apiCredential() == null) return KugouCloudResult.NoCredential()
        val bridge = md3Bridge
            ?: return KugouCloudResult.Failure(
                "当前平台未启用 MD3Music 云盘协议",
                KugouCloudFailureKind.UNKNOWN_SHAPE,
            )
        return bridge.cloudDrivePage(page, pageSize)
    }

    /**
     * Mirrors MD3Music's cloud resolver order: `/user/cloud/url` first, then
     * the normal `/song/url` pipeline as a compatibility fallback.
     */
    fun cloudDriveTrackUrl(
        track: KugouCloudDriveTrack,
        quality: String = "128",
    ): KugouCloudResult<KugouCloudTrackUrl> {
        var cloudFailure: KugouCloudResult.Failure? = null
        md3Bridge?.let { bridge ->
            when (val result = bridge.cloudDriveTrackUrl(track)) {
                is KugouCloudResult.Success -> return result
                is KugouCloudResult.Failure -> cloudFailure = result
                is KugouCloudResult.NoCredential -> Unit
            }
        }
        val fallback = trackUrl(
            KugouCloudTrack(
                title = track.title,
                artist = track.artist,
                hash = track.hash,
                albumAudioId = track.albumAudioId,
                album = "",
                albumId = track.albumId,
                durationMs = track.durationMs,
                coverUrl = track.coverUrl,
            ),
            quality = quality,
        )
        if (fallback is KugouCloudResult.Success) {
            return KugouCloudResult.Success(
                KugouCloudTrackUrl(
                    url = fallback.value.url,
                    bitrate = fallback.value.bitrate,
                    extension = fallback.value.extension,
                    quality = fallback.value.quality,
                    resolver = fallback.value.resolver?.let { "$it-fallback" },
                    isTrial = fallback.value.isTrial,
                )
            )
        }
        return cloudFailure ?: fallback
    }

    fun lyrics(
        hash: String?,
        songName: String?,
        albumAudioId: String?,
        durationMs: Long?,
    ): KugouCloudResult<KugouLyricPayload> {
        val bridge = md3Bridge
            ?: return KugouCloudResult.Failure(
                "当前平台未启用 MD3Music 歌词协议",
                KugouCloudFailureKind.UNKNOWN_SHAPE,
            )
        return bridge.lyrics(
            hash = hash,
            songName = songName,
            albumAudioId = albumAudioId,
            durationMs = durationMs,
        )
    }

    fun trackUrl(
        track: KugouCloudTrack,
        quality: String = "128",
    ): KugouCloudResult<KugouCloudTrackUrl> {
        var bridgeFailure: KugouCloudResult.Failure? = null
        md3Bridge?.let { bridge ->
            val result = bridge.trackUrl(track, quality)
            if (result is KugouCloudResult.Success) return result
            bridgeFailure = result as? KugouCloudResult.Failure
        }
        val direct = api.trackUrl(track, account.apiCredential(), quality)
        if (direct is KugouCloudResult.Success) return direct
        return bridgeFailure ?: direct
    }
}
