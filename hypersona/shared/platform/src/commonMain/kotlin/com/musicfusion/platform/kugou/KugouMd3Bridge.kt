package com.musicfusion.platform.kugou

import com.musicfusion.network.JsonParseResult
import com.musicfusion.network.JsonParser
import com.musicfusion.network.JsonValue
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * HyperSona-facing adapter for the embedded MD3Music Rust server.
 *
 * The Rust server owns endpoint construction, signing, device identity, risk
 * retry helpers and response post-processing. This class only performs the
 * small amount of orchestration that MD3Music's Dart provider normally does.
 */
internal class KugouMd3Bridge(
    private val transport: KugouMd3Transport,
    private val account: KugouAccountService,
) {
    private val deviceLock = Any()
    private var deviceReady = false
    private var deviceDiagnostic = "not_checked"

    fun dailyRecommendations(): KugouCloudResult<List<KugouCloudTrack>> {
        ensureDeviceReady()
        val root = executeJson(
            path = "/recommend/songs",
            bypassCache = true,
        ) ?: return networkFailure()
        listFailure(root, "每日推荐")?.let { return it }
        val data = root.dataObject()
        val values = data.arrayAny("song_list", "songs", "list", "info")
            ?: root.arrayAny("song_list", "songs", "list", "info")
            ?: return KugouCloudResult.Failure("MD3 每日推荐结构未识别")
        return KugouCloudResult.Success(values.mapNotNull(::parseTrack))
    }

    fun playlistPage(
        page: Int,
        pageSize: Int,
    ): KugouCloudResult<KugouCloudPlaylistPage> {
        ensureDeviceReady()
        val credential = account.apiCredential() ?: return KugouCloudResult.NoCredential()
        val safePage = page.coerceAtLeast(1)
        val safePageSize = pageSize.coerceIn(1, 100)
        val root = executeJson(
            path = "/user/playlist",
            query = listOf(
                "page" to safePage.toString(),
                "pagesize" to safePageSize.toString(),
                "userid" to credential.userId,
            ),
            bypassCache = true,
        ) ?: return networkFailure()
        listFailure(root, "收藏歌单")?.let { return it }
        val data = root.dataObject()
        val values = data.arrayAny("info", "list", "playlists")
            ?: root.arrayAny("info", "list", "playlists")
            ?: return KugouCloudResult.Failure("MD3 收藏歌单结构未识别")
        val mapped = values.mapNotNull(::parsePlaylist)
        val declaredTotal = data.intAny("total", "count")
            ?: root.intAny("total", "count")
        val estimated = declaredTotal ?: if (mapped.size >= safePageSize) {
            mapped.size + 1
        } else {
            mapped.size
        }
        return KugouCloudResult.Success(
            KugouCloudPlaylistPage(
                items = mapped,
                total = maxOf(estimated, mapped.size),
                page = safePage,
                pageSize = safePageSize,
            )
        )
    }

    fun playlistTracks(
        playlist: KugouCloudPlaylist,
        page: Int,
        pageSize: Int,
    ): KugouCloudResult<List<KugouCloudTrack>> {
        ensureDeviceReady()
        val credential = account.apiCredential() ?: return KugouCloudResult.NoCredential()
        val safePage = page.coerceAtLeast(1)
        val safePageSize = pageSize.coerceIn(1, 300)
        val listId = playlist.listId?.takeIf { it.isNotBlank() && it != "0" }
        var lastFailure: KugouCloudResult.Failure? = null
        if (listId != null) {
            val ownResult = executeTrackList(
                path = "/playlist/track/all/new",
                query = listOf(
                    "listid" to listId,
                    "page" to safePage.toString(),
                    "pagesize" to safePageSize.toString(),
                ),
                label = "我的歌单",
            )
            if (ownResult is KugouCloudResult.Success) return ownResult
            lastFailure = ownResult as? KugouCloudResult.Failure
        }
        val globalId = playlist.globalCollectionId?.takeIf { it.isNotBlank() }
        if (globalId != null) {
            val publicResult = executeTrackList(
                path = "/playlist/track/all",
                query = listOf(
                    "global_collection_id" to globalId,
                    "page" to safePage.toString(),
                    "pagesize" to safePageSize.toString(),
                ),
                label = "收藏歌单",
            )
            if (publicResult is KugouCloudResult.Success) return publicResult
            lastFailure = publicResult as? KugouCloudResult.Failure ?: lastFailure
        }
        return lastFailure ?: KugouCloudResult.Failure(
            "歌单缺少可读取的 id",
            KugouCloudFailureKind.UNKNOWN_SHAPE,
        )
    }

    fun addPlaylistTrack(
        listId: String,
        track: KugouCloudTrack,
    ): KugouCloudResult<Unit> {
        ensureDeviceReady()
        account.apiCredential() ?: return KugouCloudResult.NoCredential()
        val safeListId = listId.trim().takeIf { it.isNotBlank() && it != "0" }
            ?: return KugouCloudResult.Failure("歌单缺少可写入的 listid", KugouCloudFailureKind.UNKNOWN_SHAPE)
        val hash = track.hash?.trim()?.takeIf { it.isNotBlank() }
            ?: return KugouCloudResult.Failure("歌曲缺少酷狗 hash", KugouCloudFailureKind.UNKNOWN_SHAPE)
        // cloudlist /playlist/tracks/add expects title|hash|album_id|album_audio_id.
        val payload = listOf(
            track.title.replace('|', ' ').replace(',', ' '),
            hash,
            track.albumId?.trim()?.toLongOrNull()?.toString() ?: "0",
            track.albumAudioId?.trim()?.toLongOrNull()?.toString() ?: "0",
        ).joinToString("|")
        val root = executeJson(
            path = "/playlist/tracks/add",
            query = listOf(
                "listid" to safeListId,
                "data" to payload,
            ),
            bypassCache = true,
        ) ?: return networkFailure()
        return writeResult(root, "收藏歌曲")
    }

    fun deletePlaylistTrack(
        listId: String,
        fileId: String,
    ): KugouCloudResult<Unit> {
        ensureDeviceReady()
        account.apiCredential() ?: return KugouCloudResult.NoCredential()
        val safeListId = listId.trim().takeIf { it.isNotBlank() && it != "0" }
            ?: return KugouCloudResult.Failure("歌单缺少可写入的 listid", KugouCloudFailureKind.UNKNOWN_SHAPE)
        val safeFileId = fileId.trim().takeIf { it.isNotBlank() && it != "0" }
            ?: return KugouCloudResult.Failure("酷狗歌单记录 fileid 无效", KugouCloudFailureKind.UNKNOWN_SHAPE)
        val root = executeJson(
            path = "/playlist/tracks/del",
            query = listOf(
                "listid" to safeListId,
                "fileids" to safeFileId,
            ),
            bypassCache = true,
        ) ?: return networkFailure()
        return writeResult(root, "取消收藏")
    }

    private fun writeResult(root: JsonValue.ObjectValue, label: String): KugouCloudResult<Unit> {
        val status = root.intAny("status")
        val error = root.intAny("error_code", "errcode")
        if (status == 1 && (error == null || error == 0)) return KugouCloudResult.Success(Unit)
        return KugouCloudResult.Failure(
            "$label 写入失败（status=${status ?: "?"}，error=${error ?: "?"}）",
            if (status == 0 || error != null) {
                KugouCloudFailureKind.REJECTED
            } else {
                KugouCloudFailureKind.UNKNOWN_SHAPE
            },
        )
    }

    fun cloudDrivePage(
        page: Int,
        pageSize: Int,
    ): KugouCloudResult<KugouCloudDrivePage> {
        ensureDeviceReady()
        account.apiCredential() ?: return KugouCloudResult.NoCredential()
        val safePage = page.coerceAtLeast(1)
        val safePageSize = pageSize.coerceIn(1, 100)
        val root = executeJson(
            path = "/user/cloud",
            query = listOf(
                "page" to safePage.toString(),
                "pagesize" to safePageSize.toString(),
            ),
            bypassCache = true,
        ) ?: return networkFailure()
        listFailure(root, "云盘")?.let { return it }
        val data = root.cloudPayloadObject() ?: root.dataObject()
        val values = root.cloudPayloadArray("info", "list", "songs", "data_list")
            ?: data.cloudArray("info", "list", "songs", "data_list")
            ?: root.cloudArray("info", "list", "songs", "data_list")
            ?: return KugouCloudResult.Failure("MD3 云盘结构未识别")
        val mapped = values.mapNotNull(::parseCloudDriveTrack)
        if (values.isNotEmpty() && mapped.isEmpty()) {
            return KugouCloudResult.Failure("MD3 云盘字段映射为 0")
        }
        val declaredTotal = data.intAny("list_count", "total", "count")
            ?: root.intAny("list_count", "total", "count")
        val total = declaredTotal ?: if (mapped.size >= safePageSize) {
            safePage * safePageSize + 1
        } else {
            mapped.size
        }
        val hasMore = mapped.size >= safePageSize &&
            (declaredTotal == null || safePage * safePageSize < declaredTotal)
        return KugouCloudResult.Success(
            KugouCloudDrivePage(
                items = mapped,
                page = safePage,
                pageSize = safePageSize,
                usedBytes = data.longAny("used_size", "usedSize")
                    ?: root.longAny("used_size", "usedSize"),
                quotaBytes = data.longAny("max_size", "maxSize", "quota")
                    ?: root.longAny("max_size", "maxSize", "quota"),
                total = maxOf(total, mapped.size),
                hasMore = hasMore,
            )
        )
    }

    fun cloudDriveTrackUrl(
        track: KugouCloudDriveTrack,
    ): KugouCloudResult<KugouCloudTrackUrl> {
        ensureDeviceReady()
        if (account.apiCredential() == null) return KugouCloudResult.NoCredential()
        val hash = track.hash?.takeIf { it.isNotBlank() }
            ?: return KugouCloudResult.Failure(
                "云盘歌曲缺少 hash",
                KugouCloudFailureKind.UNKNOWN_SHAPE,
            )
        val query = buildList {
            add("hash" to hash.lowercase())
            track.albumId?.takeIf { it.isNotBlank() }?.let { add("album_id" to it) }
            track.title.takeIf { it.isNotBlank() }?.let { add("name" to it) }
            track.albumAudioId?.takeIf { it.isNotBlank() }?.let {
                add("album_audio_id" to it)
            }
            track.audioId?.takeIf { it.isNotBlank() }?.let { add("audio_id" to it) }
            track.kvId?.takeIf { it.isNotBlank() }?.let { add("kv_id" to it) }
        }
        val root = executeJson(
            path = "/user/cloud/url",
            query = query,
            bypassCache = true,
        ) ?: return networkFailure()
        listFailure(root, "云盘取流")?.let { return it }
        val url = parseCloudDriveUrl(root)
            ?: return KugouCloudResult.Failure(
                "云盘播放地址不可用",
                KugouCloudFailureKind.REJECTED,
            )
        return KugouCloudResult.Success(
            KugouCloudTrackUrl(
                url = url,
                quality = null,
                extension = url.substringBefore('?').substringAfterLast('.', "").ifBlank { null },
                resolver = "md3-rust-cloud",
                isTrial = false,
            )
        )
    }

    fun lyrics(
        hash: String?,
        songName: String?,
        albumAudioId: String?,
        durationMs: Long?,
    ): KugouCloudResult<KugouLyricPayload> {
        ensureDeviceReady()
        val safeHash = hash?.trim().orEmpty()
        val safeName = songName?.trim().orEmpty()
        if (safeHash.isEmpty() && safeName.isEmpty()) {
            return KugouCloudResult.Failure(
                "当前歌曲缺少歌词查询标识",
                KugouCloudFailureKind.UNKNOWN_SHAPE,
            )
        }
        val extra = buildList {
            albumAudioId?.takeIf { it.isNotBlank() }?.let {
                add("album_audio_id" to it)
            }
            durationMs?.takeIf { it > 0 }?.let {
                add("duration" to (it / 1000L).toString())
            }
        }
        val candidates = mutableListOf<LyricCandidate>()
        if (safeHash.isNotEmpty()) {
            val exact = executeJson(
                path = "/search/lyric",
                query = listOf(
                    "hash" to safeHash.lowercase(),
                    "man" to "yes",
                ) + extra,
                bypassCache = true,
            )
            candidates += parseLyricCandidates(exact)
        }
        if (safeName.isNotEmpty()) {
            val byKeyword = executeJson(
                path = "/search/lyric",
                query = listOf(
                    "keywords" to safeName,
                    "man" to "yes",
                ) + extra,
                bypassCache = true,
            )
            parseLyricCandidates(byKeyword).forEach { candidate ->
                if (candidates.none { it.id == candidate.id }) candidates += candidate
            }
        }
        if (candidates.isEmpty()) {
            return KugouCloudResult.Failure(
                "未找到可用的酷狗歌词",
                KugouCloudFailureKind.REJECTED,
            )
        }

        var decodedLrc: String? = null
        var decodedKrc: String? = null
        var translation: String? = null
        var roma: String? = null
        // Search results are ordered by the provider, but the first lyric ID can
        // point to an empty, stale, or wrong-version document. Try both exact-hash
        // and title candidates and keep the first document the real parser accepts.
        for (candidate in candidates.take(8)) {
            val lrcDoc = fetchLyricDocument(candidate, "lrc")
            val krcDoc = fetchLyricDocument(candidate, "krc")
            val candidateLrc = lyricDocumentText(lrcDoc, krc = false)
            val candidateKrc = lyricDocumentText(krcDoc, krc = true)
            val krcTranslations = candidateKrc?.let(::extractKrcTranslations)
            if (translation.isNullOrBlank()) {
                translation = lrcDocumentTranslation(lrcDoc)?.takeIf(String::isNotBlank)
                    ?: krcTranslations?.first?.takeIf(String::isNotBlank)
            }
            if (roma.isNullOrBlank()) roma = krcTranslations?.second?.takeIf(String::isNotBlank)

            val usableKrc = candidateKrc?.takeIf { text ->
                text.lineSequence().any { it.trim().matches(Regex("""^\[\d{1,9},\d{1,9}].+""")) }
            }
            val usableLrc = candidateLrc?.takeIf { text ->
                text.lineSequence().any { it.trim().matches(Regex("""^\[\d{1,3}:\d{2}(?:\.\d{1,3})?].+""")) }
            }
            if (usableKrc != null || usableLrc != null) {
                decodedKrc = usableKrc
                decodedLrc = usableLrc
                break
            }
        }
        val payload = KugouLyricPayload(
            decodedKrc = decodedKrc?.takeIf { it.isNotBlank() },
            decodedLrc = decodedLrc?.takeIf { it.isNotBlank() },
            translationLrc = translation?.takeIf { it.isNotBlank() },
            romaLrc = roma?.takeIf { it.isNotBlank() },
        )
        if (payload.preferredText == null) {
            return KugouCloudResult.Failure(
                "酷狗没有返回可用歌词",
                KugouCloudFailureKind.REJECTED,
            )
        }
        return KugouCloudResult.Success(payload)
    }

    fun trackUrl(
        track: KugouCloudTrack,
        quality: String,
    ): KugouCloudResult<KugouCloudTrackUrl> {
        ensureDeviceReady()
        val hash = track.hash?.takeIf { it.isNotBlank() }
            ?: return KugouCloudResult.Failure(
                "歌曲缺少可播放 hash",
                KugouCloudFailureKind.UNKNOWN_SHAPE,
            )
        val requested = quality.takeIf { it in KugouPlaybackProtocol.QUALITIES } ?: "128"
        var credential = account.apiCredential()
        if (credential != null && credential.vipToken.isBlank()) {
            refreshSession()
            credential = account.apiCredential()
        }
        var hasVip = !credential?.vipToken.isNullOrBlank()
        var lastFailure: KugouCloudResult.Failure? = null

        if (hasVip) {
            val vip = resolvePriv(track, hash, requested)
            if (vip is KugouCloudResult.Success) return vip
            lastFailure = vip as? KugouCloudResult.Failure
        }

        for (candidate in downgradeChain(requested)) {
            var root = requestPlaybackWithDeviceRecovery(
                path = "/song/url",
                query = playbackQuery(track, hash, candidate),
            ) ?: return networkFailure()
            if (isTokenExpired(root) && refreshSession()) {
                hasVip = !account.apiCredential()?.vipToken.isNullOrBlank()
                if (hasVip) {
                    val retriedVip = resolvePriv(track, hash, requested)
                    if (retriedVip is KugouCloudResult.Success) return retriedVip
                }
                root = requestPlaybackWithDeviceRecovery(
                    path = "/song/url",
                    query = playbackQuery(track, hash, candidate),
                ) ?: return networkFailure()
            }
            val selected = parseResolvedUrl(
                root = root,
                requestedQuality = candidate,
                allowTrial = false,
                resolver = "md3-rust-v5",
            )
            if (selected != null) return selected
            lastFailure = KugouCloudResult.Failure(
                "MD3 标准音源不可用（quality=$candidate，${playbackDiagnostics(root)}）",
                KugouCloudFailureKind.REJECTED,
            )
        }

        if (!hasVip) {
            val trialRoot = requestPlaybackWithDeviceRecovery(
                path = "/song/url",
                query = playbackQuery(track, hash, "128") + ("free_part" to "1"),
            )
            if (trialRoot != null) {
                val trial = parseResolvedUrl(
                    root = trialRoot,
                    requestedQuality = "128",
                    allowTrial = true,
                    resolver = "md3-rust-trial",
                    isTrial = true,
                )
                if (trial != null) return trial
            }
        }
        return lastFailure ?: KugouCloudResult.Failure(
            "MD3 在线音源不可用",
            KugouCloudFailureKind.REJECTED,
        )
    }

    private fun resolvePriv(
        track: KugouCloudTrack,
        hash: String,
        quality: String,
    ): KugouCloudResult<KugouCloudTrackUrl> {
        var root = requestPlaybackWithDeviceRecovery(
            path = "/song/url/new",
            query = playbackQuery(track, hash, quality),
        ) ?: return networkFailure()
        if (isTokenExpired(root) && refreshSession()) {
            root = requestPlaybackWithDeviceRecovery(
                path = "/song/url/new",
                query = playbackQuery(track, hash, quality),
            ) ?: return networkFailure()
        }
        val selected = parseResolvedUrl(
            root = root,
            requestedQuality = quality,
            allowTrial = false,
            resolver = "md3-rust-v6",
        ) ?: return KugouCloudResult.Failure(
            "VIP 音源未获得完整授权",
            KugouCloudFailureKind.REJECTED,
        )
        return selected
    }

    private fun requestPlaybackWithDeviceRecovery(
        path: String,
        query: List<Pair<String, String>>,
    ): JsonValue.ObjectValue? {
        var root = executeJson(path = path, query = query, bypassCache = true) ?: return null
        if (root.intAny("errcode", "error_code") == 20028) {
            registerDevice()
            root = executeJson(path = path, query = query, bypassCache = true) ?: return null
        }
        return root
    }

    private fun ensureDeviceReady() {
        synchronized(deviceLock) {
            if (!deviceReady) registerDevice()
        }
    }

    private fun registerDevice() {
        val root = executeJson(
            path = "/register/dev",
            bypassCache = true,
        )
        deviceReady = root != null && root.intAny("status") == 1
        deviceDiagnostic = if (root == null) {
            "no_response"
        } else {
            buildList {
                root.intAny("status")?.let { add("status=$it") }
                root.intAny("error_code", "errcode")?.let { add("error=$it") }
                val data = root.get("data") as? JsonValue.ObjectValue
                if (data?.get("dfid") != null) add("dfid=present")
            }.joinToString("，").ifBlank { "unknown" }
        }
    }

    private fun isTokenExpired(root: JsonValue.ObjectValue): Boolean {
        val data = root.dataObject()
        return (root.intAny("status") ?: data.intAny("status")) == 2 &&
            (root.intAny("error_code", "errcode")
                ?: data.intAny("error_code", "errcode")) == 20018
    }

    private fun parseResolvedUrl(
        root: JsonValue.ObjectValue,
        requestedQuality: String,
        allowTrial: Boolean,
        resolver: String,
        isTrial: Boolean = false,
    ): KugouCloudResult<KugouCloudTrackUrl>? {
        val data = playbackData(root) ?: return null
        if (!allowTrial) {
            val privStatus = data.intAny("priv_status")
            if (privStatus == 0) return null
            if (data.hasFailProcess()) return null
            val fileSize = data.longAny("fileSize", "file_size") ?: 0L
            if (fileSize in 1 until 200L * 1024L) return null
        }
        val selected = KugouPlaybackProtocol.selectV5Url(data, requestedQuality)
            ?: return null
        val url = resolvedCdnUrl(selected.url) ?: return null
        return KugouCloudResult.Success(
            KugouCloudTrackUrl(
                url = url,
                bitrate = selected.bitrate,
                extension = selected.extension,
                quality = selected.quality,
                resolver = resolver,
                isTrial = isTrial,
            )
        )
    }

    private fun refreshSession(): Boolean {
        val credential = account.apiCredential() ?: return false
        val root = executeJson(
            path = "/login/token",
            query = listOf(
                "token" to credential.token,
                "userid" to credential.userId,
            ),
            bypassCache = true,
        ) ?: return false
        if (root.intAny("status") != 1) return false
        val data = root.dataObject()
        val token = data.strAny("token") ?: return false
        val userId = data.strAny("userid", "user_id") ?: return false
        val fields = linkedMapOf(
            "token" to token,
            "userid" to userId,
            "dfid" to credential.dfid,
            "mid" to credential.mid,
        )
        data.strAny("vip_token", "viptoken")
            ?.takeIf { it.isNotBlank() }
            ?.let { fields["vip_token"] = it }
        data.intAny("vip_type", "vipType")
            ?.takeIf { it > 0 }
            ?.let { fields["vip_type"] = it.toString() }
        val cookie = fields.entries.joinToString("; ") { "${it.key}=${it.value}" }
        return account.replaceSessionCookie(cookie)
    }

    private fun executeTrackList(
        path: String,
        query: List<Pair<String, String>>,
        label: String,
    ): KugouCloudResult<List<KugouCloudTrack>> {
        val root = executeJson(path = path, query = query, bypassCache = true)
            ?: return networkFailure()
        listFailure(root, label)?.let { return it }
        val data = root.dataObject()
        val values = data.arrayAny("info", "tracks", "songs", "list", "audio_list")
            ?: root.arrayAny("info", "tracks", "songs", "list", "audio_list")
            ?: return KugouCloudResult.Failure("MD3 $label 结构未识别")
        val tracks = values.mapNotNull(::parseTrack)
        if (values.isNotEmpty() && tracks.isEmpty()) {
            return KugouCloudResult.Failure("MD3 $label 字段映射为 0")
        }
        return KugouCloudResult.Success(tracks)
    }

    private fun executeJson(
        path: String,
        query: List<Pair<String, String>> = emptyList(),
        method: String = "GET",
        body: String? = null,
        bypassCache: Boolean = false,
    ): JsonValue.ObjectValue? {
        val response = try {
            transport.execute(
                method = method,
                path = path,
                query = query,
                body = body,
                cookieHeader = account.sessionCookieHeader(),
                bypassCache = bypassCache,
            )
        } catch (_: Throwable) {
            return null
        }
        val parsed = JsonParser.parse(response.body)
        if (parsed !is JsonParseResult.Success) return null
        return parsed.value as? JsonValue.ObjectValue
    }

    private fun listFailure(
        root: JsonValue.ObjectValue,
        label: String,
    ): KugouCloudResult.Failure? {
        val status = root.intAny("status")
        val error = root.intAny("error_code", "errcode")
        if ((status == null || status == 1) && (error == null || error == 0)) return null
        return KugouCloudResult.Failure(
            "$label 读取失败（status=${status ?: "?"}，error=${error ?: "?"}）",
            if (status == 0 || error != null) {
                KugouCloudFailureKind.REJECTED
            } else {
                KugouCloudFailureKind.UNKNOWN_SHAPE
            }
        )
    }

    private fun playbackData(root: JsonValue.ObjectValue): JsonValue.ObjectValue? =
        when (val data = root.get("data")) {
            is JsonValue.ObjectValue -> data
            is JsonValue.ArrayValue ->
                data.values().firstOrNull() as? JsonValue.ObjectValue
            else -> root
        }

    private fun playbackQuery(
        track: KugouCloudTrack,
        hash: String,
        quality: String,
    ): List<Pair<String, String>> = buildList {
        add("hash" to hash.lowercase())
        add("quality" to quality)
        track.albumId?.takeIf { it.isNotBlank() }?.let { add("album_id" to it) }
        track.albumAudioId?.takeIf { it.isNotBlank() }?.let {
            add("album_audio_id" to it)
        }
    }

    private fun playbackDiagnostics(root: JsonValue.ObjectValue): String {
        val data = playbackData(root) ?: root
        return buildList {
            add("device=$deviceDiagnostic")
            root.intAny("status")?.let { add("status=$it") }
            root.intAny("error_code", "errcode")?.let { add("error=$it") }
            data.intAny("status")?.let { add("data_status=$it") }
            data.intAny("error_code", "errcode")?.let { add("data_error=$it") }
            data.intAny("priv_status")?.let { add("priv_status=$it") }
            if (data.get("fail_process") != null) add("fail_process=present")
            if (data.get("url") == null) add("url=missing")
        }.joinToString("，").ifBlank { "no_diagnostics" }
    }

    private fun downgradeChain(quality: String): List<String> = when (quality) {
        "viper_tape", "viper_clear", "viper_atmos" ->
            listOf(quality, "high", "flac", "320", "128")
        "high" -> listOf("high", "flac", "320", "128")
        "flac" -> listOf("flac", "320", "128")
        "320" -> listOf("320", "128")
        else -> listOf("128")
    }

    private fun JsonValue.ObjectValue.dataObject(): JsonValue.ObjectValue =
        get("data") as? JsonValue.ObjectValue ?: this

    private fun JsonValue.ObjectValue.arrayAny(vararg names: String): List<JsonValue>? {
        for (name in names) {
            val value = get(name)
            if (value is JsonValue.ArrayValue) return value.values()
            if (value is JsonValue.ObjectValue) {
                for (nestedName in names) {
                    val nested = value.get(nestedName)
                    if (nested is JsonValue.ArrayValue) return nested.values()
                }
            }
        }
        return null
    }

    private fun JsonValue.ObjectValue.strAny(vararg names: String): String? {
        for (name in names) {
            (get(name) as? JsonValue.StringValue)
                ?.value()
                ?.takeIf { it.isNotBlank() }
                ?.let { return it }
        }
        for (container in NESTED_CONTAINERS) {
            val nested = get(container) as? JsonValue.ObjectValue ?: continue
            nested.strAny(*names)?.let { return it }
        }
        return null
    }

    private fun JsonValue.ObjectValue.numAny(vararg names: String): String? {
        for (name in names) {
            when (val value = get(name)) {
                is JsonValue.NumberValue ->
                    if (value.value % 1.0 == 0.0) {
                        value.value.toLong().toString().takeIf { it != "0" }
                    } else {
                        null
                    }?.let { return it }
                is JsonValue.StringValue ->
                    value.value().takeIf { it.isNotBlank() && it != "0" }?.let { return it }
                else -> Unit
            }
        }
        return null
    }

    private fun JsonValue.ObjectValue.intAny(vararg names: String): Int? {
        for (name in names) {
            when (val value = get(name)) {
                is JsonValue.NumberValue -> return value.value.toInt()
                is JsonValue.StringValue ->
                    value.value().trim().toIntOrNull()?.let { return it }
                else -> Unit
            }
        }
        return null
    }

    private fun JsonValue.ObjectValue.longAny(vararg names: String): Long? =
        numAny(*names)?.toLongOrNull()

    private fun JsonValue.ObjectValue.hasFailProcess(): Boolean =
        when (val value = get("fail_process")) {
            is JsonValue.ArrayValue -> value.values().any {
                (it as? JsonValue.StringValue)?.value()?.isNotBlank() == true
            }
            is JsonValue.StringValue -> value.value().isNotBlank()
            else -> false
        }

    private fun parseTrack(value: JsonValue): KugouCloudTrack? {
        val obj = value as? JsonValue.ObjectValue ?: return null
        // Playlist rows expose only a "Artist - Title.mp3" name plus singerinfo[]/albuminfo.
        val explicitTitle = obj.directStrAny("songname", "SongName")
        val rawTitle = explicitTitle
            ?: obj.strAny("ori_audio_name", "FileName", "filename", "name", "audio_name")
            ?: return null
        var title = stripKugouAudioExtension(rawTitle)
        if (title.isBlank()) return null
        var artist = obj.artistNames()
            ?: obj.strAny("author_name", "SingerName", "singername", "singer_name", "artist_name").orEmpty()
        if (explicitTitle == null) {
            val dash = title.indexOf(" - ")
            if (dash > 0) {
                val prefix = title.substring(0, dash).trim()
                val rest = title.substring(dash + 3).trim()
                if (artist.isBlank() && prefix.isNotBlank()) artist = prefix
                if (rest.isNotBlank()) title = rest
            }
        } else {
            val prefix = artist.trim().takeIf { it.isNotBlank() }?.let { "$it - " }
            if (prefix != null && title.startsWith(prefix, ignoreCase = true)) {
                title = title.removePrefix(prefix).trim().ifBlank { title }
            }
        }
        val albumInfo = (obj.get("albuminfo") ?: obj.get("album_info")) as? JsonValue.ObjectValue
        val album = obj.directStrAny("album_name", "AlbumName", "albumname")
            ?: albumInfo?.directStrAny("name", "album_name", "AlbumName")
            ?: obj.strAny("album_name", "AlbumName", "albumname").orEmpty()
        return KugouCloudTrack(
            title = title.trim(),
            artist = artist.trim(),
            hash = obj.strAny("hash", "FileHash", "Hash128", "hash_128"),
            albumAudioId = obj.numAny(
                "album_audio_id",
                "AlbumAudioID",
                "MixSongID",
                "mixsongid",
            ),
            album = album,
            albumId = obj.numAny("album_id", "AlbumID", "albumid"),
            durationMs = obj.durationMs(),
            coverUrl = secureUrl(
                obj.strAny(
                    "sizable_cover",
                    "Image",
                    "imgurl",
                    "img",
                    "cover",
                    "image",
                )
            ),
            privilege = obj.intAny("privilege", "Privilege") ?: 0,
            payType = obj.intAny("pay_type", "PayType") ?: 0,
            artistId = obj.numAny("author_id", "SingerId", "singerid"),
            songId = obj.numAny("songid", "song_id", "SongId", "SongID"),
            curMark = obj.strAny("cur_mark", "curMark"),
            fileId = obj.numAny("fileid", "file_id"),
        )
    }

    private fun JsonValue.ObjectValue.directStrAny(vararg names: String): String? =
        names.firstNotNullOfOrNull { key ->
            (get(key) as? JsonValue.StringValue)?.value()?.trim()?.takeIf(String::isNotBlank)
        }

    private fun JsonValue.ObjectValue.artistNames(): String? {
        for (key in listOf("singerinfo", "Singers", "singers", "authors")) {
            val rows = (get(key) as? JsonValue.ArrayValue)?.values() ?: continue
            val names = rows.mapNotNull { row ->
                (row as? JsonValue.ObjectValue)
                    ?.directStrAny("name", "author_name", "singer_name", "artist_name")
            }
            if (names.isNotEmpty()) return names.joinToString("、")
        }
        return null
    }

    private fun parsePlaylist(value: JsonValue): KugouCloudPlaylist? {
        val obj = value as? JsonValue.ObjectValue ?: return null
        val name = obj.strAny("listname", "name", "specialname") ?: return null
        return KugouCloudPlaylist(
            name = name,
            count = obj.intAny("count", "songcount", "song_count") ?: 0,
            listId = obj.numAny("listid", "list_id"),
            globalCollectionId = obj.numAny(
                "global_collection_id",
                "gid",
                "specialid",
            ),
            coverUrl = secureUrl(obj.strAny("pic", "img", "imgurl", "cover")),
            isDefaultFavorite = obj.intAny("is_def", "isDef") == 2,
        )
    }

    private fun parseCloudDriveTrack(value: JsonValue): KugouCloudDriveTrack? {
        val obj = value as? JsonValue.ObjectValue ?: return null
        val filename = obj.strAny("filename", "FileName", "name").orEmpty()
        val cleanFilename = filename.replace(
            Regex("\\.(mp3|flac|wav|ape|m4a|ogg|aac|wma|opus)$", RegexOption.IGNORE_CASE),
            "",
        )
        var title = obj.strAny("songname", "SongName", "audio_name").orEmpty()
        var artist = obj.strAny("singername", "singer", "artist", "author_name").orEmpty()
        if (title.isBlank()) {
            val separator = cleanFilename.indexOf(" - ")
            if (separator > 0) {
                if (artist.isBlank()) {
                    artist = cleanFilename.substring(0, separator).trim()
                }
                title = cleanFilename.substring(separator + 3).trim()
            } else {
                title = cleanFilename.trim()
            }
        }
        if (title.isBlank()) title = "未知歌曲"
        if (artist.isBlank()) artist = "未知歌手"
        val hash = obj.strAny("hash", "FileHash", "Hash128", "hash_128")
        return KugouCloudDriveTrack(
            title = title,
            artist = artist,
            hash = hash,
            albumAudioId = obj.numAny(
                "album_audio_id",
                "AlbumAudioID",
                "mixsongid",
            ),
            albumId = obj.numAny("album_id", "AlbumID", "albumid"),
            audioId = obj.numAny("audio_id", "audioId"),
            kvId = obj.numAny("kv_id", "fileid", "file_id"),
            filename = cleanFilename.takeIf { it.isNotBlank() },
            fileSizeBytes = obj.longAny("filesize", "fileSize", "size") ?: 0L,
            durationMs = obj.cloudDriveDurationMs(),
            coverUrl = secureUrl(
                obj.strAny("sizable_cover", "img", "imgurl", "cover", "image")
            ),
        )
    }

    private fun parseCloudDriveUrl(root: JsonValue.ObjectValue): String? {
        val data = root.get("data")
        val candidates = buildList {
            when (data) {
                is JsonValue.ObjectValue -> {
                    when (val url = data.get("url")) {
                        is JsonValue.StringValue -> add(url.value())
                        is JsonValue.ArrayValue -> addAll(
                            url.values().mapNotNull {
                                (it as? JsonValue.StringValue)?.value()
                            }
                        )
                        else -> Unit
                    }
                }
                is JsonValue.ArrayValue -> {
                    data.values().forEach { item ->
                        val obj = item as? JsonValue.ObjectValue ?: return@forEach
                        when (val url = obj.get("url")) {
                            is JsonValue.StringValue -> add(url.value())
                            is JsonValue.ArrayValue -> addAll(
                                url.values().mapNotNull {
                                    (it as? JsonValue.StringValue)?.value()
                                }
                            )
                            else -> Unit
                        }
                    }
                }
                else -> Unit
            }
            when (val url = root.get("url")) {
                is JsonValue.StringValue -> add(url.value())
                is JsonValue.ArrayValue -> addAll(
                    url.values().mapNotNull {
                        (it as? JsonValue.StringValue)?.value()
                    }
                )
                else -> Unit
            }
        }
        return candidates.asSequence()
            .mapNotNull(::resolvedCdnUrl)
            .firstOrNull()
    }

    private fun JsonValue.ObjectValue.cloudDriveDurationMs(): Long? {
        val raw = numAny(
            "duration",
            "timelength",
            "time_length",
            "timelen",
            "Duration",
            "timeLength",
        ) ?: return null
        val value = raw.toDoubleOrNull() ?: return null
        if (value <= 0.0) return null
        return when {
            value < 1_000.0 -> (value * 1000.0).toLong()
            value < 10_000.0 -> value.toLong()
            else -> value.toLong()
        }
    }

    private fun JsonValue.ObjectValue.cloudArray(vararg names: String): List<JsonValue>? {
        for (name in names) {
            when (val value = get(name)) {
                is JsonValue.ArrayValue -> return value.values()
                is JsonValue.StringValue -> {
                    val parsed = JsonParser.parse(value.value())
                    if (parsed is JsonParseResult.Success) {
                        when (val decoded = parsed.value) {
                            is JsonValue.ArrayValue -> return decoded.values()
                            is JsonValue.ObjectValue -> {
                                for (nestedName in names) {
                                    val nested = decoded.get(nestedName)
                                    if (nested is JsonValue.ArrayValue) return nested.values()
                                }
                            }
                            else -> Unit
                        }
                    }
                }
                else -> Unit
            }
        }
        return null
    }

    private fun JsonValue.ObjectValue.cloudPayloadObject(): JsonValue.ObjectValue? =
        when (val value = get("data")) {
            is JsonValue.ObjectValue -> value
            is JsonValue.StringValue -> {
                val parsed = JsonParser.parse(value.value())
                ((parsed as? JsonParseResult.Success)?.value as? JsonValue.ObjectValue)
            }
            else -> null
        }

    private fun JsonValue.ObjectValue.cloudPayloadArray(
        vararg names: String,
    ): List<JsonValue>? =
        when (val value = get("data")) {
            is JsonValue.ArrayValue -> value.values()
            is JsonValue.ObjectValue -> value.cloudArray(*names)
            is JsonValue.StringValue -> {
                val parsed = JsonParser.parse(value.value())
                when (val decoded = (parsed as? JsonParseResult.Success)?.value) {
                    is JsonValue.ArrayValue -> decoded.values()
                    is JsonValue.ObjectValue -> decoded.cloudArray(*names)
                    else -> null
                }
            }
            else -> null
        }

    private fun parseLyricCandidates(root: JsonValue.ObjectValue?): List<LyricCandidate> {
        if (root == null) return emptyList()
        val data = root.get("data") as? JsonValue.ObjectValue
        val arrays = listOfNotNull(
            data?.get("candidates") as? JsonValue.ArrayValue,
            root.get("candidates") as? JsonValue.ArrayValue,
            data?.get("info") as? JsonValue.ArrayValue,
            root.get("info") as? JsonValue.ArrayValue,
        )
        val output = mutableListOf<LyricCandidate>()
        for (array in arrays) {
            for (value in array.values()) {
                val obj = value as? JsonValue.ObjectValue ?: continue
                val id = obj.strAny("id", "lyric_id")
                    ?: obj.numAny("id", "lyric_id")
                    ?: continue
                if (output.any { it.id == id }) continue
                output += LyricCandidate(
                    id = id,
                    accessKey = obj.strAny("accesskey", "access_key")
                        ?: obj.numAny("accesskey", "access_key"),
                )
            }
            if (output.isNotEmpty()) break
        }
        return output
    }

    private fun fetchLyricDocument(
        candidate: LyricCandidate,
        fmt: String,
    ): JsonValue.ObjectValue? = executeJson(
        path = "/lyric",
        query = buildList {
            add("id" to candidate.id)
            add("fmt" to fmt)
            add("decode" to "true")
            candidate.accessKey?.takeIf { it.isNotBlank() }?.let {
                add("accesskey" to it)
            }
        },
        bypassCache = true,
    )?.let { root ->
        (root.get("data") as? JsonValue.ObjectValue) ?: root
    }

    private fun lyricDocumentText(
        document: JsonValue.ObjectValue?,
        krc: Boolean,
    ): String? {
        val obj = document ?: return null
        val data = (obj.get("data") as? JsonValue.ObjectValue) ?: obj
        return if (krc) {
            data.strAny(
                "decodeKrcContent",
                "decoded_krc_content",
                "krcContent",
                "decodeContent",
                "decoded_content",
            )
        } else {
            data.strAny(
                "decodeContent",
                "decoded_content",
                "content",
                "lrcContent",
                "lyrics",
            )
        }
    }

    private fun lrcDocumentTranslation(document: JsonValue.ObjectValue?): String? {
        val obj = document ?: return null
        val data = (obj.get("data") as? JsonValue.ObjectValue) ?: obj
        return data.strAny(
            "translated_content",
            "translatedContent",
            "trans",
            "lrcContentChi",
        )
    }

    @OptIn(ExperimentalEncodingApi::class)
    private fun extractKrcTranslations(
        krcContent: String,
    ): Pair<String?, String?>? {
        val languageMatch = Regex("""\[language:([^\]]*)]""").find(krcContent) ?: return null
        val rawBase64 = languageMatch.groupValues[1].trim()
        if (rawBase64.isEmpty()) return null
        val padding = "=".repeat((4 - rawBase64.length % 4) % 4)
        val decoded = runCatching {
            Base64.Default.decode(rawBase64 + padding).decodeToString()
        }.getOrNull() ?: return null
        val parsed = JsonParser.parse(decoded) as? JsonParseResult.Success ?: return null
        val root = parsed.value as? JsonValue.ObjectValue ?: return null
        val content = root.get("content") as? JsonValue.ArrayValue ?: return null
        val lineStarts = Regex("""(?m)^\[(\d+),(\d+)]""")
            .findAll(krcContent)
            .mapNotNull { it.groupValues[1].toLongOrNull() }
            .toList()
        if (lineStarts.isEmpty()) return null

        var translationEntry: JsonValue.ObjectValue? = null
        var romaEntry: JsonValue.ObjectValue? = null
        for (value in content.values()) {
            val entry = value as? JsonValue.ObjectValue ?: continue
            val lyricContent = entry.get("lyricContent") as? JsonValue.ArrayValue ?: continue
            val rows = lyricContent.values()
            val syllableStyle = rows.any { row ->
                (row as? JsonValue.ArrayValue)?.values()?.size?.let { it > 1 } == true
            }
            val hasText = rows.any { row ->
                (row as? JsonValue.ArrayValue)?.values()?.any { cell ->
                    (cell as? JsonValue.StringValue)?.value()?.isNotBlank() == true
                } == true
            }
            if (syllableStyle) {
                if (romaEntry == null) romaEntry = entry
            } else if (hasText) {
                if (translationEntry == null) translationEntry = entry
            }
        }

        fun buildLrc(entry: JsonValue.ObjectValue?): String? {
            val lyricContent = entry?.get("lyricContent") as? JsonValue.ArrayValue ?: return null
            val rows = lyricContent.values()
            val count = minOf(lineStarts.size, rows.size)
            val builder = StringBuilder()
            for (index in 0 until count) {
                val row = rows[index] as? JsonValue.ArrayValue ?: continue
                val text = row.values()
                    .mapNotNull { (it as? JsonValue.StringValue)?.value() }
                    .joinToString(" ")
                    .trim()
                if (text.isEmpty()) continue
                builder.append('[')
                val start = lineStarts[index]
                val minutes = start / 60_000L
                val seconds = (start % 60_000L) / 1_000L
                val millis = start % 1_000L
                builder.append(minutes.toString().padStart(2, '0'))
                builder.append(':')
                builder.append(seconds.toString().padStart(2, '0'))
                builder.append('.')
                builder.append(millis.toString().padStart(3, '0'))
                builder.append(']')
                builder.append(text)
                builder.append('\n')
            }
            return builder.toString().trimEnd().takeIf { it.isNotEmpty() }
        }

        return buildLrc(translationEntry) to buildLrc(romaEntry)
    }

    private fun JsonValue.ObjectValue.durationMs(): Long? {
        val raw = numAny(
            "timelength",
            "timelen",
            "time_length",
            "Duration",
            "duration",
            "HQDuration",
        ) ?: return null
        val value = raw.toDoubleOrNull() ?: return null
        if (value <= 0.0) return null
        return if (value > 10_000.0) value.toLong() else (value * 1000.0).toLong()
    }

    private fun secureUrl(value: String?): String? {
        val trimmed = value?.replace("{size}", "400")?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: return null
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            return null
        }
        return trimmed.replaceFirst("http://", "https://")
    }

    /** Playback must preserve the CDN scheme returned by MD3Music. */
    private fun resolvedCdnUrl(value: String?): String? {
        val trimmed = value?.trim()?.takeIf { it.isNotBlank() } ?: return null
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            return null
        }
        return trimmed
    }

    private fun networkFailure() = KugouCloudResult.Failure(
        "MD3 Rust Core 网络请求失败",
        KugouCloudFailureKind.NETWORK,
    )

    private companion object {
        val NESTED_CONTAINERS = listOf(
            "base",
            "audio_info",
            "album_info",
            "albuminfo",
            "song_info",
            "info",
            "rec_song_info",
            "audio",
        )
    }

    private data class LyricCandidate(
        val id: String,
        val accessKey: String?,
    )
}
