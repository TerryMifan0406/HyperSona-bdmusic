package com.musicfusion.platform.kugou

class KugouDiscoveryPage<T>(
    val items: List<T>,
    val page: Int = 1,
    val pageSize: Int = items.size,
    val total: Int = items.size
) {
    fun safeString(): String =
        "KugouDiscoveryPage(items=${items.size},page=$page,pageSize=$pageSize,total=$total)"

    override fun toString(): String = safeString()
}

class KugouSearchSuggestions(
    val keyword: String,
    val items: List<String>
) {
    fun safeString(): String =
        "KugouSearchSuggestions(keywordLength=${keyword.length},items=${items.size})"

    override fun toString(): String = safeString()
}

class KugouMixedSearchResult(
    val correctedKeyword: String?,
    val songs: List<KugouCloudTrack>,
    val albums: List<KugouAlbumSummary>,
    val artists: List<KugouArtistSummary>,
    val playlists: List<KugouCloudPlaylist>
) {
    fun safeString(): String =
        "KugouMixedSearchResult(songs=${songs.size},albums=${albums.size}," +
            "artists=${artists.size},playlists=${playlists.size})"

    override fun toString(): String = safeString()
}

class KugouRankSummary(
    val id: String,
    val name: String,
    val coverUrl: String? = null,
    val playCount: Long? = null,
    val updateCycleSeconds: Int? = null
) {
    fun safeString(): String =
        "KugouRankSummary(idLength=${id.length},nameLength=${name.length})"

    override fun toString(): String = safeString()
}

class KugouAlbumSummary(
    val id: String,
    val name: String,
    val artist: String = "",
    val coverUrl: String? = null,
    val publishTime: String? = null,
    val songCount: Int = 0
) {
    fun safeString(): String =
        "KugouAlbumSummary(idLength=${id.length},nameLength=${name.length}," +
            "artistLength=${artist.length},songCount=$songCount)"

    override fun toString(): String = safeString()
}

class KugouArtistSummary(
    val id: String,
    val name: String,
    val coverUrl: String? = null,
    val followers: Long? = null,
    val songCount: Int? = null,
    val albumCount: Int? = null
) {
    fun safeString(): String =
        "KugouArtistSummary(idLength=${id.length},nameLength=${name.length})"

    override fun toString(): String = safeString()
}

class KugouArtistDetail(
    val id: String,
    val name: String,
    val coverUrl: String? = null,
    val intro: String? = null,
    val followers: Long? = null,
    val songCount: Int? = null,
    val albumCount: Int? = null
) {
    fun safeString(): String =
        "KugouArtistDetail(idLength=${id.length},nameLength=${name.length}," +
            "introLength=${intro?.length ?: 0})"

    override fun toString(): String = safeString()
}
