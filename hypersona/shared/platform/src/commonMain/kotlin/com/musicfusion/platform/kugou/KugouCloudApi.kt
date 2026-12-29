package com.musicfusion.platform.kugou

import com.musicfusion.network.HttpHeader
import com.musicfusion.network.HttpRequest
import com.musicfusion.network.HttpTransport
import com.musicfusion.network.HttpUrl
import com.musicfusion.network.JsonParseResult
import com.musicfusion.network.JsonParser
import com.musicfusion.network.JsonValue
import com.musicfusion.network.NetworkClient
import com.musicfusion.network.NetworkResult

/** One cloud track as returned by the daily-recommendation endpoint. */
/** Kugou filenames/display names often keep the source file extension; never show it as a song title. */
internal fun stripKugouAudioExtension(value: String): String =
    value.replace(
        Regex("\\.(mp3|flac|wav|ape|m4a|ogg|aac|wma|opus|alac|aiff?)$", RegexOption.IGNORE_CASE),
        "",
    ).trim()

class KugouCloudTrack(
    val title: String,
    val artist: String,
    val hash: String?,
    val albumAudioId: String?,
    val album: String = "",
    val albumId: String? = null,
    val durationMs: Long? = null,
    val coverUrl: String? = null,
    val privilege: Int = 0,
    val payType: Int = 0,
    val artistId: String? = null,
    val songId: String? = null,
    val curMark: String? = null,
    /** Record id inside a playlist; it is distinct from the song hash. */
    val fileId: String? = null,
) {
    fun safeString(): String = "KugouCloudTrack(titleLength=${title.length},artistLength=${artist.length})"
    override fun toString(): String = safeString()
}

/** One cloud playlist owned by / followed by the account. */
class KugouCloudPlaylist(
    val name: String,
    val count: Int,
    val listId: String?,
    val globalCollectionId: String?,
    val coverUrl: String?,
    /** Kugou marks the account's built-in favorites list with is_def=2, even if renamed. */
    val isDefaultFavorite: Boolean = false,
) {
    fun safeString(): String =
        "KugouCloudPlaylist(nameLength=${name.length},count=$count,isDefaultFavorite=$isDefaultFavorite)"
    override fun toString(): String = safeString()
}

class KugouCloudPlaylistPage(
    val items: List<KugouCloudPlaylist>,
    val total: Int,
    val page: Int,
    val pageSize: Int,
) {
    fun safeString(): String =
        "KugouCloudPlaylistPage(items=${items.size},total=$total,page=$page,pageSize=$pageSize)"

    override fun toString(): String = safeString()
}

class KugouCloudProfile(
    val displayName: String?,
    val avatarUrl: String?,
) {
    fun safeString(): String =
        "KugouCloudProfile(displayNameLength=${displayName?.length ?: 0},hasAvatar=${avatarUrl != null})"

    override fun toString(): String = safeString()
}

/**
 * Resolved CDN source for one cloud track. The signed CDN URL is intentionally
 * not exposed by [toString]/[safeString].
 */
class KugouCloudTrackUrl(
    val url: String,
    val bitrate: Int? = null,
    val extension: String? = null,
    val quality: String? = null,
    val resolver: String? = null,
    val isTrial: Boolean = false,
) {
    fun safeString(): String =
        "KugouCloudTrackUrl(bitrate=${bitrate ?: "unknown"},extension=${extension ?: "unknown"}," +
            "quality=${quality ?: "unknown"},resolver=${resolver ?: "unknown"}," +
            "isTrial=$isTrial)"

    override fun toString(): String = safeString()
}

enum class KugouCloudFailureKind {
    /** Transport / timeout / TLS: retryable. */
    NETWORK,

    /** The server answered but refused the credential. */
    REJECTED,

    /** The server answered 200 with a shape this client cannot read. */
    UNKNOWN_SHAPE
}

sealed interface KugouCloudResult<out T> {
    class Success<T>(val value: T) : KugouCloudResult<T>

    /** Safe, user-facing reason. Never contains tokens, urls or raw bodies. */
    class Failure(
        val reason: String,
        val kind: KugouCloudFailureKind = KugouCloudFailureKind.UNKNOWN_SHAPE
    ) : KugouCloudResult<Nothing> {
        override fun toString(): String = "KugouCloudResult.Failure(kind=$kind)"
    }

    class NoCredential : KugouCloudResult<Nothing>
}

/**
 * Kugou cloud API for the signed endpoints that this client can
 * currently prove:
 *
 * - daily recommendation: POST `https://gateway.kugou.com/everyday_song_recommend`
 * - owned playlists:      POST `https://gateway.kugou.com/v7/get_all_list`
 *
 * Contracts: md3Music `modules/everyday.rs::handle_recommend_songs` and
 * `modules/user.rs::handle_playlist` (AGPL-3.0). Third-party evidence, so every
 * response is parsed defensively and an unexpected shape fails closed instead
 * of fabricating an empty list.
 */
