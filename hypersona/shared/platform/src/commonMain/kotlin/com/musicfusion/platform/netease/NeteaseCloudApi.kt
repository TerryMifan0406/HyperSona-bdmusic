package com.musicfusion.platform.netease

import com.musicfusion.network.HttpHeader
import com.musicfusion.network.HttpRequest
import com.musicfusion.network.HttpTransport
import com.musicfusion.network.HttpUrl
import com.musicfusion.network.JsonParseResult
import com.musicfusion.network.JsonParser
import com.musicfusion.network.JsonValue
import com.musicfusion.network.NetworkClient
import com.musicfusion.network.NetworkResult

class NeteaseTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long? = null,
    val coverUrl: String? = null,
    val fee: Int = 0,
    val albumId: String? = null,
    val artistId: String? = null
) {
    fun safeString(): String =
        "NeteaseTrack(id=$id,titleLength=${title.length},artistLength=${artist.length})"

    override fun toString(): String = safeString()
}

class NeteasePlaylist(
    val id: String,
    val name: String,
    val count: Int,
    val coverUrl: String? = null,
    val isLiked: Boolean = false,
    val description: String? = null,
    val playCount: Int? = null,
    val subscribedCount: Int? = null,
    val updateFrequency: String? = null,
    val updateTime: Long? = null,
    val creatorUserId: String? = null,
    val creatorName: String? = null,
    val subscribed: Boolean? = null
) {
    fun safeString(): String =
        "NeteasePlaylist(id=$id,nameLength=${name.length},count=$count,liked=$isLiked)"

    override fun toString(): String = safeString()
}

class NeteaseChart(
    val id: String,
    val name: String,
    val count: Int,
    val coverUrl: String? = null,
    val updateFrequency: String? = null
) {
    fun safeString(): String =
        "NeteaseChart(id=$id,nameLength=${name.length},count=$count)"

    override fun toString(): String = safeString()
}

class NeteasePlaylistPage(
    val items: List<NeteasePlaylist>,
    val hasMore: Boolean
)

class NeteaseAlbumSummary(
    val id: String,
    val name: String,
    val artist: String,
    val coverUrl: String? = null,
    val publishTime: Long? = null
) {
    fun safeString(): String =
        "NeteaseAlbumSummary(id=$id,nameLength=${name.length},artistLength=${artist.length})"
    override fun toString(): String = safeString()
}

class NeteaseAlbumDetail(
    val id: String,
    val name: String,
    val artist: String,
    val artistId: String? = null,
    val coverUrl: String? = null,
    val publishTime: Long? = null,
    val description: String? = null,
    val tracks: List<NeteaseTrack> = emptyList()
)

class NeteaseArtistSummary(
    val id: String,
    val name: String,
    val alias: String? = null,
    val avatarUrl: String? = null,
    val albumSize: Int? = null,
    val musicSize: Int? = null
)

class NeteaseLyricPayload(
    val lrc: String? = null,
    val translation: String? = null,
    val yrc: String? = null
)

class NeteaseComment(
    val id: String,
    val userName: String,
    val avatarUrl: String?,
    val content: String,
    val time: Long?,
    val likedCount: Int
)

class NeteaseProfile(
    val userId: String,
    val displayName: String?,
    val avatarUrl: String?
) {
    fun safeString(): String =
        "NeteaseProfile(userIdLength=${userId.length},displayNameLength=${displayName?.length ?: 0}," +
            "hasAvatar=${avatarUrl != null})"

    override fun toString(): String = safeString()
}

class NeteaseQualityDetail(
    val level: String,
    val codec: String = "",
    val sampleRate: Int = 0,
    val bits: Int = 0,
    val bitrate: Int = 0
)

class NeteaseTrackUrl(
    val url: String,
    val bitrate: Int? = null,
    val extension: String? = null,
    val quality: String? = null,
    val isTrial: Boolean = false
) {
    fun safeString(): String =
        "NeteaseTrackUrl(bitrate=${bitrate ?: "unknown"},extension=${extension ?: "unknown"}," +
            "quality=${quality ?: "unknown"},trial=$isTrial)"

    override fun toString(): String = safeString()
}

enum class NeteaseCloudFailureKind {
    NETWORK,
    REJECTED,
    UNKNOWN_SHAPE
}

sealed interface NeteaseCloudResult<out T> {
    class Success<T>(val value: T) : NeteaseCloudResult<T>

    class Failure(
        val reason: String,
        val kind: NeteaseCloudFailureKind = NeteaseCloudFailureKind.UNKNOWN_SHAPE
    ) : NeteaseCloudResult<Nothing> {
        override fun toString(): String = "NeteaseCloudResult.Failure(kind=$kind)"
    }

    class NoCredential : NeteaseCloudResult<Nothing> {
        override fun toString(): String = "NeteaseCloudResult.NoCredential"
    }
}

/**
 * Direct WEAPI client for the public community-documented NetEase endpoints.
 * Authentication uses only the user's own MUSIC_U / __csrf Cookie; no private
 * keys or token-signing credentials from any third-party APK are embedded.
 */
