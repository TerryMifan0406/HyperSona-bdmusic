package com.musicfusion.platform.netease

class NeteasePlaylistPageResult(
    val items: List<NeteasePlaylist>,
    val total: Int,
    val page: Int,
    val pageSize: Int
)

class NeteaseCloudRepository(
    private val account: NeteaseAccountService,
    private val api: NeteaseCloudApi
) : NeteaseMusicGateway {
    override fun profile(): NeteaseCloudResult<NeteaseProfile> {
        val credential = account.credential() ?: return NeteaseCloudResult.NoCredential()
        return api.accountProfile(credential)
    }

    override fun dailyRecommendations(): NeteaseCloudResult<List<NeteaseTrack>> =
        api.dailyRecommendations(account.credential())

    override fun radarPlaylists(): NeteaseCloudResult<List<NeteasePlaylist>> {
        val credential = account.credential() ?: return NeteaseCloudResult.NoCredential()
        return api.radarPlaylists(credential)
    }

    override fun playlistPage(page: Int, pageSize: Int): NeteaseCloudResult<NeteasePlaylistPageResult> {
        val safePage = page.coerceAtLeast(1)
        val safePageSize = pageSize.coerceIn(1, 100)
        val credential = account.credential() ?: return NeteaseCloudResult.NoCredential()
        val userId = when (val profile = api.accountProfile(credential)) {
            is NeteaseCloudResult.Failure -> return profile
            is NeteaseCloudResult.NoCredential -> return profile
            is NeteaseCloudResult.Success -> profile.value.userId
        }
        if (userId.isBlank()) return NeteaseCloudResult.Failure("网易云登录资料缺少用户 ID")
        val offset = (safePage - 1) * safePageSize
        return when (val result = api.userPlaylists(credential, userId, safePageSize, offset)) {
            is NeteaseCloudResult.Success -> {
                val pageResult = result.value
                val total = if (pageResult.hasMore) {
                    offset + pageResult.items.size + 1
                } else {
                    offset + pageResult.items.size
                }
                NeteaseCloudResult.Success(
                    NeteasePlaylistPageResult(
                        items = pageResult.items,
                        total = total,
                        page = safePage,
                        pageSize = safePageSize
                    )
                )
            }
            is NeteaseCloudResult.Failure -> result
            is NeteaseCloudResult.NoCredential -> result
        }
    }

    override fun playlistTracks(playlistId: String): NeteaseCloudResult<List<NeteaseTrack>> =
        api.playlistTracks(account.credential(), playlistId)

    override fun hotCharts(): NeteaseCloudResult<List<NeteaseChart>> =
        api.hotCharts(account.credential())

    override fun trackDetails(trackId: String): NeteaseCloudResult<List<NeteaseTrack>> =
        api.songDetails(account.credential(), listOf(trackId))

    override fun chartTracks(chartId: String): NeteaseCloudResult<List<NeteaseTrack>> =
        api.playlistTracks(account.credential(), chartId)

    override fun trackUrl(
        trackId: String,
        level: String
    ): NeteaseCloudResult<NeteaseTrackUrl> =
        api.trackUrl(account.credential(), trackId, level)

    fun songQualityDetails(trackId: String): NeteaseCloudResult<List<NeteaseQualityDetail>> =
        api.songQualityDetails(account.credential(), trackId)

    override fun searchSongs(
        keyword: String,
        limit: Int,
        offset: Int
    ): NeteaseCloudResult<List<NeteaseTrack>> =
        api.searchSongs(account.credential(), keyword, limit, offset)

    override fun searchPlaylists(
        keyword: String,
        limit: Int,
        offset: Int
    ): NeteaseCloudResult<List<NeteasePlaylist>> =
        api.searchPlaylists(account.credential(), keyword, limit, offset)

    override fun searchAlbums(
        keyword: String,
        limit: Int,
        offset: Int
    ): NeteaseCloudResult<List<NeteaseAlbumSummary>> =
        api.searchAlbums(account.credential(), keyword, limit, offset)

    override fun searchArtists(
        keyword: String,
        limit: Int,
        offset: Int
    ): NeteaseCloudResult<List<NeteaseArtistSummary>> =
        api.searchArtists(account.credential(), keyword, limit, offset)

    override fun albumDetail(albumId: String): NeteaseCloudResult<NeteaseAlbumDetail> =
        api.albumDetail(account.credential(), albumId)

    override fun albumSublist(
        limit: Int,
        offset: Int
    ): NeteaseCloudResult<List<NeteaseAlbumSummary>> {
        val credential = account.credential() ?: return NeteaseCloudResult.NoCredential()
        return api.albumSublist(credential, limit, offset)
    }

    override fun artistSongs(
        artistId: String,
        limit: Int,
        offset: Int
    ): NeteaseCloudResult<List<NeteaseTrack>> =
        api.artistSongs(account.credential(), artistId, limit, offset)

    override fun personalFm(): NeteaseCloudResult<List<NeteaseTrack>> =
        api.personalFm(account.credential())

    override fun listeningRanking(type: Int): NeteaseCloudResult<List<NeteaseTrack>> {
        val credential = account.credential() ?: return NeteaseCloudResult.NoCredential()
        val profile = when (val result = api.accountProfile(credential)) {
            is NeteaseCloudResult.Success -> result.value
            is NeteaseCloudResult.Failure -> return result
            is NeteaseCloudResult.NoCredential -> return result
        }
        return api.userRecord(credential, profile.userId, type)
    }

    override fun cloudSongs(
        limit: Int,
        offset: Int
    ): NeteaseCloudResult<List<NeteaseTrack>> {
        val credential = account.credential() ?: return NeteaseCloudResult.NoCredential()
        return api.cloudSongs(credential, limit, offset)
    }

    override fun lyrics(trackId: String): NeteaseCloudResult<NeteaseLyricPayload> =
        api.lyrics(account.credential(), trackId)

    override fun comments(
        trackId: String,
        limit: Int,
        offset: Int
    ): NeteaseCloudResult<List<NeteaseComment>> =
        api.comments(account.credential(), trackId, limit, offset)

    override fun setTrackLiked(
        trackId: String,
        liked: Boolean
    ): NeteaseCloudResult<Unit> {
        val credential = account.credential() ?: return NeteaseCloudResult.NoCredential()
        return api.setTrackLiked(credential, trackId, liked)
    }

    override fun setPlaylistSubscribed(
        playlistId: String,
        subscribed: Boolean
    ): NeteaseCloudResult<Unit> {
        val credential = account.credential() ?: return NeteaseCloudResult.NoCredential()
        return api.setPlaylistSubscribed(credential, playlistId, subscribed)
    }

    override fun addTrackToPlaylist(
        playlistId: String,
        trackId: String
    ): NeteaseCloudResult<Unit> {
        val credential = account.credential() ?: return NeteaseCloudResult.NoCredential()
        return api.addTrackToPlaylist(credential, playlistId, trackId)
    }

    override fun removeTracksFromPlaylist(
        playlistId: String,
        trackIds: List<String>
    ): NeteaseCloudResult<Unit> {
        val credential = account.credential() ?: return NeteaseCloudResult.NoCredential()
        return api.removeTracksFromPlaylist(credential, playlistId, trackIds)
    }

    override fun setAlbumSubscribed(
        albumId: String,
        subscribed: Boolean
    ): NeteaseCloudResult<Unit> {
        val credential = account.credential() ?: return NeteaseCloudResult.NoCredential()
        return api.setAlbumSubscribed(credential, albumId, subscribed)
    }

    override fun setArtistSubscribed(
        artistId: String,
        subscribed: Boolean
    ): NeteaseCloudResult<Unit> {
        val credential = account.credential() ?: return NeteaseCloudResult.NoCredential()
        return api.setArtistSubscribed(credential, artistId, subscribed)
    }
}
