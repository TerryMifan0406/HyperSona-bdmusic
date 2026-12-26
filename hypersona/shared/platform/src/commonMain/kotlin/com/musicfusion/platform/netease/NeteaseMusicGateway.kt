package com.musicfusion.platform.netease

/** Application-facing account operations. UI code depends on this contract, not storage or auth internals. */
interface NeteaseAccountGateway {
    fun importCookie(rawCookie: String): NeteaseAccountSnapshot
    fun snapshot(): NeteaseAccountSnapshot
    suspend fun validate(): NeteaseAccountSnapshot
    fun clear(): NeteaseAccountSnapshot
}

/** Application-facing 网易云 API used by screens and playback. Implementations own credentials and transport. */
interface NeteaseMusicGateway {
    fun profile(): NeteaseCloudResult<NeteaseProfile>
    fun dailyRecommendations(): NeteaseCloudResult<List<NeteaseTrack>>
    fun radarPlaylists(): NeteaseCloudResult<List<NeteasePlaylist>>
    fun playlistPage(page: Int = 1, pageSize: Int = 30): NeteaseCloudResult<NeteasePlaylistPageResult>
    fun playlistTracks(playlistId: String): NeteaseCloudResult<List<NeteaseTrack>>
    fun hotCharts(): NeteaseCloudResult<List<NeteaseChart>>
    fun trackDetails(trackId: String): NeteaseCloudResult<List<NeteaseTrack>>
    fun chartTracks(chartId: String): NeteaseCloudResult<List<NeteaseTrack>>
    fun trackUrl(trackId: String, level: String = "standard"): NeteaseCloudResult<NeteaseTrackUrl>
    fun searchSongs(keyword: String, limit: Int = 30, offset: Int = 0): NeteaseCloudResult<List<NeteaseTrack>>
    fun searchPlaylists(keyword: String, limit: Int = 30, offset: Int = 0): NeteaseCloudResult<List<NeteasePlaylist>>
    fun searchAlbums(keyword: String, limit: Int = 30, offset: Int = 0): NeteaseCloudResult<List<NeteaseAlbumSummary>>
    fun searchArtists(keyword: String, limit: Int = 30, offset: Int = 0): NeteaseCloudResult<List<NeteaseArtistSummary>>
    fun albumDetail(albumId: String): NeteaseCloudResult<NeteaseAlbumDetail>
    fun albumSublist(limit: Int = 50, offset: Int = 0): NeteaseCloudResult<List<NeteaseAlbumSummary>>
    fun artistSongs(artistId: String, limit: Int = 50, offset: Int = 0): NeteaseCloudResult<List<NeteaseTrack>>
    fun personalFm(): NeteaseCloudResult<List<NeteaseTrack>>
    fun listeningRanking(type: Int = 0): NeteaseCloudResult<List<NeteaseTrack>>
    fun cloudSongs(limit: Int = 100, offset: Int = 0): NeteaseCloudResult<List<NeteaseTrack>>
    fun lyrics(trackId: String): NeteaseCloudResult<NeteaseLyricPayload>
    fun comments(trackId: String, limit: Int = 30, offset: Int = 0): NeteaseCloudResult<List<NeteaseComment>>
    fun setTrackLiked(trackId: String, liked: Boolean): NeteaseCloudResult<Unit>
    fun addTrackToPlaylist(playlistId: String, trackId: String): NeteaseCloudResult<Unit>
    fun removeTracksFromPlaylist(playlistId: String, trackIds: List<String>): NeteaseCloudResult<Unit>
    fun setPlaylistSubscribed(playlistId: String, subscribed: Boolean): NeteaseCloudResult<Unit>
    fun setAlbumSubscribed(albumId: String, subscribed: Boolean): NeteaseCloudResult<Unit>
    fun setArtistSubscribed(artistId: String, subscribed: Boolean): NeteaseCloudResult<Unit>
}