class KugouCloudApi(
    transport: HttpTransport,
    private val identity: KugouQrClientIdentity = KugouQrClientIdentity.DOCUMENTED,
    private val clock: KugouClock = SystemKugouClock
) {
    private val client = NetworkClient(transport, MAX_RESPONSE_BYTES)

    fun dailyRecommendations(credential: KugouApiCredential): KugouCloudResult<List<KugouCloudTrack>> {
        val body = buildString {
            append("{\"platform\":\"android\",\"userid\":\"")
            append(jsonEscape(credential.userId))
            append("\"}")
        }
        val params = baseParams(credential) + mapOf(
            "appid" to identity.pollAppId.toString(),
            "clientver" to identity.clientVer.toString()
        )
        val root = execute("POST", "/everyday_song_recommend", params, body, credential, DAILY_ROUTE)
            ?: return KugouCloudResult.Failure("网络不可用", KugouCloudFailureKind.NETWORK)
        val status = root.int("status")
        if (status != null && status != 1) {
            return KugouCloudResult.Failure("酷狗拒绝了该凭证", KugouCloudFailureKind.REJECTED)
        }
        val items = extractArray(root, TRACK_KEYS)
            ?: return KugouCloudResult.Failure("返回结构未识别（每日推荐）")
        return KugouCloudResult.Success(items.mapNotNull(::toTrack))
    }

    fun playlistPage(
        credential: KugouApiCredential,
        page: Int = 1,
        pageSize: Int = 30,
    ): KugouCloudResult<KugouCloudPlaylistPage> {
        val safePage = page.coerceAtLeast(1)
        val safePageSize = pageSize.coerceIn(1, 100)
        val body = buildString {
            append("{\"userid\":\""); append(jsonEscape(credential.userId))
            append("\",\"token\":\""); append(jsonEscape(credential.token))
            append("\",\"total_ver\":979,\"type\":2,\"page\":")
            append(safePage)
            append(",\"pagesize\":")
            append(safePageSize)
            append('}')
        }
        val params = baseParams(credential) + mapOf(
            "plat" to "1",
            "appid" to identity.pollAppId.toString(),
            "clientver" to identity.clientVer.toString()
        )
        val root = execute("POST", "/v7/get_all_list", params, body, credential, PLAYLIST_ROUTE)
            ?: return KugouCloudResult.Failure("网络不可用", KugouCloudFailureKind.NETWORK)
        val status = root.int("status")
        if (status != null && status != 1) {
            return KugouCloudResult.Failure("酷狗拒绝了该凭证", KugouCloudFailureKind.REJECTED)
        }
        val items = extractArray(root, PLAYLIST_KEYS)
            ?: return KugouCloudResult.Failure("返回结构未识别（歌单）")
        val mapped = items.mapNotNull(::toPlaylist)
        val data = root.get("data") as? JsonValue.ObjectValue
        val declaredTotal = data?.int("total")
            ?: data?.int("count")
            ?: root.int("total")
            ?: root.int("count")
        val estimatedTotal = declaredTotal ?: if (mapped.size >= safePageSize) {
            mapped.size + 1
        } else {
            mapped.size
        }
        return KugouCloudResult.Success(
            KugouCloudPlaylistPage(
                items = mapped,
                total = maxOf(estimatedTotal, mapped.size),
                page = safePage,
                pageSize = safePageSize,
            )
        )
    }

    fun playlists(
        credential: KugouApiCredential,
        page: Int = 1,
        pageSize: Int = 30,
    ): KugouCloudResult<List<KugouCloudPlaylist>> =
        when (val result = playlistPage(credential, page, pageSize)) {
            is KugouCloudResult.Success -> KugouCloudResult.Success(result.value.items)
            is KugouCloudResult.Failure -> result
            is KugouCloudResult.NoCredential -> result
    }

    /**
     * Add one song to an account-owned playlist through the same cloudlist v6
     * endpoint the embedded MD3 Rust core uses. The old gateway GET alias
     * (`/playlist/tracks/add`) often fails with 404/empty responses, which used
     * to surface only as a misleading "网络不可用" error after the bridge failed.
     */
    fun addPlaylistTrack(
        credential: KugouApiCredential,
        listId: String,
        track: KugouCloudTrack,
    ): KugouCloudResult<Unit> {
        val safeListId = listId.trim()
        val hash = track.hash?.trim().orEmpty()
        if (safeListId.isBlank() || safeListId == "0" || hash.isBlank()) {
            return KugouCloudResult.Failure("歌单或歌曲标识无效", KugouCloudFailureKind.UNKNOWN_SHAPE)
        }
        val userId = credential.userId.filter(Char::isDigit).ifBlank { "0" }
        val title = track.title.replace('|', ' ').replace(',', ' ')
        val albumId = track.albumId?.trim()?.toLongOrNull() ?: 0L
        val mixSongId = track.albumAudioId?.trim()?.toLongOrNull() ?: 0L
        val body = buildString {
            append("{\"userid\":").append(userId)
            append(",\"token\":\"").append(jsonEscape(credential.token))
            append("\",\"listid\":\"").append(jsonEscape(safeListId))
            append("\",\"list_ver\":0,\"type\":0,\"slow_upload\":1,\"scene\":\"false;null\",\"data\":[{")
            append("\"number\":1,\"name\":\"").append(jsonEscape(title))
            append("\",\"hash\":\"").append(jsonEscape(hash))
            append("\",\"size\":0,\"sort\":0,\"timelen\":0,\"bitrate\":0,\"album_id\":")
            append(albumId).append(",\"mixsongid\":").append(mixSongId).append("}]}")
        }
        return cloudListWrite(credential, "/cloudlist.service/v6/add_song", body, "添加收藏")
    }

    /** Remove a playlist record by fileid, never by song hash. */
    fun deletePlaylistTrack(
        credential: KugouApiCredential,
        listId: String,
        fileId: String,
    ): KugouCloudResult<Unit> {
        val safeListId = listId.trim()
        val safeFileId = fileId.trim()
        val numericFileId = safeFileId.toLongOrNull()?.takeIf { it > 0L }
        if (safeListId.isBlank() || safeListId == "0" || numericFileId == null) {
            return KugouCloudResult.Failure("歌单记录标识无效", KugouCloudFailureKind.UNKNOWN_SHAPE)
        }
        val userId = credential.userId.filter(Char::isDigit).ifBlank { "0" }
        val body = buildString {
            append("{\"listid\":\"").append(jsonEscape(safeListId))
            append("\",\"userid\":").append(userId)
            append(",\"data\":[{\"fileid\":").append(numericFileId)
            append("}],\"type\":0,\"token\":\"").append(jsonEscape(credential.token))
            append("\",\"list_ver\":0}")
        }
        return cloudListWrite(credential, "/cloudlist.service/v4/delete_songs", body, "取消收藏")
    }

    private fun cloudListWrite(
        credential: KugouApiCredential,
        path: String,
        body: String,
        label: String,
    ): KugouCloudResult<Unit> {
        val userId = credential.userId.filter(Char::isDigit).ifBlank { "0" }
        val params = LinkedHashMap(baseParams(credential)).apply {
            put("appid", "3116")
            put("clientver", "11440")
            put("last_time", (clock.nowEpochMillis() / 1000L).toString())
            put("last_area", "gztx")
            put("userid", userId)
            put("token", credential.token)
        }
        val root = executeMd3Playback(
            method = "POST",
            host = HOST,
            path = path,
            params = params,
            body = body,
            credential = credential,
            router = null,
            userAgent = WRITE_CLIENT_UA,
        ) ?: return KugouCloudResult.Failure("网络不可用", KugouCloudFailureKind.NETWORK)
        val status = root.int("status")
        val error = root.int("error_code") ?: root.int("errcode")
        if (status == 1 && (error == null || error == 0)) return KugouCloudResult.Success(Unit)
        if (status == null && error == null) {
            return KugouCloudResult.Failure("${label}响应结构未识别", KugouCloudFailureKind.UNKNOWN_SHAPE)
        }
        return KugouCloudResult.Failure(
            "${label}失败（status=${status ?: "?"}，error=${error ?: "?"}）",
            KugouCloudFailureKind.REJECTED,
        )
    }

    private fun playlistWrite(
        credential: KugouApiCredential,
        path: String,
        params: Map<String, String>,
        operation: String,
    ): KugouCloudResult<Unit> {
        val root = executeGet(
            path = path,
            params = baseParams(credential) + params,
            credential = credential,
            router = PLAYLIST_ROUTE,
        ) ?: return KugouCloudResult.Failure("网络不可用", KugouCloudFailureKind.NETWORK)
        return when (root.int("status")) {
            1 -> KugouCloudResult.Success(Unit)
            null -> KugouCloudResult.Failure("${operation}响应结构未识别", KugouCloudFailureKind.UNKNOWN_SHAPE)
            else -> KugouCloudResult.Failure("酷狗拒绝了该操作", KugouCloudFailureKind.REJECTED)
        }
    }

    fun accountProfile(credential: KugouApiCredential): KugouCloudResult<KugouCloudProfile> {
        val clienttime = clock.nowEpochMillis()
        val profileUserId = credential.userId.filter(Char::isDigit).ifBlank { "0" }
        val payload = buildString {
            append("{\"clienttime\":")
            append(clienttime)
            append(",\"token\":\"")
            append(jsonEscape(credential.token))
            append("\"}")
        }
        val key = md5HexUtf8(
            "${identity.pollAppId}${PROFILE_LITE_SIGN_SALT}${identity.clientVer}$clienttime",
        )
        val body = buildString {
            append("{\"p\":\"")
            append(kugouRawRsaHexLite(payload).uppercase())
            append("\",\"appid\":")
            append(identity.pollAppId)
            append(",\"mid\":\"")
            append(jsonEscape(credential.mid))
            append("\",\"clientver\":")
            append(identity.clientVer)
            append(",\"source\":0,\"clienttime\":")
            append(clienttime)
            append(",\"uuid\":\"-\",\"userid\":")
            append(profileUserId)
            append(",\"key\":\"")
            append(key)
            append("\"}")
        }
        val params = baseParams(credential) + mapOf(
            "appid" to identity.pollAppId.toString(),
            "clientver" to identity.clientVer.toString(),
        )
        val signed = LinkedHashMap(params)
        signed["signature"] = KugouAndroidSignature.sign(signed, body)
        val headers = listOf(
            HttpHeader.of("x-router", "relation.user.kugou.com"),
            HttpHeader.of("dfid", credential.dfid),
            HttpHeader.of("mid", credential.mid),
            HttpHeader.of("clienttime", signed["clienttime"] ?: (clienttime / 1000L).toString()),
            HttpHeader.of("User-Agent", "Android15-1070-11083-46-0-DiscoveryDRADProtocol-wifi"),
            HttpHeader.of("kg-rc", "1"),
            HttpHeader.of("kg-thash", "5d816a0"),
            HttpHeader.of("kg-rec", "1"),
            HttpHeader.of("kg-rf", "B9EDA08A64250DEFFBCADDEE00F8F25F"),
            HttpHeader.of(
                "Cookie",
                "token=${credential.token}; userid=${credential.userId}; " +
                    "dfid=${credential.dfid}; mid=${credential.mid}; " +
                    "KUGOU_API_MID=${credential.mid}; kg_mid=${credential.mid}",
            ),
        )
        val request = HttpRequest.post(
            HttpUrl.https(
                HOST,
                "/v1/get_my_userinfo",
                signed.map { it.key to it.value },
            ),
            headers,
            body.encodeToByteArray(),
            "application/json",
        )
        val response = try {
            client.execute(request)
        } catch (error: Exception) {
            return KugouCloudResult.Failure("网络不可用", KugouCloudFailureKind.NETWORK)
        }
        if (response !is NetworkResult.Success) {
            return KugouCloudResult.Failure("账号资料读取失败", KugouCloudFailureKind.NETWORK)
        }
        val parsed = JsonParser.parse(response.value.bodyBytes().decodeToString())
        val root = (parsed as? JsonParseResult.Success)?.value as? JsonValue.ObjectValue
            ?: return KugouCloudResult.Failure("账号资料结构未识别")
        val status = root.int("status")
        if (status != 1) {
            val errorCode = root.int("error_code") ?: root.int("errorCode")
            return KugouCloudResult.Failure(
                "账号资料接口未通过（status=${status ?: "unknown"},error=${errorCode ?: "none"}）",
                if (status == 0) {
                    KugouCloudFailureKind.REJECTED
                } else {
                    KugouCloudFailureKind.UNKNOWN_SHAPE
                },
            )
        }
        val displayName = root.findString(PROFILE_NAME_KEYS)
        val avatarUrl = root.findString(PROFILE_AVATAR_KEYS)?.let(::secureImageUrl)
        return KugouCloudResult.Success(
            KugouCloudProfile(
                displayName = displayName?.let(::sanitize),
                avatarUrl = avatarUrl,
            ),
        )
    }

    /**
     * Reads a playlist owned by or collected into the current account.
     *
     * User cloud playlists require the account-specific `listid`; passing the
     * public `global_collection_id` to the public endpoint makes Kugou return
     * `status=0` / `error_code=20010`, which is not a credential failure.
     *
     * Provenance: KuGouMusicApi `playlist_track_all_new.js`:
     * `POST /v4/get_list_all_file_v3`, x-router cloudlist.service.kugou.com.
     */
    fun playlistTracksByListId(
        credential: KugouApiCredential,
        listId: String,
        page: Int = 1,
        pageSize: Int = 300
    ): KugouCloudResult<List<KugouCloudTrack>> {
        if (listId.isBlank()) {
            return KugouCloudResult.Failure("歌单 listid 为空", KugouCloudFailureKind.UNKNOWN_SHAPE)
        }
        val safePage = page.coerceAtLeast(1)
        val safePageSize = pageSize.coerceIn(1, 300)
        val md3Result = ownedPlaylistTracksMd3(
            credential = credential,
            listId = listId,
            page = safePage,
            pageSize = safePageSize,
        )
        if (md3Result is KugouCloudResult.Success) return md3Result
        val legacyResult = ownedPlaylistTracksLegacyV3(
            credential = credential,
            listId = listId,
            page = safePage,
            pageSize = safePageSize,
        )
        return if (legacyResult is KugouCloudResult.Success) legacyResult else md3Result
    }

    /**
     * Exact md3Music `playlist_track_all_new.js` request:
     * POST /v4/get_list_all_file on cloudlist.service.kugou.com,
     * lite Android default identity and signature.
     */
    private fun ownedPlaylistTracksMd3(
        credential: KugouApiCredential,
        listId: String,
        page: Int,
        pageSize: Int,
    ): KugouCloudResult<List<KugouCloudTrack>> {
        val body = buildString {
            append("{\"listid\":\""); append(jsonEscape(listId))
            append("\",\"userid\":\""); append(jsonEscape(credential.userId))
            append("\",\"area_code\":1,\"show_relate_goods\":0,\"pagesize\":")
            append(pageSize)
            append(",\"allplatform\":1,\"show_cover\":1,\"type\":0,\"token\":\"")
            append(jsonEscape(credential.token))
            append("\",\"page\":")
            append(page)
            append('}')
        }
        val params = baseParams(credential) + mapOf(
            "appid" to identity.pollAppId.toString(),
            "clientver" to identity.clientVer.toString(),
        )
        val root = execute(
            "POST",
            "/v4/get_list_all_file",
            params,
            body,
            credential,
            PLAYLIST_ROUTE,
        ) ?: return KugouCloudResult.Failure("网络不可用", KugouCloudFailureKind.NETWORK)
        val status = root.int("status")
        if (status != null && status != 1) {
            val errorCode = root.int("error_code")
            return if (errorCode == 20018) {
                KugouCloudResult.Failure("酷狗拒绝了该凭证", KugouCloudFailureKind.REJECTED)
            } else {
                KugouCloudResult.Failure(
                    "用户歌单读取失败（status=$status，error=${errorCode ?: "未知"}）",
                    KugouCloudFailureKind.UNKNOWN_SHAPE
                )
            }
        }
        val items = extractArray(root, TRACK_KEYS)
            ?: return KugouCloudResult.Failure("返回结构未识别（用户歌单歌曲）")
        return mappedTracks(items, "用户歌单歌曲")
    }

    /** Legacy verified variant kept only as a secondary fallback. */
    private fun ownedPlaylistTracksLegacyV3(
        credential: KugouApiCredential,
        listId: String,
        page: Int,
        pageSize: Int,
    ): KugouCloudResult<List<KugouCloudTrack>> {
        val body = buildString {
            append("{\"listid\":\""); append(jsonEscape(listId))
            append("\",\"userid\":\""); append(jsonEscape(credential.userId))
            append("\",\"type\":0,\"page\":"); append(page)
            append(",\"pagesize\":"); append(pageSize)
            append(",\"area_code\":1,\"allplatform\":1,\"show_cover\":1,\"token\":\"")
            append(jsonEscape(credential.token))
            append("\"}")
        }
        val params = baseParams(credential) + mapOf(
            "appid" to STANDARD_APP_ID.toString(),
            "clientver" to STANDARD_CLIENT_VER.toString()
        )
        val root = execute(
            "POST",
            "/v4/get_list_all_file_v3",
            params,
            body,
            credential,
            PLAYLIST_ROUTE,
            standardSignature = true
        ) ?: return KugouCloudResult.Failure("网络不可用", KugouCloudFailureKind.NETWORK)
        val status = root.int("status")
        if (status != null && status != 1) {
            val errorCode = root.int("error_code")
            return if (errorCode == 20018) {
                KugouCloudResult.Failure("酷狗拒绝了该凭证", KugouCloudFailureKind.REJECTED)
            } else {
                KugouCloudResult.Failure(
                    "用户歌单读取失败（status=$status，error=${errorCode ?: "未知"}）",
                    KugouCloudFailureKind.UNKNOWN_SHAPE
                )
            }
        }
        val items = extractArray(root, TRACK_KEYS)
            ?: return KugouCloudResult.Failure("返回结构未识别（用户歌单歌曲）")
        return mappedTracks(items, "用户歌单歌曲")
    }

    /**
     * Reads one page from an owned or followed playlist.
     *
     * Provenance: md3Music / KuGouMusicApi module
     * `playlist_track_all.js` (AGPL-3.0):
     * `GET /pubsongs/v2/get_other_list_file_nofilt`.
     */
    fun playlistTracks(
        credential: KugouApiCredential,
        globalCollectionId: String,
        page: Int = 1,
        pageSize: Int = 100
    ): KugouCloudResult<List<KugouCloudTrack>> {
        if (globalCollectionId.isBlank()) {
            return KugouCloudResult.Failure("歌单标识为空", KugouCloudFailureKind.UNKNOWN_SHAPE)
        }
        val safePage = page.coerceAtLeast(1)
        val safePageSize = pageSize.coerceIn(1, 100)
        val params = baseParams(credential) + mapOf(
            "area_code" to "1",
            "begin_idx" to ((safePage - 1) * safePageSize).toString(),
            "plat" to "1",
            "appid" to STANDARD_APP_ID.toString(),
            "clientver" to STANDARD_CLIENT_VER.toString(),
            "type" to "1",
            "mode" to "1",
            "personal_switch" to "1",
            "extend_fields" to "abtags,hot_cmt,popularization",
            "pagesize" to safePageSize.toString(),
            "global_collection_id" to globalCollectionId
        )
        val root = executeGet(
            "/pubsongs/v2/get_other_list_file_nofilt",
            params,
            credential,
            standardSignature = true
        )
            ?: return KugouCloudResult.Failure("网络不可用", KugouCloudFailureKind.NETWORK)
        val status = root.int("status")
        if (status != null && status != 1) {
            val errorCode = root.int("error_code")
            return if (errorCode == 20018 || status == 2) {
                KugouCloudResult.Failure("酷狗拒绝了该凭证", KugouCloudFailureKind.REJECTED)
            } else {
                KugouCloudResult.Failure(
                    "歌单歌曲读取失败（status=${status}，error=${errorCode ?: "未知"}）",
                    KugouCloudFailureKind.UNKNOWN_SHAPE
                )
            }
        }
        val items = extractArray(root, TRACK_KEYS)
            ?: return KugouCloudResult.Failure("返回结构未识别（歌单歌曲）")
        return mappedTracks(items, "歌单歌曲")
    }

    fun trackUrl(
        track: KugouCloudTrack,
        credential: KugouApiCredential? = null,
        quality: String = "128",
    ): KugouCloudResult<KugouCloudTrackUrl> {
        val hash = track.hash?.takeIf { it.isNotBlank() }
            ?: return KugouCloudResult.Failure("歌曲缺少可播放 hash", KugouCloudFailureKind.UNKNOWN_SHAPE)
        val requestedQuality = quality.takeIf { it in KugouPlaybackProtocol.QUALITIES } ?: "128"
        val hasVipToken = !credential?.vipToken.isNullOrBlank()
        var lastFailure: KugouCloudResult.Failure? = null

        if (hasVipToken) {
            when (
                val vipResult = resolvePrivUrl(
                    track = track,
                    hash = hash,
                    credential = credential,
                    quality = requestedQuality,
                )
            ) {
                is KugouCloudResult.Success -> return vipResult
                is KugouCloudResult.Failure -> lastFailure = vipResult
                is KugouCloudResult.NoCredential -> Unit
            }
        }

        when (
            val v5Result = resolveTrackercdnV5Url(
                track = track,
                hash = hash,
                credential = credential,
                quality = requestedQuality,
            )
        ) {
            is KugouCloudResult.Success -> return v5Result
            is KugouCloudResult.Failure -> lastFailure = v5Result
            is KugouCloudResult.NoCredential -> Unit
        }

        if (!hasVipToken) {
            when (
                val vipFallback = resolvePrivUrl(
                    track = track,
                    hash = hash,
                    credential = credential,
                    quality = requestedQuality,
                )
            ) {
                is KugouCloudResult.Success -> return vipFallback
                is KugouCloudResult.Failure -> lastFailure = lastFailure ?: vipFallback
                is KugouCloudResult.NoCredential -> Unit
            }
        }

        when (val legacy = resolveLegacyGetSongInfo(hash, credential)) {
            is KugouCloudResult.Success -> return legacy
            is KugouCloudResult.Failure -> lastFailure = lastFailure ?: legacy
            is KugouCloudResult.NoCredential -> Unit
        }
        return lastFailure ?: KugouCloudResult.Failure(
            "在线音源不可用",
            KugouCloudFailureKind.REJECTED,
        )
    }

    private fun resolvePrivUrl(
        track: KugouCloudTrack,
        hash: String,
        credential: KugouApiCredential?,
        quality: String,
    ): KugouCloudResult<KugouCloudTrackUrl> {
        val body = KugouPlaybackProtocol.buildPrivUrlBody(
            clienttimeMs = clock.nowEpochMillis(),
            track = track,
            hash = hash,
            credential = credential,
            freePart = false,
        )
        val root = executeMd3Playback(
            method = "POST",
            host = "tracker.kugou.com",
            path = "/v6/priv_url",
            params = LinkedHashMap(baseParams(credential)).apply {
                put("appid", identity.pollAppId.toString())
                put("clientver", identity.clientVer.toString())
            },
            body = body,
            credential = credential,
            router = null,
        ) ?: return KugouCloudResult.Failure("网络不可用", KugouCloudFailureKind.NETWORK)
        val errorCode = root.int("error_code") ?: root.int("errcode")
        if (errorCode == 20018 || root.int("status") == 2) {
            return KugouCloudResult.Failure("酷狗拒绝了该凭证", KugouCloudFailureKind.REJECTED)
        }
        val data = KugouPlaybackProtocol.extractPlaybackData(root)
            ?: return KugouCloudResult.Failure("特权音源响应结构未识别")
        val selected = KugouPlaybackProtocol.selectPrivUrl(data, quality)
            ?: return KugouCloudResult.Failure(
                "该账号没有完整音源授权",
                KugouCloudFailureKind.REJECTED,
            )
        val httpsUrl = resolveCdnUrl(selected.url)
            ?: return KugouCloudResult.Failure("在线音源不可用", KugouCloudFailureKind.REJECTED)
        return KugouCloudResult.Success(
            KugouCloudTrackUrl(
                url = httpsUrl,
                bitrate = selected.bitrate,
                extension = selected.extension,
                quality = selected.quality,
                resolver = "md3-v6-priv-url",
            )
        )
    }

    private fun resolveTrackercdnV5Url(
        track: KugouCloudTrack,
        hash: String,
        credential: KugouApiCredential?,
        quality: String,
    ): KugouCloudResult<KugouCloudTrackUrl> {
        val candidates = buildList {
            add(quality)
            if (quality != "128") add("128")
        }
        var lastFailure: KugouCloudResult.Failure? = null
        for (candidate in candidates) {
            val params = LinkedHashMap(baseParams(credential)).apply {
                put("appid", identity.pollAppId.toString())
                putAll(
                    KugouPlaybackProtocol.buildV5Params(
                        track = track,
                        hash = hash,
                        quality = candidate,
                        credential = credential,
                        freePart = false,
                    )
                )
            }
            val root = executeMd3Playback(
                method = "GET",
                host = "trackercdn.kugou.com",
                path = "/v5/url",
                params = params,
                body = "",
                credential = credential,
                router = "trackercdn.kugou.com",
            ) ?: return KugouCloudResult.Failure("网络不可用", KugouCloudFailureKind.NETWORK)
            val errorCode = root.int("error_code") ?: root.int("errcode")
            if (root.int("status") == 2 && errorCode == 20018) {
                return KugouCloudResult.Failure("酷狗拒绝了该凭证", KugouCloudFailureKind.REJECTED)
            }
            val data = KugouPlaybackProtocol.extractPlaybackData(root)
            if (data == null) {
                lastFailure = KugouCloudResult.Failure(
                    "trackercdn 响应结构未识别",
                    KugouCloudFailureKind.UNKNOWN_SHAPE,
                )
                continue
            }
            val selected = KugouPlaybackProtocol.selectV5Url(
                data = data,
                requestedQuality = candidate,
            )
            if (selected == null) {
                val diagnostics = buildList {
                    root.int("status")?.let { add("status=$it") }
                    root.int("error_code")?.let { add("error_code=$it") }
                    root.int("errcode")?.let { add("errcode=$it") }
                    if (data.get("fail_process") != null) add("fail_process=present")
                    if (data.get("url") == null) add("url=missing")
                }.joinToString("，")
                lastFailure = KugouCloudResult.Failure(
                    "在线音源不可用（quality=$candidate" +
                        if (diagnostics.isBlank()) "）" else "，$diagnostics）",
                    KugouCloudFailureKind.REJECTED,
                )
                continue
            }
            val httpsUrl = resolveCdnUrl(selected.url)
            if (httpsUrl != null) {
                return KugouCloudResult.Success(
                    KugouCloudTrackUrl(
                        url = httpsUrl,
                        bitrate = selected.bitrate,
                        extension = selected.extension,
                        quality = selected.quality,
                        resolver = "md3-v5-url",
                    )
                )
            }
            lastFailure = KugouCloudResult.Failure(
                "在线音源返回了非 HTTP 地址",
                KugouCloudFailureKind.REJECTED,
            )
        }
        return lastFailure ?: KugouCloudResult.Failure(
            "在线音源不可用",
            KugouCloudFailureKind.REJECTED,
        )
    }

    /**
     * Emergency compatibility fallback only. All md3Music resolvers are tried
     * first; this legacy endpoint is never reported as an md3 resolver.
     */
    private fun resolveLegacyGetSongInfo(
        hash: String,
        credential: KugouApiCredential?,
    ): KugouCloudResult<KugouCloudTrackUrl> {
        val headers = buildList {
            add(HttpHeader.of("User-Agent", "Mozilla/5.0 (Linux; Android 15) HyperSona"))
            if (credential != null && credential.token.isNotBlank()) {
                add(
                    HttpHeader.of(
                        "Cookie",
                        "token=${credential.token}; userid=${credential.userId}"
                    )
                )
            }
        }
        val url = HttpUrl.https(
            "m.kugou.com",
            "/app/i/getSongInfo.php",
            listOf("cmd" to "playInfo", "hash" to hash)
        )
        val result = try {
            client.execute(HttpRequest.get(url, headers))
        } catch (_: Exception) {
            return KugouCloudResult.Failure("网络不可用", KugouCloudFailureKind.NETWORK)
        }
        if (result !is NetworkResult.Success) {
            return KugouCloudResult.Failure("在线音源获取失败", KugouCloudFailureKind.NETWORK)
        }
        val parsed = JsonParser.parse(result.value.bodyBytes().decodeToString())
        if (parsed !is JsonParseResult.Success) {
            return KugouCloudResult.Failure("在线音源返回格式无法识别")
        }
        val root = parsed.value as? JsonValue.ObjectValue
            ?: return KugouCloudResult.Failure("在线音源返回格式无法识别")
        val errcode = root.int("errcode")
        if (errcode != null && errcode != 0) {
            return KugouCloudResult.Failure("酷狗没有返回可播放地址", KugouCloudFailureKind.REJECTED)
        }
        val playable = root.str("url")?.takeIf { it.isNotBlank() }
            ?: root.str("backup_url")?.takeIf { it.isNotBlank() }
            ?: return KugouCloudResult.Failure(
                "在线音源不可用",
                KugouCloudFailureKind.REJECTED,
            )
        val httpsUrl = resolveCdnUrl(playable)
            ?: return KugouCloudResult.Failure(
                "在线音源返回了非 HTTP 地址",
                KugouCloudFailureKind.REJECTED,
            )
        return KugouCloudResult.Success(
            KugouCloudTrackUrl(
                url = httpsUrl,
                bitrate = root.int("bitRate") ?: root.int("bitrate"),
                extension = root.str("extName")?.takeIf { it.isNotBlank() },
                resolver = "legacy-getSongInfo",
            )
        )
    }

    private fun executeMd3Playback(
        method: String,
        host: String,
        path: String,
        params: Map<String, String>,
        body: String,
        credential: KugouApiCredential?,
        router: String?,
        userAgent: String = MD3_DEFAULT_UA,
    ): JsonValue.ObjectValue? {
        val signed = LinkedHashMap(params)
        signed["signature"] = KugouAndroidSignature.sign(signed, body)
        val url = HttpUrl.https(host, path, signed.map { it.key to it.value })
        val cookie = buildString {
            if (credential != null) {
                if (credential.token.isNotBlank()) {
                    append("token=").append(credential.token).append("; ")
                }
                if (credential.userId.isNotBlank()) {
                    append("userid=").append(credential.userId).append("; ")
                }
                append("dfid=").append(credential.dfid).append("; ")
                append("mid=").append(credential.mid).append("; ")
                append("KUGOU_API_MID=").append(credential.mid)
                if (credential.vipToken.isNotBlank()) {
                    append("; vip_token=").append(credential.vipToken)
                }
                if (credential.vipType != 0) {
                    append("; vip_type=").append(credential.vipType)
                }
            } else {
                append("dfid=-; mid=-; KUGOU_API_MID=-")
            }
        }
        val headers = buildList {
            add(HttpHeader.of("User-Agent", userAgent))
            add(HttpHeader.of("dfid", credential?.dfid ?: "-"))
            add(HttpHeader.of("mid", credential?.mid ?: "-"))
            add(HttpHeader.of("clienttime", signed["clienttime"] ?: "0"))
            add(HttpHeader.of("kg-rc", "1"))
            add(HttpHeader.of("kg-thash", "5d816a0"))
            add(HttpHeader.of("kg-rec", "1"))
            add(HttpHeader.of("kg-rf", "B9EDA08A64250DEFFBCADDEE00F8F25F"))
            add(HttpHeader.of("Cookie", cookie))
            if (!router.isNullOrBlank()) add(HttpHeader.of("x-router", router))
        }
        val request = if (method == "POST") {
            HttpRequest.post(
                url,
                headers,
                body.encodeToByteArray(),
                "application/json",
            )
        } else {
            HttpRequest.get(url, headers)
        }
        return executeRequest(request)
    }

    private fun executeRequest(request: HttpRequest): JsonValue.ObjectValue? {
        val result = try {
            client.execute(request)
        } catch (_: Exception) {
            return null
        }
        if (result !is NetworkResult.Success) return null
        val parsed = JsonParser.parse(result.value.bodyBytes().decodeToString())
        if (parsed !is JsonParseResult.Success) return null
        return parsed.value as? JsonValue.ObjectValue
    }

    /**
     * Returns the parsed root object, or null when the transport/HTTP layer
     * failed or the payload is not a JSON object.
     */
    private fun execute(
        method: String,
        path: String,
        params: Map<String, String>,
        body: String,
        credential: KugouApiCredential,
        router: String,
        standardSignature: Boolean = false
    ): JsonValue.ObjectValue? {
        val signed = LinkedHashMap<String, String>(params)
        signed["signature"] = if (standardSignature) {
            KugouAndroidSignature.signStandard(signed, body)
        } else {
            KugouAndroidSignature.sign(signed, body)
        }
        val url = HttpUrl.https(HOST, path, signed.map { it.key to it.value })
        val headers = listOf(
            HttpHeader.of("x-router", router),
            HttpHeader.of("dfid", credential.dfid),
            HttpHeader.of("mid", credential.mid),
            HttpHeader.of("clienttime", signed["clienttime"] ?: "0")
        )
        val request = if (method == "POST") {
            HttpRequest.post(url, headers, body.encodeToByteArray(), "application/json")
        } else {
            HttpRequest.get(url, headers)
        }
        val result = try {
            client.execute(request)
        } catch (_: Exception) {
            return null
        }
        if (result !is NetworkResult.Success) return null
        val parsed = JsonParser.parse(result.value.bodyBytes().decodeToString())
        if (parsed !is JsonParseResult.Success) return null
        return parsed.value as? JsonValue.ObjectValue
    }

    private fun executeGet(
        path: String,
        params: Map<String, String>,
        credential: KugouApiCredential,
        router: String? = null,
        standardSignature: Boolean = false
    ): JsonValue.ObjectValue? {
        val signed = LinkedHashMap<String, String>(params)
        signed["signature"] = if (standardSignature) {
            KugouAndroidSignature.signStandard(signed, "")
        } else {
            KugouAndroidSignature.sign(signed, "")
        }
        val url = HttpUrl.https(HOST, path, signed.map { it.key to it.value })
        val headers = buildList {
            router?.let { add(HttpHeader.of("x-router", it)) }
            add(HttpHeader.of("dfid", credential.dfid))
            add(HttpHeader.of("mid", credential.mid))
            add(HttpHeader.of("clienttime", signed["clienttime"] ?: "0"))
            add(HttpHeader.of("User-Agent", "Android15-1070-11083-46-0-DiscoveryDRADProtocol-wifi"))
            add(HttpHeader.of("kg-rc", "1"))
            add(HttpHeader.of("kg-thash", "5d816a0"))
            add(HttpHeader.of("kg-rec", "1"))
            add(HttpHeader.of("kg-rf", "B9EDA08A64250DEFFBCADDEE00F8F25F"))
        }
        val result = try {
            client.execute(HttpRequest.get(url, headers))
        } catch (_: Exception) {
            return null
        }
        if (result !is NetworkResult.Success) return null
        val parsed = JsonParser.parse(result.value.bodyBytes().decodeToString())
        if (parsed !is JsonParseResult.Success) return null
        return parsed.value as? JsonValue.ObjectValue
    }

    private fun baseParams(credential: KugouApiCredential?): Map<String, String> = linkedMapOf(
        "dfid" to (credential?.dfid ?: "-"),
        "mid" to (credential?.mid ?: "-"),
        "uuid" to "-",
        "clienttime" to (clock.nowEpochMillis() / 1000L).toString(),
    ).apply {
        credential?.token?.takeIf { it.isNotBlank() }?.let { put("token", it) }
        credential?.userId?.takeIf { it.isNotBlank() && it != "0" }?.let { put("userid", it) }
    }

    private fun extractArray(root: JsonValue.ObjectValue, keys: List<String>): List<JsonValue>? {
        val data = root.get("data") ?: return null
        val candidates = buildList {
            add(data)
            (data as? JsonValue.ObjectValue)?.let { obj ->
                for (key in keys) obj.get(key)?.let { add(it) }
            }
        }
        for (candidate in candidates) {
            if (candidate is JsonValue.ArrayValue) return candidate.values()
        }
        return null
    }

    private fun toTrack(value: JsonValue): KugouCloudTrack? {
        val obj = value as? JsonValue.ObjectValue ?: return null
        val filename = obj.strAny("filename", "FileName", "ori_audio_name") ?: ""
        val dash = filename.indexOf(" - ")
        val artistFromFilename = if (dash > 0) filename.substring(0, dash) else ""
        val audioName = obj.strAny("audio_name") ?: ""
        val audioDash = audioName.indexOf(" - ")
        val artist = obj.artistName()
            ?: artistFromFilename.ifBlank {
                if (audioDash > 0) audioName.substring(0, audioDash) else ""
            }
        val rawTitle = obj.strAny(
            "songname",
            "SongName",
            "name",
            "ori_audio_name",
            "FileName",
            "filename"
        )
        val title = rawTitle
            ?: if (audioDash > 0) audioName.substring(audioDash + 3) else audioName
        if (title.isBlank()) return null
        val titleFromFilename = if (dash > 0) filename.substring(dash + 3) else title
        return KugouCloudTrack(
            title = stripKugouAudioExtension(
                sanitize(if (rawTitle != null || audioDash > 0) title else titleFromFilename),
            ),
            artist = sanitize(artist),
            hash = obj.strAny(
                "hash",
                "FileHash",
                "Hash128",
                "hash_128",
                "sd_hash",
                "ogg_128_hash"
            )?.takeIf { it.isNotBlank() },
            albumAudioId = obj.numAny(
                "album_audio_id",
                "AlbumAudioID",
                "MixSongID",
                "mixsongid",
                "add_mixsongid"
            ),
            album = sanitize(
                obj.strAny("album_name", "AlbumName", "albumName", "remark") ?: ""
            ),
            albumId = obj.numAny("album_id", "AlbumID", "albumid", "req_albumid", "ori_album_id")
                ?: obj.nestedNum("album_info", "id")
                ?: obj.nestedNum("albuminfo", "id"),
            privilege = obj.numAny("privilege", "Privilege", "128Privilege")?.toIntOrNull() ?: 0,
            payType = obj.numAny("pay_type", "PayType", "HQPayType")?.toIntOrNull() ?: 0,
            artistId = obj.artistId(),
            durationMs = obj.durationMs(),
            coverUrl = secureImageUrl(
                obj.strAny(
                    "sizable_cover",
                    "album_sizable_cover",
                    "Image",
                    "ImgUrl",
                    "img",
                    "pic",
                    "cover",
                    "image",
                    "cover_pic",
                    "union_cover"
                )
            ),
            songId = obj.numAny("songid", "song_id", "audio_id"),
            curMark = obj.strAny("cur_mark", "curMark"),
            fileId = obj.numAny("fileid", "file_id", "kv_id")
        )
    }

    private fun mappedTracks(
        items: List<JsonValue>,
        label: String
    ): KugouCloudResult<List<KugouCloudTrack>> {
        val tracks = items.mapNotNull(::toTrack)
        if (items.isNotEmpty() && tracks.isEmpty()) {
            val sampleKeys = (items.firstOrNull() as? JsonValue.ObjectValue)
                ?.keys()
                ?.take(16)
                ?.joinToString(",")
                .orEmpty()
            return KugouCloudResult.Failure(
                "$label 返回 ${items.size} 项，但字段映射为 0；字段=${sampleKeys.ifBlank { "unknown" }}"
            )
        }
        return KugouCloudResult.Success(tracks)
    }

    private fun toPlaylist(value: JsonValue): KugouCloudPlaylist? {
        val obj = value as? JsonValue.ObjectValue ?: return null
        val name = obj.str("listname") ?: obj.str("name") ?: return null
        val count = obj.num("count")?.toIntOrNull() ?: obj.num("song_count")?.toIntOrNull() ?: 0
        val cover = obj.str("pic") ?: obj.str("cover")
        val defaultMarker = obj.num("is_def") ?: obj.num("isDef") ?: obj.str("is_def")
        return KugouCloudPlaylist(
            name = sanitize(name),
            count = count,
            listId = obj.num("listid")
                ?: obj.num("list_id")
                ?: obj.str("listid"),
            globalCollectionId = obj.num("global_collection_id")
                ?: obj.num("gid")
                ?: obj.str("global_collection_id")
                ?: obj.str("gid"),
            coverUrl = secureImageUrl(cover),
            isDefaultFavorite = defaultMarker?.trim()?.toIntOrNull() == 2,
        )
    }

    private fun sanitize(value: String): String =
        value.filterNot { it.isISOControl() }.trim().take(120)

    private fun JsonValue.ObjectValue.str(name: String): String? =
        (get(name) as? JsonValue.StringValue)?.value()

    private fun JsonValue.ObjectValue.int(name: String): Int? =
        (get(name) as? JsonValue.NumberValue)?.value?.toInt()

    private fun JsonValue.ObjectValue.num(name: String): String? =
        when (val value = get(name)) {
            is JsonValue.NumberValue ->
                if (value.value % 1.0 == 0.0) value.value.toLong().toString() else null
            is JsonValue.StringValue -> value.value()
            else -> null
        }

    private fun JsonValue.ObjectValue.seconds(name: String): Long? {
        val raw = num(name) ?: return null
        val seconds = raw.toDoubleOrNull() ?: return null
        if (seconds <= 0.0) return null
        return (seconds * 1000.0).toLong()
    }

    private fun JsonValue.ObjectValue.strAny(vararg names: String): String? {
        for (name in names) {
            str(name)?.takeIf { it.isNotBlank() }?.let { return it }
        }
        for (container in NESTED_SONG_CONTAINERS) {
            val nested = get(container) as? JsonValue.ObjectValue ?: continue
            for (name in names) {
                nested.str(name)?.takeIf { it.isNotBlank() }?.let { return it }
            }
        }
        return null
    }

    private fun JsonValue.ObjectValue.numAny(vararg names: String): String? {
        for (name in names) {
            num(name)?.takeIf { it.isNotBlank() && it != "0" }?.let { return it }
        }
        for (container in NESTED_SONG_CONTAINERS) {
            val nested = get(container) as? JsonValue.ObjectValue ?: continue
            for (name in names) {
                nested.num(name)?.takeIf { it.isNotBlank() && it != "0" }?.let { return it }
            }
        }
        return null
    }

    private fun JsonValue.ObjectValue.nestedNum(container: String, name: String): String? =
        (get(container) as? JsonValue.ObjectValue)
            ?.num(name)
            ?.takeIf { it.isNotBlank() && it != "0" }

    private fun JsonValue.findString(names: List<String>): String? {
        val obj = this as? JsonValue.ObjectValue ?: return null
        for (name in names) {
            obj.str(name)?.takeIf { it.isNotBlank() }?.let { return it }
        }
        for (key in obj.keys()) {
            val found = when (val value = obj.get(key)) {
                is JsonValue.ObjectValue -> value.findString(names)
                is JsonValue.ArrayValue -> value.values().firstNotNullOfOrNull { it.findString(names) }
                else -> null
            }
            if (!found.isNullOrBlank()) return found
        }
        return null
    }

    private fun JsonValue.ObjectValue.artistName(): String? {
        strAny("author_name", "SingerName", "artist_name", "singername")?.let { return it }
        for (container in NESTED_SONG_CONTAINERS) {
            val nested = get(container) as? JsonValue.ObjectValue ?: continue
            nested.strAny("author_name", "SingerName", "artist_name", "singername")?.let {
                return it
            }
        }
        for (key in listOf("singerinfo", "Singers", "singers", "authors")) {
            val values = get(key) as? JsonValue.ArrayValue ?: continue
            val names = values.values().mapNotNull { singer ->
                val singerObj = singer as? JsonValue.ObjectValue ?: return@mapNotNull null
                singerObj.str("name")
                    ?: singerObj.str("author_name")
                    ?: singerObj.str("SingerName")
            }.filter { it.isNotBlank() }
            if (names.isNotEmpty()) return names.joinToString("、")
        }
        return null
    }

    private fun JsonValue.ObjectValue.artistId(): String? {
        strAny("author_id", "authorid", "singerid", "singer_id")
            ?.takeIf { it.isNotBlank() && it != "0" }
            ?.let { return it }
        for (container in NESTED_SONG_CONTAINERS) {
            val nested = get(container) as? JsonValue.ObjectValue ?: continue
            nested.strAny("author_id", "authorid", "singerid", "singer_id")
                ?.takeIf { it.isNotBlank() && it != "0" }
                ?.let { return it }
        }
        for (arrayName in listOf("SingerId", "singerid", "Singers", "singers", "authors", "singerinfo", "SingerInfos")) {
            val values = get(arrayName) as? JsonValue.ArrayValue ?: continue
            for (value in values.values()) {
                when (value) {
                    is JsonValue.NumberValue ->
                        if (value.value > 0.0 && value.value % 1.0 == 0.0) return value.value.toLong().toString()
                    is JsonValue.StringValue ->
                        value.value().takeIf { it.isNotBlank() && it != "0" }?.let { return it }
                    is JsonValue.ObjectValue ->
                        value.numAny("id", "author_id", "authorid", "singerid", "singer_id")?.let { return it }
                    else -> Unit
                }
            }
        }
        return null
    }

    private fun JsonValue.ObjectValue.durationMs(): Long? {
        val raw = numAny(
            "time_length",
            "HQDuration",
            "Duration",
            "duration",
            "timelength",
            "timelength_128",
            "duration_128"
        ) ?: return null
        val value = raw.toDoubleOrNull() ?: return null
        if (value <= 0.0) return null
        return if (value > 10_000.0) value.toLong() else (value * 1000.0).toLong()
    }

    private fun jsonEscape(value: String): String =
        value.replace("\\", "\\\\").replace("\"", "\\\"")

    private fun secureCdnUrl(value: String): String? {
        val trimmed = value.trim()
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) return null
        return trimmed.replaceFirst("http://", "https://")
    }

    private fun resolveCdnUrl(value: String): String? {
        val trimmed = value.trim()
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) return null
        return trimmed
    }

    private fun secureImageUrl(value: String?): String? {
        val trimmed = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        secureCdnUrl(trimmed)?.let { return it }
        if (trimmed.startsWith("/")) {
            return "https://imge.kugou.com${trimmed}"
        }
        if (!trimmed.contains("://")) {
            return "https://imge.kugou.com/${trimmed.trimStart('/')}"
        }
        return null
    }

    private companion object {
        const val HOST = "gateway.kugou.com"
        const val MD3_DEFAULT_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
        const val WRITE_CLIENT_UA = "Android15-1070-11083-46-0-DiscoveryDRADProtocol-wifi"
        const val DAILY_ROUTE = "everydayrec.service.kugou.com"
        const val PLAYLIST_ROUTE = "cloudlist.service.kugou.com"
        const val STANDARD_APP_ID = 1005
        const val STANDARD_CLIENT_VER = 20489
        const val PROFILE_LITE_SIGN_SALT = "LnT6xpN3khm36zse0QzvmgTZ3waWdRSA"
        const val MAX_RESPONSE_BYTES = 512 * 1024

        val TRACK_KEYS = listOf(
            "song_list",
            "songs",
            "list",
            "info",
            "data",
            "songlist",
            "files",
            "audio_list",
            "tracks"
        )
        val PLAYLIST_KEYS = listOf("info", "list", "playlists", "data")
        val PROFILE_NAME_KEYS = listOf("nickname", "nick_name", "NickName", "name")
        val PROFILE_AVATAR_KEYS = listOf(
            "avatar",
            "avatar_url",
            "avatarUrl",
            "headimg",
            "head_img",
            "user_pic",
            "userPic",
            "userpic",
            "user_photo",
            "portrait",
            "pic",
            "photo",
            "logo",
        )
        val NESTED_SONG_CONTAINERS = listOf(
            "album_info",
            "albuminfo",
            "audio",
            "audio_info",
            "song_info",
            "base",
            "rec_song_info",
            "trans_param"
        )
    }
}

/** Token/user id needed for the signed cloud endpoints. Never logged. */
class KugouApiCredential(
    val token: String,
    val userId: String,
    val dfid: String = "-",
    val mid: String = "-",
    val vipToken: String = "",
    val vipType: Int = 0,
) {
    fun safeString(): String =
        "KugouApiCredential(userIdLength=${userId.length},dfid=$dfid,mid=$mid," +
            "hasVipToken=${vipToken.isNotBlank()},vipType=$vipType)"
    override fun toString(): String = safeString()
}
