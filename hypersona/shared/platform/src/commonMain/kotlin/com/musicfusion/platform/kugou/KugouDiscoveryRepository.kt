package com.musicfusion.platform.kugou

/**
 * Account-aware facade for discovery pages. Credentials stay inside
 * shared/platform and may be omitted for public endpoints.
 */
class KugouDiscoveryRepository(
    private val account: KugouAccountService,
    private val api: KugouDiscoveryApi
) {
    fun searchSongs(
        keyword: String,
        page: Int = 1,
        pageSize: Int = 30
    ): KugouCloudResult<KugouDiscoveryPage<KugouCloudTrack>> =
        api.searchSongs(keyword, page, pageSize, account.apiCredential())

    fun searchSuggestions(keyword: String): KugouCloudResult<KugouSearchSuggestions> =
        api.searchSuggestions(keyword, account.apiCredential())

    fun searchArtists(
        keyword: String,
        page: Int = 1,
        pageSize: Int = 30
    ): KugouCloudResult<KugouDiscoveryPage<KugouArtistSummary>> =
        api.searchArtists(keyword, page, pageSize, account.apiCredential())

    fun searchAlbums(
        keyword: String,
        page: Int = 1,
        pageSize: Int = 30
    ): KugouCloudResult<KugouDiscoveryPage<KugouAlbumSummary>> =
        api.searchAlbums(keyword, page, pageSize, account.apiCredential())

    fun personalFm(
        request: KugouPersonalFmRequest
    ): KugouCloudResult<List<KugouCloudTrack>> =
        api.personalFm(request, account.apiCredential())

    fun songComments(
        mixSongId: String,
        page: Int = 1,
        pageSize: Int = 30
    ): KugouCloudResult<KugouCommentPage> =
        api.songComments(mixSongId, page, pageSize, account.apiCredential())

    fun sendSongComment(
        request: KugouCommentPostRequest,
    ): KugouCloudResult<KugouCommentWriteReceipt> =
        api.sendSongComment(request, account.apiCredential())

    fun replySongComment(
        request: KugouCommentReplyRequest,
    ): KugouCloudResult<KugouCommentWriteReceipt> =
        api.replySongComment(request, account.apiCredential())

    fun deleteSongComment(
        request: KugouCommentDeleteRequest,
    ): KugouCloudResult<KugouCommentWriteReceipt> =
        api.deleteSongComment(request, account.apiCredential())

    /** Read-only identity used to decide whether a delete action is allowed. */
    fun currentUserId(): String? =
        account.apiCredential()?.userId?.takeIf { it.isNotBlank() && it != "0" }

    fun mixedSearch(keyword: String): KugouCloudResult<KugouMixedSearchResult> =
        api.mixedSearch(keyword, account.apiCredential())

    fun rankList(): KugouCloudResult<List<KugouRankSummary>> =
        api.rankList(account.apiCredential())

    fun rankInfo(rankId: String): KugouCloudResult<KugouRankSummary> =
        api.rankInfo(rankId, account.apiCredential())

    fun rankSongs(
        rankId: String,
        page: Int = 1,
        pageSize: Int = 30
    ): KugouCloudResult<KugouDiscoveryPage<KugouCloudTrack>> =
        api.rankSongs(rankId, page, pageSize, account.apiCredential())

    fun newAlbums(
        page: Int = 1,
        pageSize: Int = 30
    ): KugouCloudResult<KugouDiscoveryPage<KugouAlbumSummary>> =
        api.newAlbums(page, pageSize, account.apiCredential())

    fun albumDetail(albumId: String): KugouCloudResult<KugouAlbumSummary> =
        api.albumDetail(albumId, account.apiCredential())

    fun albumSongs(
        albumId: String,
        page: Int = 1,
        pageSize: Int = 30
    ): KugouCloudResult<KugouDiscoveryPage<KugouCloudTrack>> =
        api.albumSongs(albumId, page, pageSize, account.apiCredential())

    fun artistDetail(artistId: String): KugouCloudResult<KugouArtistDetail> =
        api.artistDetail(artistId, account.apiCredential())

    fun artistAlbums(
        artistId: String,
        page: Int = 1,
        pageSize: Int = 30
    ): KugouCloudResult<KugouDiscoveryPage<KugouAlbumSummary>> =
        api.artistAlbums(artistId, page, pageSize, account.apiCredential())

    fun artistSongs(
        artistId: String,
        page: Int = 1,
        pageSize: Int = 30
    ): KugouCloudResult<KugouDiscoveryPage<KugouCloudTrack>> =
        api.artistSongs(artistId, page, pageSize, account.apiCredential())
}