class NeteaseCloudApi(
    transport: HttpTransport
) {
    private val client = NetworkClient(transport, MAX_RESPONSE_BYTES)

    internal fun accountProfile(credential: NeteaseCredential): NeteaseCloudResult<NeteaseProfile> {
        val root = when (val result = weapi("w/nuser/account/get", bizJson(credential), credential, true)) {
            is NeteaseCloudResult.Success -> result.value
            is NeteaseCloudResult.Failure -> return result
            is NeteaseCloudResult.NoCredential -> return result
        }
        val data = root.obj("data")
        val profile = root.obj("profile")
            ?: data?.obj("profile")
            ?: data?.obj("data")?.obj("profile")
            ?: return NeteaseCloudResult.Failure("网易云返回未包含登录用户", NeteaseCloudFailureKind.REJECTED)
        val userIdValue = profile.id("userId")
            ?: root.obj("account")?.id("id")
            ?: data?.obj("profile")?.id("userId")
            ?: return NeteaseCloudResult.Failure("网易云返回缺少用户 ID")
        return NeteaseCloudResult.Success(
            NeteaseProfile(
                userId = userIdValue,
                displayName = safeText(profile.str("nickname"), 64),
                avatarUrl = secureImageUrl(profile.str("avatarUrl")),
            )
        )
    }

    internal fun dailyRecommendations(
        credential: NeteaseCredential?
    ): NeteaseCloudResult<List<NeteaseTrack>> {
        val root = when (
            val result = weapi(
                "v3/discovery/recommend/songs",
                bizJson(credential, "\"afresh\":false"),
                credential,
                requireAuth = false
            )
        ) {
            is NeteaseCloudResult.Success -> result.value
            is NeteaseCloudResult.Failure -> return result
            is NeteaseCloudResult.NoCredential -> return result
        }
        val data = root.obj("data")
        val items = data?.arr("dailySongs")
            ?: root.arr("recommend")
            ?: data?.arr("recommend")
            ?: return NeteaseCloudResult.Failure("返回结构未识别（每日推荐）")
        return NeteaseCloudResult.Success(items.values().mapNotNull(::parseTrack))
    }

    internal fun radarPlaylists(
        credential: NeteaseCredential
    ): NeteaseCloudResult<List<NeteasePlaylist>> {
        val root = when (
            val result = weapi(
                "v1/discovery/recommend/resource",
                bizJson(credential),
                credential,
                requireAuth = true
            )
        ) {
            is NeteaseCloudResult.Success -> result.value
            is NeteaseCloudResult.Failure -> return result
            is NeteaseCloudResult.NoCredential -> return result
        }
        val data = root.obj("data")
        val items = root.arr("recommend")
            ?: data?.arr("recommend")
            ?: root.arr("resources")
            ?: data?.arr("resources")
            ?: return NeteaseCloudResult.Failure("返回结构未识别（雷达歌单）")
        return NeteaseCloudResult.Success(items.values().mapNotNull(::parsePlaylist))
    }

    internal fun userPlaylists(
        credential: NeteaseCredential,
        userId: String,
        limit: Int = 100,
        offset: Int = 0
    ): NeteaseCloudResult<NeteasePlaylistPage> {
        if (userId.isBlank()) return NeteaseCloudResult.Failure("网易云登录资料缺少用户 ID")
        val safeLimit = limit.coerceIn(1, 100)
        val safeOffset = offset.coerceAtLeast(0)
        val fields = userPlaylistFields(userId, safeLimit, safeOffset)
        val root = when (
            val result = weapi(
                "user/playlist",
                bizJson(credential, fields),
                credential,
                requireAuth = true
            )
        ) {
            is NeteaseCloudResult.Success -> result.value
            is NeteaseCloudResult.Failure -> return result
            is NeteaseCloudResult.NoCredential -> return result
        }
        val data = root.obj("data")
        val items = root.arr("playlist")
            ?: data?.arr("playlist")
            ?: return NeteaseCloudResult.Failure("返回结构未识别（用户歌单）")
        val more = (root.get("more") as? JsonValue.BooleanValue)?.value
            ?: (data?.get("more") as? JsonValue.BooleanValue)?.value
            ?: (items.size >= safeLimit)
        return NeteaseCloudResult.Success(
            NeteasePlaylistPage(
                items = items.values().mapNotNull { parsePlaylist(it, userId) },
                hasMore = more
            )
        )
    }

    internal fun userPlaylistFields(userId: String, limit: Int, offset: Int): String =
        "\"uid\":${jsonString(userId)},\"limit\":${limit.coerceIn(1, 100)}," +
            "\"offset\":${offset.coerceAtLeast(0)},\"includeVideo\":false"

    internal fun playlistTracks(
        credential: NeteaseCredential?,
        playlistId: String
    ): NeteaseCloudResult<List<NeteaseTrack>> {
        if (playlistId.isBlank()) {
            return NeteaseCloudResult.Failure("歌单 ID 为空")
        }
        val fields = "\"id\":${jsonString(playlistId)},\"n\":100000,\"s\":8"
        val root = when (
            val result = weapi(
                "v6/playlist/detail",
                bizJson(credential, fields),
                credential,
                requireAuth = false
            )
        ) {
            is NeteaseCloudResult.Success -> result.value
            is NeteaseCloudResult.Failure -> return result
            is NeteaseCloudResult.NoCredential -> return result
        }
        val data = root.obj("data")
        val playlist = root.obj("playlist") ?: data?.obj("playlist")
            ?: return NeteaseCloudResult.Failure("返回结构未识别（歌单详情）")
        val tracks = playlist.arr("tracks")?.values().orEmpty().mapNotNull(::parseTrack)
        val trackIds = playlist.arr("trackIds")
            ?.values()
            ?.mapNotNull { (it as? JsonValue.ObjectValue)?.id("id") }
            .orEmpty()
        if (trackIds.isEmpty()) return NeteaseCloudResult.Success(tracks)

        val byId = tracks.associateBy { it.id }.toMutableMap()
        val missingIds = trackIds.distinct().filterNot(byId::containsKey)
        if (missingIds.isNotEmpty()) {
            when (val details = songDetails(credential, missingIds)) {
                is NeteaseCloudResult.Success -> details.value.forEach { byId[it.id] = it }
                is NeteaseCloudResult.Failure -> return details
                is NeteaseCloudResult.NoCredential -> return details
            }
        }
        val unresolved = trackIds.firstOrNull { it !in byId }
        if (unresolved != null) return NeteaseCloudResult.Failure("歌单曲目详情不完整，请刷新重试")
        return NeteaseCloudResult.Success(trackIds.mapNotNull(byId::get))
    }

    internal fun hotCharts(
        credential: NeteaseCredential?
    ): NeteaseCloudResult<List<NeteaseChart>> {
        val root = when (
            val result = weapi(
                "toplist/detail",
                bizJson(credential),
                credential,
                requireAuth = false
            )
        ) {
            is NeteaseCloudResult.Success -> result.value
            is NeteaseCloudResult.Failure -> return result
            is NeteaseCloudResult.NoCredential -> return result
        }
        val data = root.obj("data")
        val items = root.arr("list") ?: data?.arr("list")
            ?: return NeteaseCloudResult.Failure("返回结构未识别（热榜）")
        return NeteaseCloudResult.Success(items.values().mapNotNull(::parseChart))
    }

    internal fun trackUrl(
        credential: NeteaseCredential?,
        trackId: String,
        level: String = "standard"
    ): NeteaseCloudResult<NeteaseTrackUrl> {
        if (trackId.isBlank()) {
            return NeteaseCloudResult.Failure("歌曲 ID 为空")
        }
        val safeLevel = when (level) {
            "standard", "higher", "exhigh", "lossless", "hires",
            "jyeffect", "sky", "dolby", "vivid", "jymaster" -> level
            else -> "standard"
        }
        val encodeType = if (safeLevel == "vivid") "mp3" else "flac"
        val fields = buildString {
            append("\"ids\":").append(jsonString("[$trackId]"))
            append(",\"level\":").append(jsonString(safeLevel))
            append(",\"encodeType\":").append(jsonString(encodeType))
            if (safeLevel == "sky") append(",\"immerseType\":\"c51\"")
        }
        val root = when (
            val result = weapi(
                "song/enhance/player/url/v1",
                bizJson(credential, fields),
                credential,
                requireAuth = false
            )
        ) {
            is NeteaseCloudResult.Success -> result.value
            is NeteaseCloudResult.Failure -> return result
            is NeteaseCloudResult.NoCredential -> return result
        }
        val data = root.arr("data")?.values()?.firstOrNull() as? JsonValue.ObjectValue
            ?: return NeteaseCloudResult.Failure("返回结构未识别（播放地址）")
        val itemCode = data.int("code")
        val url = secureMediaUrl(data.str("url"))
        if (url == null) {
            val reason = when (itemCode) {
                200 -> "该歌曲暂无可用音源"
                -110 -> "该歌曲需要登录或会员权限"
                else -> "暂时无法获取网易云播放地址"
            }
            return NeteaseCloudResult.Failure(reason, NeteaseCloudFailureKind.REJECTED)
        }
        val trial = data.get("freeTrialInfo").let { it != null && it !is JsonValue.NullValue }
        return NeteaseCloudResult.Success(
            NeteaseTrackUrl(
                url = url,
                bitrate = data.long("br")?.toInt(),
                extension = safeText(data.str("type"), 16)?.lowercase(),
                quality = safeText(data.str("level"), 32) ?: safeLevel,
                isTrial = trial
            )
        )
    }

    internal fun searchSongs(
        credential: NeteaseCredential?,
        keyword: String,
        limit: Int = 30,
        offset: Int = 0
    ): NeteaseCloudResult<List<NeteaseTrack>> {
        val root = when (
            val response = cloudSearch(credential, keyword, type = 1, limit = limit, offset = offset)
        ) {
            is NeteaseCloudResult.Success -> response.value
            is NeteaseCloudResult.Failure -> return response
            is NeteaseCloudResult.NoCredential -> return response
        }
        val songs = root.obj("result")?.arr("songs")
            ?: return NeteaseCloudResult.Failure("返回结构未识别（搜索单曲）")
        return NeteaseCloudResult.Success(songs.values().mapNotNull(::parseTrack))
    }

    internal fun searchPlaylists(
        credential: NeteaseCredential?,
        keyword: String,
        limit: Int = 30,
        offset: Int = 0
    ): NeteaseCloudResult<List<NeteasePlaylist>> {
        val root = when (
            val response = cloudSearch(credential, keyword, type = 1000, limit = limit, offset = offset)
        ) {
            is NeteaseCloudResult.Success -> response.value
            is NeteaseCloudResult.Failure -> return response
            is NeteaseCloudResult.NoCredential -> return response
        }
        val items = root.obj("result")?.arr("playlists")
            ?: return NeteaseCloudResult.Failure("返回结构未识别（搜索歌单）")
        return NeteaseCloudResult.Success(items.values().mapNotNull(::parsePlaylist))
    }

    internal fun searchAlbums(
        credential: NeteaseCredential?,
        keyword: String,
        limit: Int = 30,
        offset: Int = 0
    ): NeteaseCloudResult<List<NeteaseAlbumSummary>> {
        val root = when (
            val response = cloudSearch(credential, keyword, type = 10, limit = limit, offset = offset)
        ) {
            is NeteaseCloudResult.Success -> response.value
            is NeteaseCloudResult.Failure -> return response
            is NeteaseCloudResult.NoCredential -> return response
        }
        val items = root.obj("result")?.arr("albums")
            ?: return NeteaseCloudResult.Failure("返回结构未识别（搜索专辑）")
        return NeteaseCloudResult.Success(items.values().mapNotNull(::parseAlbumSummary))
    }

    internal fun searchArtists(
        credential: NeteaseCredential?,
        keyword: String,
        limit: Int = 30,
        offset: Int = 0
    ): NeteaseCloudResult<List<NeteaseArtistSummary>> {
        val root = when (
            val response = cloudSearch(credential, keyword, type = 100, limit = limit, offset = offset)
        ) {
            is NeteaseCloudResult.Success -> response.value
            is NeteaseCloudResult.Failure -> return response
            is NeteaseCloudResult.NoCredential -> return response
        }
        val items = root.obj("result")?.arr("artists")
            ?: return NeteaseCloudResult.Failure("返回结构未识别（搜索歌手）")
        return NeteaseCloudResult.Success(items.values().mapNotNull(::parseArtistSummary))
    }

    internal fun albumDetail(
        credential: NeteaseCredential?,
        albumId: String
    ): NeteaseCloudResult<NeteaseAlbumDetail> {
        if (albumId.isBlank()) return NeteaseCloudResult.Failure("专辑 ID 为空")
        val root = when (
            val response = weapi(
                "v1/album/$albumId",
                bizJson(credential),
                credential,
                requireAuth = false
            )
        ) {
            is NeteaseCloudResult.Success -> response.value
            is NeteaseCloudResult.Failure -> return response
            is NeteaseCloudResult.NoCredential -> return response
        }
        val album = root.obj("album")
            ?: return NeteaseCloudResult.Failure("返回结构未识别（专辑详情）")
        val songs = root.arr("songs")
            ?: album.arr("songs")
            ?: root.obj("data")?.arr("songs")
        return NeteaseCloudResult.Success(
            parseAlbumDetail(
                album = album,
                tracks = songs?.values()?.mapNotNull(::parseTrack).orEmpty()
            )
        )
    }

    internal fun albumSublist(
        credential: NeteaseCredential,
        limit: Int = 30,
        offset: Int = 0
    ): NeteaseCloudResult<List<NeteaseAlbumSummary>> {
        val safeLimit = limit.coerceIn(1, 100)
        val safeOffset = offset.coerceAtLeast(0)
        val root = when (
            val response = weapi(
                "album/sublist",
                bizJson(
                    credential,
                    "\"limit\":$safeLimit,\"offset\":$safeOffset,\"total\":true"
                ),
                credential,
                requireAuth = true
            )
        ) {
            is NeteaseCloudResult.Success -> response.value
            is NeteaseCloudResult.Failure -> return response
            is NeteaseCloudResult.NoCredential -> return response
        }
        val items = root.arr("albums")
            ?: root.arr("data")
            ?: root.obj("data")?.arr("albums")
            ?: return NeteaseCloudResult.Failure("返回结构未识别（收藏专辑）")
        return NeteaseCloudResult.Success(items.values().mapNotNull(::parseAlbumSummary))
    }

    internal fun artistSongs(
        credential: NeteaseCredential?,
        artistId: String,
        limit: Int = 50,
        offset: Int = 0
    ): NeteaseCloudResult<List<NeteaseTrack>> {
        if (artistId.isBlank()) return NeteaseCloudResult.Failure("歌手 ID 为空")
        val safeLimit = limit.coerceIn(1, 100)
        val safeOffset = offset.coerceAtLeast(0)
        val root = when (
            val response = weapi(
                "v1/artist/songs",
                bizJson(
                    credential,
                    "\"id\":${jsonString(artistId)},\"private_cloud\":true,\"work_type\":1," +
                        "\"order\":\"hot\",\"offset\":$safeOffset,\"limit\":$safeLimit"
                ),
                credential,
                requireAuth = false
            )
        ) {
            is NeteaseCloudResult.Success -> response.value
            is NeteaseCloudResult.Failure -> {
                val fallback = weapi(
                    "v1/artist/$artistId",
                    bizJson(credential),
                    credential,
                    requireAuth = false
                )
                if (fallback is NeteaseCloudResult.Success) fallback.value
                else return response
            }
            is NeteaseCloudResult.NoCredential -> return response
        }
        val songs = root.arr("songs")
            ?: root.arr("hotSongs")
            ?: root.obj("data")?.arr("songs")
            ?: return NeteaseCloudResult.Failure("返回结构未识别（歌手歌曲）")
        return NeteaseCloudResult.Success(songs.values().mapNotNull(::parseTrack))
    }

    internal fun personalFm(
        credential: NeteaseCredential?
    ): NeteaseCloudResult<List<NeteaseTrack>> {
        val root = when (
            val response = weapi(
                "v1/radio/get",
                bizJson(credential),
                credential,
                requireAuth = false
            )
        ) {
            is NeteaseCloudResult.Success -> response.value
            is NeteaseCloudResult.Failure -> return response
            is NeteaseCloudResult.NoCredential -> return response
        }
        val items = root.arr("data") ?: root.obj("data")?.arr("data")
            ?: return NeteaseCloudResult.Failure("返回结构未识别（私人漫游）")
        return NeteaseCloudResult.Success(items.values().mapNotNull(::parseTrack))
    }

    internal fun userRecord(
        credential: NeteaseCredential,
        userId: String,
        type: Int = 0
    ): NeteaseCloudResult<List<NeteaseTrack>> {
        val root = when (
            val response = weapi(
                "v1/play/record",
                bizJson(
                    credential,
                    "\"uid\":${jsonString(userId)},\"type\":${if (type == 1) 1 else 0}"
                ),
                credential,
                requireAuth = true
            )
        ) {
            is NeteaseCloudResult.Success -> response.value
            is NeteaseCloudResult.Failure -> return response
            is NeteaseCloudResult.NoCredential -> return response
        }
        val data = root.obj("data")
        val items = if (type == 1) {
            data?.arr("weekData") ?: root.arr("weekData")
        } else {
            data?.arr("allData") ?: root.arr("allData")
        } ?: return NeteaseCloudResult.Failure("返回结构未识别（听歌排行）")
        val tracks = items.values().mapNotNull { value ->
            val obj = value as? JsonValue.ObjectValue ?: return@mapNotNull null
            parseTrack(obj.obj("song") ?: obj)
        }
        return NeteaseCloudResult.Success(tracks)
    }

    internal fun cloudSongs(
        credential: NeteaseCredential,
        limit: Int = 100,
        offset: Int = 0
    ): NeteaseCloudResult<List<NeteaseTrack>> {
        val safeLimit = limit.coerceIn(1, 200)
        val safeOffset = offset.coerceAtLeast(0)
        val root = when (
            val response = weapi(
                "v1/cloud/get",
                bizJson(
                    credential,
                    "\"limit\":$safeLimit,\"offset\":$safeOffset"
                ),
                credential,
                requireAuth = true
            )
        ) {
            is NeteaseCloudResult.Success -> response.value
            is NeteaseCloudResult.Failure -> return response
            is NeteaseCloudResult.NoCredential -> return response
        }
        val data = root.obj("data")
        val items = root.arr("data")
            ?: data?.arr("data")
            ?: data?.arr("songs")
            ?: root.arr("songs")
            ?: return NeteaseCloudResult.Success(emptyList())
        return NeteaseCloudResult.Success(items.values().mapNotNull(::parseCloudTrack))
    }

    internal fun lyrics(
        credential: NeteaseCredential?,
        trackId: String
    ): NeteaseCloudResult<NeteaseLyricPayload> {
        if (trackId.isBlank()) return NeteaseCloudResult.Failure("歌曲 ID 为空")
        val fields = buildString {
            append("\"id\":").append(jsonString(trackId))
            append(",\"cp\":false,\"tv\":0,\"lv\":0,\"rv\":0,\"kv\":0,\"yv\":0,\"ytv\":0,\"yrv\":0")
        }
        val root = when (
            val response = weapi(
                "song/lyric/v1",
                bizJson(credential, fields),
                credential,
                requireAuth = false
            )
        ) {
            is NeteaseCloudResult.Success -> response.value
            is NeteaseCloudResult.Failure -> return response
            is NeteaseCloudResult.NoCredential -> return response
        }
        return NeteaseCloudResult.Success(
            NeteaseLyricPayload(
                lrc = root.obj("lrc")?.str("lyric"),
                translation = root.obj("tlyric")?.str("lyric"),
                yrc = root.obj("yrc")?.str("lyric")
            )
        )
    }

    internal fun comments(
        credential: NeteaseCredential?,
        trackId: String,
        limit: Int = 30,
        offset: Int = 0
    ): NeteaseCloudResult<List<NeteaseComment>> {
        if (trackId.isBlank()) return NeteaseCloudResult.Failure("歌曲 ID 为空")
        val safeLimit = limit.coerceIn(1, 100)
        val safeOffset = offset.coerceAtLeast(0)
        val fields = buildString {
            append("\"rid\":").append(jsonString(trackId))
            append(",\"limit\":$safeLimit,\"offset\":$safeOffset,\"beforeTime\":0")
        }
        val root = when (
            val response = weapi(
                "v1/resource/comments/R_SO_4_$trackId",
                bizJson(credential, fields),
                credential,
                requireAuth = false
            )
        ) {
            is NeteaseCloudResult.Success -> response.value
            is NeteaseCloudResult.Failure -> return response
            is NeteaseCloudResult.NoCredential -> return response
        }
        val hot = root.arr("hotComments")?.values().orEmpty()
        val normal = root.arr("comments")?.values().orEmpty()
        val comments = (hot + normal)
            .mapNotNull(::parseComment)
            .distinctBy { it.id }
        return NeteaseCloudResult.Success(comments)
    }

    internal fun setTrackLiked(
        credential: NeteaseCredential,
        trackId: String,
        liked: Boolean
    ): NeteaseCloudResult<Unit> {
        val fields = buildString {
            append("\"alg\":\"itembased\",\"trackId\":").append(jsonString(trackId))
            append(",\"like\":${if (liked) "true" else "false"},\"time\":\"3\"")
        }
        return when (
            val response = weapi(
                "radio/like",
                bizJson(credential, fields),
                credential,
                requireAuth = true
            )
        ) {
            is NeteaseCloudResult.Success -> NeteaseCloudResult.Success(Unit)
            is NeteaseCloudResult.Failure -> response
            is NeteaseCloudResult.NoCredential -> response
        }
    }

    internal fun setPlaylistSubscribed(
        credential: NeteaseCredential,
        playlistId: String,
        subscribed: Boolean
    ): NeteaseCloudResult<Unit> {
        if (playlistId.isBlank()) return NeteaseCloudResult.Failure("歌单 ID 为空")
        val path = if (subscribed) "playlist/subscribe" else "playlist/unsubscribe"
        return mutation(path, "\"id\":${jsonString(playlistId)}", credential)
    }

    /** Add a single song to one of the signed-in account's netease playlists. */
    internal fun addTrackToPlaylist(
        credential: NeteaseCredential,
        playlistId: String,
        trackId: String
    ): NeteaseCloudResult<Unit> {
        val pid = playlistId.trim()
        val tid = trackId.trim()
        if (pid.isBlank()) return NeteaseCloudResult.Failure("歌单 ID 为空")
        if (tid.isBlank()) return NeteaseCloudResult.Failure("歌曲 ID 为空")
        val fields = "\"op\":\"add\",\"pid\":${jsonString(pid)}," +
            "\"trackIds\":${jsonString("[$tid]")},\"imme\":\"true\""
        return mutation("playlist/manipulate/tracks", fields, credential)
    }

    /** Remove one or more songs from a netease playlist owned by the signed-in account. */
    internal fun removeTracksFromPlaylist(
        credential: NeteaseCredential,
        playlistId: String,
        trackIds: List<String>
    ): NeteaseCloudResult<Unit> {
        val pid = playlistId.trim()
        val ids = trackIds.map(String::trim).filter(String::isNotBlank).distinct()
        if (pid.isBlank()) return NeteaseCloudResult.Failure("歌单 ID 为空")
        if (ids.isEmpty()) return NeteaseCloudResult.Failure("没有可删除的歌曲")
        val array = ids.joinToString(",", "[", "]") { jsonString(it) }
        val fields = "\"op\":\"del\",\"pid\":${jsonString(pid)}," +
            "\"trackIds\":${jsonString(array)}"
        return mutation("playlist/manipulate/tracks", fields, credential)
    }

    internal fun setAlbumSubscribed(
        credential: NeteaseCredential,
        albumId: String,
        subscribed: Boolean
    ): NeteaseCloudResult<Unit> {
        if (albumId.isBlank()) return NeteaseCloudResult.Failure("专辑 ID 为空")
        val path = if (subscribed) "album/sub" else "album/unsub"
        return mutation(path, "\"id\":${jsonString(albumId)}", credential)
    }

    internal fun setArtistSubscribed(
        credential: NeteaseCredential,
        artistId: String,
        subscribed: Boolean
    ): NeteaseCloudResult<Unit> {
        if (artistId.isBlank()) return NeteaseCloudResult.Failure("歌手 ID 为空")
        val path = if (subscribed) "artist/sub" else "artist/unsub"
        val fields = "\"artistId\":${jsonString(artistId)},\"artistIds\":${jsonString("[$artistId]")}"
        return mutation(path, fields, credential)
    }

    private fun cloudSearch(
        credential: NeteaseCredential?,
        keyword: String,
        type: Int,
        limit: Int,
        offset: Int
    ): NeteaseCloudResult<JsonValue.ObjectValue> {
        if (keyword.isBlank()) return NeteaseCloudResult.Failure("搜索关键词为空")
        val safeLimit = limit.coerceIn(1, 100)
        val safeOffset = offset.coerceAtLeast(0)
        val fields = buildString {
            append("\"s\":").append(jsonString(keyword.trim()))
            append(",\"type\":$type,\"limit\":$safeLimit,\"offset\":$safeOffset,\"total\":true")
        }
        return weapi(
            "cloudsearch/pc",
            bizJson(credential, fields),
            credential,
            requireAuth = false
        )
    }

    private fun mutation(
        path: String,
        fields: String,
        credential: NeteaseCredential
    ): NeteaseCloudResult<Unit> {
        return when (
            val response = weapi(
                path,
                bizJson(credential, fields),
                credential,
                requireAuth = true
            )
        ) {
            is NeteaseCloudResult.Success -> NeteaseCloudResult.Success(Unit)
            is NeteaseCloudResult.Failure -> response
            is NeteaseCloudResult.NoCredential -> response
        }
    }

    internal fun songDetails(
        credential: NeteaseCredential?,
        ids: List<String>
    ): NeteaseCloudResult<List<NeteaseTrack>> {
        val result = mutableListOf<NeteaseTrack>()
        for (chunk in ids.chunked(200)) {
            val c = chunk.joinToString(",", "[", "]") { "{\"id\":${jsonString(it)}}" }
            val root = when (
                val response = weapi(
                    "v3/song/detail",
                    bizJson(credential, "\"c\":${jsonString(c)}"),
                    credential,
                    requireAuth = false
                )
            ) {
                is NeteaseCloudResult.Success -> response.value
                is NeteaseCloudResult.Failure -> return response
                is NeteaseCloudResult.NoCredential -> return response
            }
            val songs = root.arr("songs")
                ?: root.obj("data")?.arr("songs")
                ?: return NeteaseCloudResult.Failure("返回结构未识别（歌曲详情）")
            result += songs.values().mapNotNull(::parseTrack)
        }
        return NeteaseCloudResult.Success(result)
    }

    internal fun songQualityDetails(
        credential: NeteaseCredential?,
        trackId: String
    ): NeteaseCloudResult<List<NeteaseQualityDetail>> {
        if (trackId.isBlank()) return NeteaseCloudResult.Failure("歌曲 ID 为空")
        val root = when (
            val result = weapi(
                "song/music/detail/get",
                bizJson(credential, "\"songId\":${jsonString(trackId)}"),
                credential,
                requireAuth = false
            )
        ) {
            is NeteaseCloudResult.Success -> result.value
            is NeteaseCloudResult.Failure -> return result
            is NeteaseCloudResult.NoCredential -> return result
        }
        return NeteaseCloudResult.Success(parseQualityDetails(root))
    }

    private fun parseQualityDetails(root: JsonValue.ObjectValue): List<NeteaseQualityDetail> {
        val data = root.obj("data") ?: root.arr("data")?.values()?.firstOrNull() as? JsonValue.ObjectValue
        val containers = listOfNotNull(data, root)
        val keys = listOf(
            "standard" to listOf("l", "standard"),
            "higher" to listOf("m", "higher"),
            "exhigh" to listOf("h", "exhigh"),
            "lossless" to listOf("sq", "lossless"),
            "hires" to listOf("hr", "hires"),
            "jyeffect" to listOf("je", "jyeffect"),
            "sky" to listOf("sk", "sky"),
            "dolby" to listOf("db", "dolby"),
            "vivid" to listOf("vi", "vivid"),
            "jymaster" to listOf("jm", "jymaster")
        )
        fun parse(level: String, info: JsonValue.ObjectValue): NeteaseQualityDetail =
            NeteaseQualityDetail(
                level = level,
                codec = (info.str("type") ?: info.str("format")).orEmpty().uppercase(),
                sampleRate = info.int("sr") ?: info.int("sampleRate") ?: 0,
                bits = info.int("bitDepth") ?: info.int("bits") ?: 0,
                bitrate = info.int("br") ?: info.int("bitrate") ?: 0
            )
        val result = mutableListOf<NeteaseQualityDetail>()
        for ((level, aliases) in keys) {
            var info: JsonValue.ObjectValue? = null
            for (container in containers) {
                for (alias in aliases) {
                    info = container.obj(alias)
                    if (info != null) break
                }
                if (info != null) break
            }
            if (info != null) result += parse(level, info)
        }
        if (result.isEmpty()) {
            val array = root.arr("qualities") ?: data?.arr("qualities")
            array?.values()?.forEach { value ->
                val obj = value as? JsonValue.ObjectValue ?: return@forEach
                val level = (obj.str("level") ?: obj.str("quality")).orEmpty().lowercase()
                val names = keys.firstOrNull { it.first == level || level in it.second }?.first
                if (names != null) result += parse(names, obj)
            }
        }
        if (result.isEmpty()) {
            val single = listOfNotNull(data, root).firstOrNull {
                it.str("level") != null || it.str("quality") != null
            }
            val level = (single?.str("level") ?: single?.str("quality")).orEmpty().lowercase()
            val names = keys.firstOrNull { it.first == level || level in it.second }?.first
            if (single != null && names != null) result += parse(names, single)
        }
        return result
    }

    private fun weapi(
        path: String,
        json: String,
        credential: NeteaseCredential?,
        requireAuth: Boolean
    ): NeteaseCloudResult<JsonValue.ObjectValue> {
        if (requireAuth && credential?.musicU == null) return NeteaseCloudResult.NoCredential()
        val payload = try {
            neteaseWeapiEncrypt(json)
        } catch (_: Exception) {
            return NeteaseCloudResult.Failure("请求加密失败")
        }
        val body = "params=${percentEncode(payload.params)}&encSecKey=${payload.encSecKey}"
        val headers = listOf(
            HttpHeader.of("Referer", "https://music.163.com/"),
            HttpHeader.of("User-Agent", WEB_USER_AGENT),
            HttpHeader.of("Cookie", credential?.cookieHeader() ?: ANONYMOUS_COOKIE),
        )
        val request = HttpRequest.post(
            HttpUrl.https(HOST, "/weapi/$path"),
            headers,
            body.encodeToByteArray(),
            "application/x-www-form-urlencoded",
            expectedResponseContentType = null
        )
        val response = try {
            client.execute(request)
        } catch (_: Exception) {
            return NeteaseCloudResult.Failure("网络不可用", NeteaseCloudFailureKind.NETWORK)
        }
        if (response !is NetworkResult.Success) {
            return NeteaseCloudResult.Failure("网络不可用", NeteaseCloudFailureKind.NETWORK)
        }
        val parsed = JsonParser.parse(
            response.value.bodyBytes().decodeToString(),
            MAX_RESPONSE_BYTES
        )
        val root = (parsed as? JsonParseResult.Success)?.value as? JsonValue.ObjectValue
            ?: return NeteaseCloudResult.Failure("网易云返回内容无法解析")
        val code = root.int("code")
        if (code != 200) {
            val reason = when (code) {
                301, -460 -> "网易云登录态无效或已过期"
                else -> "网易云接口拒绝请求（code=${code ?: "unknown"}）"
            }
            return NeteaseCloudResult.Failure(reason, NeteaseCloudFailureKind.REJECTED)
        }
        return NeteaseCloudResult.Success(root)
    }

    private fun bizJson(
        credential: NeteaseCredential?,
        extra: String? = null
    ): String {
        val csrf = jsonString(credential?.csrf.orEmpty())
        return if (extra.isNullOrBlank()) {
            "{\"csrf_token\":$csrf}"
        } else {
            "{\"csrf_token\":$csrf,$extra}"
        }
    }

    private fun parseTrack(value: JsonValue): NeteaseTrack? {
        val obj = value as? JsonValue.ObjectValue ?: return null
        val id = obj.id("id") ?: return null
        val title = safeText(obj.str("name"), 256) ?: return null
        val artistArray = obj.arr("ar") ?: obj.arr("artists")
        val artist = artistArray
            ?.values()
            ?.mapNotNull { (it as? JsonValue.ObjectValue)?.str("name") }
            ?.filter { it.isNotBlank() }
            ?.joinToString(" / ")
            .orEmpty()
        val albumObj = obj.obj("al") ?: obj.obj("album")
        val album = safeText(albumObj?.str("name"), 256).orEmpty()
        val cover = secureImageUrl(
            albumObj?.str("picUrl") ?: albumObj?.str("blurPicUrl")
        )
        val albumId = albumObj?.id("id")
        val artistId = artistArray?.values()
            ?.firstOrNull()
            ?.let { (it as? JsonValue.ObjectValue)?.id("id") }
        val duration = obj.long("dt")?.takeIf { it > 0 }
            ?: obj.long("duration")?.takeIf { it > 0 }
        return NeteaseTrack(
            id = id,
            title = title,
            artist = sanitize(artist),
            album = album,
            durationMs = duration,
            coverUrl = cover,
            fee = obj.int("fee") ?: 0,
            albumId = albumId,
            artistId = artistId
        )
    }

    private fun parsePlaylist(value: JsonValue, ownerUserId: String? = null): NeteasePlaylist? {
        val obj = value as? JsonValue.ObjectValue ?: return null
        val id = obj.id("id") ?: return null
        val name = safeText(obj.str("name"), 256) ?: return null
        val count = obj.int("trackCount")
            ?: obj.int("count")
            ?: obj.int("songCount")
            ?: 0
        val cover = secureImageUrl(obj.str("coverImgUrl") ?: obj.str("picUrl"))
        val specialType = obj.int("specialType")
        val creator = obj.obj("creator")
        val creatorUserId = creator?.id("userId")
        val ownedByCurrentUser = !ownerUserId.isNullOrBlank() && creatorUserId == ownerUserId
        val isLiked = ownedByCurrentUser && (
            specialType == 5 || name == "我喜欢的音乐" || name == "喜欢的音乐"
        )
        return NeteasePlaylist(
            id = id,
            name = name,
            count = count.coerceAtLeast(0),
            coverUrl = cover,
            isLiked = isLiked,
            description = safeText(obj.str("description"), 2000),
            playCount = obj.int("playCount"),
            subscribedCount = obj.int("subscribedCount"),
            updateFrequency = safeText(obj.str("updateFrequency"), 64),
            updateTime = obj.long("updateTime"),
            creatorUserId = creatorUserId,
            creatorName = safeText(creator?.str("nickname"), 128),
            subscribed = (obj.get("subscribed") as? JsonValue.BooleanValue)?.value
        )
    }

    private fun parseChart(value: JsonValue): NeteaseChart? {
        val obj = value as? JsonValue.ObjectValue ?: return null
        val id = obj.id("id") ?: return null
        val name = safeText(obj.str("name"), 128) ?: return null
        return NeteaseChart(
            id = id,
            name = name,
            count = (obj.int("trackCount") ?: 0).coerceAtLeast(0),
            coverUrl = secureImageUrl(obj.str("coverImgUrl")),
            updateFrequency = safeText(obj.str("updateFrequency"), 64)
        )
    }

    private fun parseAlbumSummary(value: JsonValue): NeteaseAlbumSummary? {
        val obj = value as? JsonValue.ObjectValue ?: return null
        val id = obj.id("id") ?: return null
        val name = safeText(obj.str("name"), 256) ?: return null
        val artist = obj.obj("artist")?.str("name")
            ?: obj.arr("artists")
                ?.values()
                ?.mapNotNull { (it as? JsonValue.ObjectValue)?.str("name") }
                ?.joinToString(" / ")
                .orEmpty()
        return NeteaseAlbumSummary(
            id = id,
            name = name,
            artist = sanitize(artist),
            coverUrl = secureImageUrl(obj.str("picUrl") ?: obj.str("coverImgUrl")),
            publishTime = obj.long("publishTime")
        )
    }

    private fun parseAlbumDetail(
        album: JsonValue.ObjectValue,
        tracks: List<NeteaseTrack>
    ): NeteaseAlbumDetail {
        val artistObj = album.obj("artist")
        val artist = artistObj?.str("name")
            ?: album.arr("artists")
                ?.values()
                ?.mapNotNull { (it as? JsonValue.ObjectValue)?.str("name") }
                ?.joinToString(" / ")
                .orEmpty()
        return NeteaseAlbumDetail(
            id = album.id("id") ?: "",
            name = safeText(album.str("name"), 256).orEmpty(),
            artist = sanitize(artist),
            artistId = artistObj?.id("id") ?: album.obj("artist")?.id("id"),
            coverUrl = secureImageUrl(album.str("picUrl") ?: album.str("blurPicUrl")),
            publishTime = album.long("publishTime"),
            description = safeText(album.str("description"), 2000),
            tracks = tracks
        )
    }

    private fun parseArtistSummary(value: JsonValue): NeteaseArtistSummary? {
        val obj = value as? JsonValue.ObjectValue ?: return null
        val id = obj.id("id") ?: return null
        val name = safeText(obj.str("name"), 128) ?: return null
        val alias = obj.str("alias")
            ?: obj.arr("alias")
                ?.values()
                ?.mapNotNull { (it as? JsonValue.StringValue)?.value() }
                ?.joinToString(" / ")
        return NeteaseArtistSummary(
            id = id,
            name = name,
            alias = safeText(alias, 128),
            avatarUrl = secureImageUrl(obj.str("picUrl") ?: obj.str("img1v1Url")),
            albumSize = obj.int("albumSize"),
            musicSize = obj.int("musicSize")
        )
    }

    private fun parseCloudTrack(value: JsonValue): NeteaseTrack? {
        val obj = value as? JsonValue.ObjectValue ?: return null
        val nested = obj.obj("simpleSong") ?: obj.obj("song") ?: obj.obj("songInfo")
        if (nested != null) {
            parseTrack(nested)?.let { return it }
        }
        val id = obj.id("songId")
            ?: obj.id("id")
            ?: obj.id("fileId")
            ?: return null
        val title = safeText(
            obj.str("songName") ?: obj.str("name") ?: obj.str("fileName"),
            256
        ) ?: return null
        val artist = obj.str("artist")
            ?: obj.str("artistName")
            ?: obj.str("ar")
            ?: ""
        val album = obj.str("album")
            ?: obj.str("albumName")
            ?: ""
        val artistId = (obj.arr("ar") ?: obj.arr("artists"))
            ?.values()
            ?.firstOrNull()
            ?.let { (it as? JsonValue.ObjectValue)?.id("id") }
        return NeteaseTrack(
            id = id,
            title = title,
            artist = sanitize(artist),
            album = sanitize(album),
            durationMs = obj.long("duration") ?: obj.long("durationMs"),
            coverUrl = secureImageUrl(
                obj.str("cover") ?: obj.str("albumPic") ?: obj.str("picUrl")
            ),
            fee = obj.int("fee") ?: 0,
            albumId = obj.id("albumId"),
            artistId = artistId
        )
    }

    private fun parseComment(value: JsonValue): NeteaseComment? {
        val obj = value as? JsonValue.ObjectValue ?: return null
        val id = obj.id("commentId") ?: obj.id("id") ?: return null
        val content = safeText(obj.str("content"), 2000) ?: return null
        val user = obj.obj("user")
        return NeteaseComment(
            id = id,
            userName = safeText(user?.str("nickname"), 128) ?: "网易云用户",
            avatarUrl = secureImageUrl(user?.str("avatarUrl")),
            content = content,
            time = obj.long("time"),
            likedCount = (obj.int("likedCount") ?: 0).coerceAtLeast(0)
        )
    }

    private fun sanitize(value: String): String =
        value.filterNot { it.isISOControl() }.trim()

    private fun safeText(value: String?, maxLength: Int): String? =
        value
            ?.filterNot { it.isISOControl() }
            ?.trim()
            ?.take(maxLength)
            ?.takeIf { it.isNotEmpty() }

    private fun secureImageUrl(value: String?): String? {
        val trimmed = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return when {
            trimmed.startsWith("https://") -> trimmed
            trimmed.startsWith("http://") -> trimmed.replaceFirst("http://", "https://")
            trimmed.startsWith("//") -> "https:$trimmed"
            else -> null
        }
    }

    private fun secureMediaUrl(value: String?): String? {
        val trimmed = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return when {
            trimmed.startsWith("https://") -> trimmed
            trimmed.startsWith("http://") -> trimmed.replaceFirst("http://", "https://")
            else -> null
        }
    }

    private fun jsonString(value: String): String = buildString {
        append('"')
        for (char in value) {
            when (char) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> {
                    if (char.code < 0x20) {
                        append("\\u")
                        append(char.code.toString(16).padStart(4, '0'))
                    } else {
                        append(char)
                    }
                }
            }
        }
        append('"')
    }

    private fun percentEncode(value: String): String {
        val bytes = value.encodeToByteArray()
        val out = StringBuilder()
        for (byte in bytes) {
            val code = byte.toInt() and 0xFF
            val char = code.toChar()
            if (char.isLetterOrDigit() || char in "-._~") {
                out.append(char)
            } else {
                out.append('%')
                out.append(HEX[code ushr 4])
                out.append(HEX[code and 0x0F])
            }
        }
        return out.toString()
    }

    private companion object {
        const val HOST = "music.163.com"
        const val MAX_RESPONSE_BYTES = 4 * 1024 * 1024
        const val WEB_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
        const val ANONYMOUS_COOKIE =
            "os=pc; appver=3.1.17.204416; osver=Microsoft-Windows-10-Professional-build-19045-64bit; " +
                "channel=netease; __remember_me=true; ntes_kaola_ad=1; WEVNSM=1.0.0"
        const val HEX = "0123456789ABCDEF"
    }
}

private fun JsonValue.ObjectValue.obj(name: String): JsonValue.ObjectValue? =
    get(name) as? JsonValue.ObjectValue

private fun JsonValue.ObjectValue.arr(name: String): JsonValue.ArrayValue? =
    get(name) as? JsonValue.ArrayValue

private fun JsonValue.ObjectValue.str(name: String): String? =
    (get(name) as? JsonValue.StringValue)?.value()

private fun JsonValue.ObjectValue.int(name: String): Int? =
    (get(name) as? JsonValue.NumberValue)?.value?.toInt()

private fun JsonValue.ObjectValue.long(name: String): Long? =
    (get(name) as? JsonValue.NumberValue)?.value?.toLong()

private fun JsonValue.ObjectValue.id(name: String): String? {
    return when (val value = get(name)) {
        is JsonValue.StringValue -> value.value().takeIf { it.isNotBlank() }
        is JsonValue.NumberValue -> value.value.toLong().toString()
        else -> null
    }
}
