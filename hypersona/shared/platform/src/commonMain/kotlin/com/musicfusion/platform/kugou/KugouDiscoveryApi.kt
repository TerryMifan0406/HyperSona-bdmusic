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

/**
 * Shared discovery protocols migrated from MD3Music's latest Rust modules.
 *
 * This layer is deliberately UI-independent. It contains request signing,
 * endpoint parameters and defensive response parsing only; Compose pages are
 * added in later stages.
 */
class KugouDiscoveryApi(
    transport: HttpTransport,
    private val identity: KugouQrClientIdentity = KugouQrClientIdentity.DOCUMENTED,
    private val clock: KugouClock = SystemKugouClock
) {
    private val client = NetworkClient(transport, MAX_RESPONSE_BYTES)

    fun searchSongs(
        keyword: String,
        page: Int = 1,
        pageSize: Int = 30,
        credential: KugouApiCredential? = null
    ): KugouCloudResult<KugouDiscoveryPage<KugouCloudTrack>> {
        if (keyword.isBlank()) return emptySearchPage(page, pageSize)
        val safePage = page.coerceAtLeast(1)
        val safePageSize = pageSize.coerceIn(1, 100)
        val root = executeGet(
            path = "/song_search_v2",
            extraParams = linkedMapOf(
                "keyword" to keyword,
                "page" to safePage.toString(),
                "pagesize" to safePageSize.toString(),
                "platform" to "WebFilter",
                "iscorrection" to "1",
                "albumhide" to "0",
                "nocollect" to "0"
            ),
            credential = credential,
            router = "songsearch.kugou.com"
        ) ?: return networkFailure()
        failureFromRoot(root)?.let { return it }
        val data = root.objectField("data")
            ?: return KugouCloudResult.Failure("搜索响应缺少 data")
        val values = data.arrayAny("lists", "info", "songs", "list")
            ?: return KugouCloudResult.Failure("搜索响应结构未识别")
        return KugouCloudResult.Success(
            KugouDiscoveryPage(
                items = values.mapNotNull(::parseTrack),
                page = data.intAny("page") ?: safePage,
                pageSize = data.intAny("pagesize") ?: safePageSize,
                total = data.intAny("total") ?: values.size
            )
        )
    }

    fun searchSuggestions(
        keyword: String,
        credential: KugouApiCredential? = null
    ): KugouCloudResult<KugouSearchSuggestions> {
        if (keyword.isBlank()) {
            return KugouCloudResult.Success(KugouSearchSuggestions(keyword, emptyList()))
        }
        val root = executeGet(
            path = "/v2/getSearchTip",
            extraParams = linkedMapOf(
                "keyword" to keyword,
                "AlbumTipCount" to "10",
                "CorrectTipCount" to "10",
                "MVTipCount" to "10",
                "MusicTipCount" to "10",
                "radiotip" to "1"
            ),
            credential = credential,
            router = "searchtip.kugou.com"
        ) ?: return networkFailure()
        failureFromRoot(root)?.let { return it }
        val data = root.objectField("data")
        val values = data?.arrayAny("lists", "info", "suggestions", "list")
            ?: (root.get("data") as? JsonValue.ArrayValue)?.values()
            ?: emptyList()
        val items = values.mapNotNull { value ->
            when (value) {
                is JsonValue.StringValue -> sanitize(value.value())
                is JsonValue.ObjectValue ->
                    value.strAny("keyword", "name", "word", "content")
                        ?.let(::sanitize)
                else -> null
            }
        }.filter { it.isNotBlank() }
        return KugouCloudResult.Success(KugouSearchSuggestions(keyword, items))
    }

    fun searchArtists(
        keyword: String,
        page: Int = 1,
        pageSize: Int = 30,
        credential: KugouApiCredential? = null
    ): KugouCloudResult<KugouDiscoveryPage<KugouArtistSummary>> {
        if (keyword.isBlank()) {
            return KugouCloudResult.Success(
                KugouDiscoveryPage(emptyList(), page, pageSize, 0)
            )
        }
        val safePage = page.coerceAtLeast(1)
        val safePageSize = pageSize.coerceIn(1, 100)
        val root = executeGet(
            path = "/api/v3/search/singer",
            extraParams = linkedMapOf(
                "keyword" to keyword,
                "page" to safePage.toString(),
                "pagesize" to safePageSize.toString(),
                "showtype" to "14",
                "highlight" to "em",
                "plat" to "0",
                "sver" to "5"
            ),
            credential = credential,
            router = "msearchcdn.kugou.com"
        ) ?: return networkFailure()
        failureFromRoot(root)?.let { return it }
        val data = root.objectField("data") ?: root
        val values = data.arrayAny("lists", "info", "artists", "singers", "list")
            ?: return KugouCloudResult.Failure("歌手搜索响应结构未识别")
        return KugouCloudResult.Success(
            KugouDiscoveryPage(
                items = values.mapNotNull(::parseArtist),
                page = data.intAny("page") ?: safePage,
                pageSize = data.intAny("pagesize") ?: safePageSize,
                total = data.intAny("total") ?: values.size
            )
        )
    }

    fun searchAlbums(
        keyword: String,
        page: Int = 1,
        pageSize: Int = 30,
        credential: KugouApiCredential? = null
    ): KugouCloudResult<KugouDiscoveryPage<KugouAlbumSummary>> {
        if (keyword.isBlank()) {
            return KugouCloudResult.Success(
                KugouDiscoveryPage(emptyList(), page, pageSize, 0)
            )
        }
        val safePage = page.coerceAtLeast(1)
        val safePageSize = pageSize.coerceIn(1, 100)
        val root = executeGet(
            path = "/api/v3/search/album",
            extraParams = linkedMapOf(
                "keyword" to keyword,
                "page" to safePage.toString(),
                "pagesize" to safePageSize.toString(),
                "iscorrection" to "1",
                "highlight" to "em",
                "plat" to "0"
            ),
            credential = credential,
            router = "msearch.kugou.com"
        ) ?: return networkFailure()
        failureFromRoot(root)?.let { return it }
        val data = root.objectField("data") ?: root
        val values = data.arrayAny("lists", "info", "albums", "list")
            ?: return KugouCloudResult.Failure("专辑搜索响应结构未识别")
        return KugouCloudResult.Success(
            KugouDiscoveryPage(
                items = values.mapNotNull(::parseAlbum),
                page = data.intAny("page") ?: safePage,
                pageSize = data.intAny("pagesize") ?: safePageSize,
                total = data.intAny("total") ?: values.size
            )
        )
    }

    fun personalFm(
        request: KugouPersonalFmRequest,
        credential: KugouApiCredential? = null
    ): KugouCloudResult<List<KugouCloudTrack>> {
        val clienttime = clock.nowEpochMillis()
        val body = buildPersonalFmBody(
            clienttime = clienttime,
            identity = identity,
            credential = credential,
            request = request,
        )
        val root = executePost(
            path = "/v2/personal_recommend",
            body = body,
            credential = credential,
            router = "persnfm.service.kugou.com",
        ) ?: return networkFailure()
        failureFromRoot(root)?.let { return it }
        val data = root.objectField("data") ?: root
        val values = data.arrayAny("song_list", "songs", "list", "info")
            ?: return KugouCloudResult.Failure("私人 FM 响应结构未识别")
        return KugouCloudResult.Success(values.mapNotNull(::parseTrack))
    }

    fun songComments(
        mixSongId: String,
        page: Int = 1,
        pageSize: Int = 30,
        credential: KugouApiCredential? = null
    ): KugouCloudResult<KugouCommentPage> {
        if (mixSongId.isBlank()) {
            return KugouCloudResult.Failure("歌曲缺少评论 ID")
        }
        val safePage = page.coerceAtLeast(1)
        val safePageSize = pageSize.coerceIn(1, 50)
        val root = executePostQuery(
            path = "/mcomment/v1/cmtlist",
            extraParams = linkedMapOf(
                "mixsongid" to mixSongId,
                "need_show_image" to "1",
                "p" to safePage.toString(),
                "pagesize" to safePageSize.toString(),
                "show_classify" to "1",
                "show_hotword_list" to "1",
                "extdata" to "0",
                "code" to "fc4be23b4e972707f36b8a828a93ba8a",
            ),
            credential = credential,
        ) ?: return networkFailure()
        failureFromRoot(root)?.let { return it }
        val data = root.objectField("data") ?: root
        val values = data.arrayAny("list", "comments", "cmt_list")
            ?: return KugouCloudResult.Failure("评论响应结构未识别")
        val hotValues = commentArray(data, "weight_list", "hot_list") +
            commentArray(data, "star_cmts", "star_comment")
        val comments = values.mapNotNull { parseComment(it) }
        val hotComments = hotValues.mapNotNull { parseComment(it, isHot = true) }
            .distinctBy { it.id }
        return KugouCloudResult.Success(
            KugouCommentPage(
                comments = comments,
                hotComments = hotComments,
                total = data.intAny("total", "count", "comment_count", "comments_num")
                    ?: comments.size,
                childrenId = data.strAny("childrenid"),
            )
        )
    }

    fun sendSongComment(
        request: KugouCommentPostRequest,
        credential: KugouApiCredential? = null,
    ): KugouCloudResult<KugouCommentWriteReceipt> {
        if (request.content.isBlank()) {
            return KugouCloudResult.Failure("评论内容不能为空")
        }
        val apiCredential = credential ?: return KugouCloudResult.NoCredential()
        val specialId = request.specialId?.takeIf { it.isNotBlank() }
            ?: resolveCommentChildrenId(request.mixSongId, apiCredential)
            ?: return KugouCloudResult.Failure("无法解析歌曲评论 ID")
        val spec = KugouCommentProtocol.send(
            clienttime = clock.nowEpochMillis() / 1000L,
            credential = apiCredential,
            content = request.content,
            childrenId = specialId,
            songTitle = request.songTitle,
            mixSongId = request.mixSongId,
            title = request.title,
        )
        val root = executeCommentWrite(spec, apiCredential) ?: return networkFailure()
        return commentWriteResult(root)
    }

    fun replySongComment(
        request: KugouCommentReplyRequest,
        credential: KugouApiCredential? = null,
    ): KugouCloudResult<KugouCommentWriteReceipt> {
        if (request.content.isBlank()) {
            return KugouCloudResult.Failure("回复内容不能为空")
        }
        if (request.topCommentId.isBlank()) {
            return KugouCloudResult.Failure("回复目标无效")
        }
        val apiCredential = credential ?: return KugouCloudResult.NoCredential()
        val specialId = request.specialId?.takeIf { it.isNotBlank() }
            ?: resolveCommentChildrenId(request.mixSongId, apiCredential)
            ?: return KugouCloudResult.Failure("无法解析歌曲评论 ID")
        val spec = KugouCommentProtocol.reply(
            clienttime = clock.nowEpochMillis() / 1000L,
            credential = apiCredential,
            content = request.content,
            childrenId = specialId,
            songTitle = request.songTitle,
            topCommentId = request.topCommentId,
            replyCommentId = request.replyCommentId,
            replyUserName = request.replyUserName,
            replyContent = request.replyContent,
        )
        val root = executeCommentWrite(spec, apiCredential) ?: return networkFailure()
        return commentWriteResult(root)
    }

    fun deleteSongComment(
        request: KugouCommentDeleteRequest,
        credential: KugouApiCredential? = null,
    ): KugouCloudResult<KugouCommentWriteReceipt> {
        if (request.commentId.isBlank()) {
            return KugouCloudResult.Failure("评论 ID 为空")
        }
        val apiCredential = credential ?: return KugouCloudResult.NoCredential()
        val specialId = request.specialId?.takeIf { it.isNotBlank() }
            ?: resolveCommentChildrenId(request.mixSongId, apiCredential)
            ?: return KugouCloudResult.Failure("无法解析歌曲评论 ID")
        val spec = KugouCommentProtocol.delete(
            clienttime = clock.nowEpochMillis() / 1000L,
            credential = apiCredential,
            commentId = request.commentId,
            childrenId = specialId,
            topCommentId = request.topCommentId,
        )
        val root = executeCommentWrite(spec, apiCredential) ?: return networkFailure()
        return commentWriteResult(root)
    }

    fun mixedSearch(
        keyword: String,
        credential: KugouApiCredential? = null
    ): KugouCloudResult<KugouMixedSearchResult> {
        if (keyword.isBlank()) {
            return KugouCloudResult.Success(
                KugouMixedSearchResult(null, emptyList(), emptyList(), emptyList(), emptyList())
            )
        }
        val timeMs = clock.nowEpochMillis()
        val requestId = md5HexUtf8(
            "bdaa53d04e7475feb9024164a47032f9$timeMs"
        ) + "_0"
        val root = executeGet(
            path = "/v3/search/mixed",
            extraParams = linkedMapOf(
                "ab_tag" to "0",
                "ability" to "511",
                "albumhide" to "0",
                "apiver" to "22",
                "area_code" to "1",
                "clientver" to "20125",
                "cursor" to "0",
                "is_gpay" to "0",
                "iscorrection" to "1",
                "keyword" to keyword,
                "nocollect" to "0",
                "osversion" to "16.5",
                "platform" to "IOSFilter",
                "recver" to "2",
                "req_ai" to "1",
                "requestid" to requestId,
                "search_ability" to "3",
                "sec_aggre" to "1",
                "sec_aggre_bitmap" to "0",
                "style_type" to "3",
                "tag" to "em"
            ),
            credential = credential,
            router = "complexsearch.kugou.com",
            extraHeaders = listOf(HttpHeader.of("kg-clienttimems", timeMs.toString()))
        ) ?: return networkFailure()
        failureFromRoot(root)?.let { return it }
        val data = root.objectField("data") ?: root
        val songs = data.arrayAny("songs", "song_list", "lists")
            ?.mapNotNull(::parseTrack)
            .orEmpty()
        val albums = data.arrayAny("albums", "album_list")
            ?.mapNotNull(::parseAlbum)
            .orEmpty()
        val artists = data.arrayAny("artists", "author_list", "singers")
            ?.mapNotNull(::parseArtist)
            .orEmpty()
        val playlists = data.arrayAny("playlists", "special_list", "playlist_list")
            ?.mapNotNull(::parsePlaylist)
            .orEmpty()
        return KugouCloudResult.Success(
            KugouMixedSearchResult(
                correctedKeyword = data.strAny("correctiontip", "corrected_keyword")
                    ?.takeIf { it.isNotBlank() },
                songs = songs,
                albums = albums,
                artists = artists,
                playlists = playlists
            )
        )
    }

    fun rankList(
        credential: KugouApiCredential? = null
    ): KugouCloudResult<List<KugouRankSummary>> {
        val root = executeGet(
            path = "/ocean/v6/rank/list",
            extraParams = linkedMapOf(
                "plat" to "2",
                "withsong" to "1",
                "parentid" to "0"
            ),
            credential = credential
        ) ?: return networkFailure()
        failureFromRoot(root)?.let { return it }
        val data = root.objectField("data")
            ?: return KugouCloudResult.Failure("排行榜响应缺少 data")
        val values = data.arrayAny("info", "list", "ranks")
            ?: return KugouCloudResult.Failure("排行榜响应结构未识别")
        return KugouCloudResult.Success(values.mapNotNull(::parseRank))
    }

    fun rankInfo(
        rankId: String,
        credential: KugouApiCredential? = null
    ): KugouCloudResult<KugouRankSummary> {
        if (rankId.isBlank()) return KugouCloudResult.Failure("排行榜 id 为空")
        val root = executeGet(
            path = "/ocean/v6/rank/info",
            extraParams = linkedMapOf(
                "rank_cid" to "0",
                "rankid" to rankId,
                "with_album_img" to "1",
                "zone" to ""
            ),
            credential = credential
        ) ?: return networkFailure()
        failureFromRoot(root)?.let { return it }
        val data = root.objectField("data") ?: root
        val rankObject = data.objectField("info")
            ?: data.arrayAny("info", "list")?.firstOrNull() as? JsonValue.ObjectValue
            ?: data
        val rank = parseRank(rankObject)
            ?: return KugouCloudResult.Failure("排行榜详情结构未识别")
        return KugouCloudResult.Success(rank)
    }

    fun rankSongs(
        rankId: String,
        page: Int = 1,
        pageSize: Int = 30,
        credential: KugouApiCredential? = null
    ): KugouCloudResult<KugouDiscoveryPage<KugouCloudTrack>> {
        if (rankId.isBlank()) return KugouCloudResult.Failure("排行榜 id 为空")
        val safePage = page.coerceAtLeast(1)
        val safePageSize = pageSize.coerceIn(1, 100)
        val body = buildString {
            append("{\"show_portrait_mv\":1,\"show_type_total\":1,")
            append("\"filter_original_remarks\":1,\"area_code\":1,")
            append("\"pagesize\":"); append(safePageSize)
            append(",\"rank_cid\":0,\"type\":1,\"page\":"); append(safePage)
            append(",\"rank_id\":\""); append(jsonEscape(rankId)); append("\"}")
        }
        val root = executePost(
            path = "/openapi/kmr/v2/rank/audio",
            body = body,
            credential = credential,
            router = null,
            extraHeaders = listOf(HttpHeader.of("kg-tid", "369"))
        ) ?: return networkFailure()
        failureFromRoot(root)?.let { return it }
        val data = root.objectField("data")
            ?: return KugouCloudResult.Failure("排行榜歌曲响应缺少 data")
        val values = data.arrayAny("songlist", "list", "songs")
            ?: return KugouCloudResult.Failure("排行榜歌曲结构未识别")
        return KugouCloudResult.Success(
            KugouDiscoveryPage(
                items = values.mapNotNull(::parseTrack),
                page = safePage,
                pageSize = safePageSize,
                total = data.intAny("total") ?: values.size
            )
        )
    }

    fun newAlbums(
        page: Int = 1,
        pageSize: Int = 30,
        credential: KugouApiCredential? = null
    ): KugouCloudResult<KugouDiscoveryPage<KugouAlbumSummary>> {
        val safePage = page.coerceAtLeast(1)
        val safePageSize = pageSize.coerceIn(1, 100)
        val body = buildString {
            append("{\"apiver\":20,\"token\":\"")
            append(jsonEscape(credential?.token.orEmpty()))
            append("\",\"page\":"); append(safePage)
            append(",\"pagesize\":"); append(safePageSize)
            append(",\"withpriv\":1}")
        }
        val root = executePost(
            path = "/musicadservice/v1/mobile_newalbum_sp",
            body = body,
            credential = credential
        ) ?: return networkFailure()
        failureFromRoot(root)?.let { return it }
        val data = root.objectField("data")
            ?: return KugouCloudResult.Failure("新碟响应缺少 data")
        val values = data.arrayAny("chn", "info", "list", "albums")
            ?: return KugouCloudResult.Failure("新碟响应结构未识别")
        return KugouCloudResult.Success(
            KugouDiscoveryPage(
                items = values.mapNotNull(::parseAlbum),
                page = safePage,
                pageSize = safePageSize,
                total = data.intAny("total") ?: values.size
            )
        )
    }

    fun albumDetail(
        albumId: String,
        credential: KugouApiCredential? = null
    ): KugouCloudResult<KugouAlbumSummary> {
        if (albumId.isBlank()) return KugouCloudResult.Failure("专辑 id 为空")
        val body =
            """{"data":[{"album_id":"${jsonEscape(albumId)}"}],"is_buy":0,"fields":"album_id,album_name,publish_date,sizable_cover,intro,language,is_publish,heat,type,quality,authors,exclusive,author_name,trans_param,gid"}"""
        val root = executePost(
            path = "/kmr/v2/albums",
            body = body,
            credential = credential,
            router = "openapi.kugou.com",
            extraHeaders = listOf(HttpHeader.of("kg-tid", "255"))
        ) ?: return networkFailure()
        failureFromRoot(root)?.let { return it }
        val data = root.objectField("data") ?: root
        val value = data.arrayAny("info", "list", "albums")?.firstOrNull()
            ?: (data.get("data") as? JsonValue.ArrayValue)?.values()?.firstOrNull()
            ?: data
        val album = parseAlbum(value)
            ?: return KugouCloudResult.Failure("专辑详情结构未识别")
        return KugouCloudResult.Success(album)
    }

    fun albumSongs(
        albumId: String,
        page: Int = 1,
        pageSize: Int = 30,
        credential: KugouApiCredential? = null
    ): KugouCloudResult<KugouDiscoveryPage<KugouCloudTrack>> {
        if (albumId.isBlank()) return KugouCloudResult.Failure("专辑 id 为空")
        val safePage = page.coerceAtLeast(1)
        val safePageSize = pageSize.coerceIn(1, 100)
        val body =
            """{"album_id":"${jsonEscape(albumId)}","is_buy":"","page":$safePage,"pagesize":$safePageSize}"""
        val root = executePost(
            path = "/v1/album_audio/lite",
            body = body,
            credential = credential,
            router = "openapi.kugou.com",
            extraHeaders = listOf(HttpHeader.of("kg-tid", "255"))
        ) ?: return networkFailure()
        failureFromRoot(root)?.let { return it }
        val data = root.objectField("data")
            ?: return KugouCloudResult.Failure("专辑歌曲响应缺少 data")
        val values = data.arrayAny("songs", "list", "info")
            ?: return KugouCloudResult.Failure("专辑歌曲结构未识别")
        return KugouCloudResult.Success(
            KugouDiscoveryPage(
                items = values.mapNotNull(::parseTrack),
                page = safePage,
                pageSize = safePageSize,
                total = data.intAny("total") ?: values.size
            )
        )
    }

    fun artistDetail(
        artistId: String,
        credential: KugouApiCredential? = null
    ): KugouCloudResult<KugouArtistDetail> {
        if (artistId.isBlank()) return KugouCloudResult.Failure("歌手 id 为空")
        val body = """{"author_id":"${jsonEscape(artistId)}"}"""
        val root = executePost(
            path = "/kmr/v3/author",
            body = body,
            credential = credential,
            router = "openapi.kugou.com",
            extraHeaders = listOf(HttpHeader.of("kg-tid", "36"))
        ) ?: return networkFailure()
        failureFromRoot(root)?.let { return it }
        val data = root.objectField("data") ?: root
        val value = data.arrayAny("info", "list", "authors")?.firstOrNull()
            ?: (data.get("data") as? JsonValue.ArrayValue)?.values()?.firstOrNull()
            ?: data
        val artistObject = value as? JsonValue.ObjectValue
            ?: return KugouCloudResult.Failure("歌手详情结构未识别")
        val summary = parseArtist(artistObject)
            ?: return KugouCloudResult.Failure("歌手详情字段缺失")
        return KugouCloudResult.Success(
            KugouArtistDetail(
                id = summary.id,
                name = summary.name,
                coverUrl = summary.coverUrl,
                intro = artistObject.strAny("intro", "introduction", "description")
                    ?.let(::sanitizeLong),
                followers = summary.followers,
                songCount = summary.songCount,
                albumCount = summary.albumCount
            )
        )
    }

    fun artistAlbums(
        artistId: String,
        page: Int = 1,
        pageSize: Int = 30,
        credential: KugouApiCredential? = null
    ): KugouCloudResult<KugouDiscoveryPage<KugouAlbumSummary>> {
        if (artistId.isBlank()) return KugouCloudResult.Failure("歌手 id 为空")
        val safePage = page.coerceAtLeast(1)
        val safePageSize = pageSize.coerceIn(1, 100)
        val body =
            """{"author_id":"${jsonEscape(artistId)}","pagesize":$safePageSize,"page":$safePage,"sort":1,"category":1,"area_code":"all"}"""
        val root = executePost(
            path = "/kmr/v1/author/albums",
            body = body,
            credential = credential,
            router = "openapi.kugou.com",
            extraHeaders = listOf(HttpHeader.of("kg-tid", "36"))
        ) ?: return networkFailure()
        failureFromRoot(root)?.let { return it }
        val data = root.objectField("data")
            ?: return KugouCloudResult.Failure("歌手专辑响应缺少 data")
        val values = data.arrayAny("info", "list", "albums")
            ?: return KugouCloudResult.Failure("歌手专辑结构未识别")
        return KugouCloudResult.Success(
            KugouDiscoveryPage(
                items = values.mapNotNull(::parseAlbum),
                page = safePage,
                pageSize = safePageSize,
                total = data.intAny("total") ?: values.size
            )
        )
    }

    fun artistSongs(
        artistId: String,
        page: Int = 1,
        pageSize: Int = 30,
        credential: KugouApiCredential? = null
    ): KugouCloudResult<KugouDiscoveryPage<KugouCloudTrack>> {
        if (artistId.isBlank()) return KugouCloudResult.Failure("歌手 id 为空")
        val safePage = page.coerceAtLeast(1)
        val safePageSize = pageSize.coerceIn(1, 100)
        val clienttime = clock.nowEpochMillis() / 1000L
        val paramsKey = KugouAndroidSignature.paramsKey(
            data = clienttime.toString(),
            appid = identity.pollAppId.toString(),
            clientver = identity.clientVer.toString(),
        )
        val body = buildString {
            append("{\"appid\":")
            append(identity.pollAppId)
            append(",\"clientver\":")
            append(identity.clientVer)
            append(",\"mid\":\"")
            append(jsonEscape(identity.machineId))
            append("\",\"clienttime\":")
            append(clienttime)
            append(",\"key\":\"")
            append(paramsKey)
            append("\",\"author_id\":\"")
            append(jsonEscape(artistId))
            append("\",\"pagesize\":")
            append(safePageSize)
            append(",\"page\":")
            append(safePage)
            append(",\"sort\":2,\"area_code\":\"all\"}")
        }
        val root = executePost(
            path = "/kmr/v1/audio_group/author",
            body = body,
            credential = credential,
            host = "openapi.kugou.com",
            router = "openapi.kugou.com",
            extraHeaders = listOf(HttpHeader.of("kg-tid", "220"))
        ) ?: return networkFailure()
        failureFromRoot(root)?.let { return it }
        val directValues = (root.get("data") as? JsonValue.ArrayValue)?.values()
        val data = root.objectField("data")
        val values = directValues
            ?: data?.arrayAny("info", "list", "songs", "audio_list")
            ?: return KugouCloudResult.Failure("歌手歌曲结构未识别")
        return KugouCloudResult.Success(
            KugouDiscoveryPage(
                items = values.mapNotNull(::parseTrack),
                page = safePage,
                pageSize = safePageSize,
                total = root.intAny("total") ?: data?.intAny("total") ?: values.size
            )
        )
    }

    private fun parseTrack(value: JsonValue): KugouCloudTrack? {
        val obj = value as? JsonValue.ObjectValue ?: return null
        val filename = obj.strAny("filename", "FileName", "OriOtherName") ?: ""
        val dash = filename.indexOf(" - ")
        val audioName = obj.strAny("audio_name", "SongName", "songname") ?: ""
        val audioDash = audioName.indexOf(" - ")
        val title = obj.strAny("SongName", "songname", "name", "filename")
            ?: if (audioDash > 0) audioName.substring(audioDash + 3) else audioName
        if (title.isBlank()) return null
        val artist = obj.strAny(
            "SingerName",
            "singername",
            "author_name",
            "singer_name"
        ) ?: run {
            val fromFile = if (dash > 0) filename.substring(0, dash) else ""
            fromFile.ifBlank {
                obj.arrayObjectFirstString(
                    arrayNames = listOf("singerinfo", "Singers", "singers", "authors"),
                    fieldNames = listOf("name", "author_name", "SingerName", "singername"),
                ).orEmpty().ifBlank {
                    if (audioDash > 0) audioName.substring(0, audioDash) else ""
                }
            }
        }
        return KugouCloudTrack(
            title = sanitize(title.substringAfterLast(" - ")),
            artist = sanitize(artist),
            hash = obj.strAny("FileHash", "hash", "hash_128", "Hash128")
                ?.takeIf { it.isNotBlank() },
            albumAudioId = obj.numAny("album_audio_id", "MixSongID", "mixsongid", "AlbumAudioID"),
            artistId = obj.strAny("author_id", "authorid", "singerid", "singer_id")
                ?.takeIf { it.isNotBlank() && it != "0" }
                ?: obj.arrayFirstNum("SingerId", "singerid", "author_id")
                ?: obj.arrayObjectFirstNum(
                    arrayNames = listOf("Singers", "singers", "authors"),
                    fieldNames = listOf("id", "author_id", "singerid"),
                ),
            album = sanitize(
                obj.strAny("AlbumName", "album_name", "albumName", "albumname").orEmpty()
            ),
            albumId = obj.numAny("AlbumID", "album_id", "albumid"),
            durationMs = obj.durationMs(),
            coverUrl = secureUrl(
                obj.strAny(
                    "Image",
                    "image",
                    "imgurl",
                    "cover",
                    "sizable_cover",
                    "union_cover",
                )
            ),
            privilege = obj.intAny("privilege", "Privilege", "128Privilege") ?: 0,
            payType = obj.intAny("pay_type", "PayType", "HQPayType") ?: 0,
            songId = obj.numAny("songid", "song_id", "SongId", "SongID", "audio_id"),
            curMark = obj.strAny("cur_mark", "curMark")?.takeIf { it.isNotBlank() },
        )
    }

    private fun parseRank(value: JsonValue): KugouRankSummary? {
        val obj = value as? JsonValue.ObjectValue ?: return null
        val id = obj.numAny("rankid", "rank_id", "id") ?: return null
        val name = obj.strAny("rankname", "name", "title") ?: "排行榜"
        return KugouRankSummary(
            id = id,
            name = sanitize(name),
            coverUrl = secureUrl(obj.strAny("banner_9", "img_9", "album_img_9", "cover")),
            playCount = obj.longAny("play_times", "playcount", "play_count"),
            updateCycleSeconds = obj.intAny("new_cycle", "update_frequency")
        )
    }

    private fun parseAlbum(value: JsonValue): KugouAlbumSummary? {
        val obj = value as? JsonValue.ObjectValue ?: return null
        val id = obj.numAny("albumid", "album_id", "AlbumID", "id") ?: return null
        val name = obj.strAny("albumname", "album_name", "AlbumName", "name")
            ?: return null
        return KugouAlbumSummary(
            id = id,
            name = sanitize(name),
            artist = sanitize(obj.strAny("singername", "author_name", "SingerName").orEmpty()),
            coverUrl = secureUrl(obj.strAny("imgurl", "img", "cover", "sizable_cover")),
            publishTime = obj.strAny("publishtime", "publish_time", "publish_date"),
            songCount = obj.intAny("songcount", "song_count", "count") ?: 0
        )
    }

    private fun parseArtist(value: JsonValue): KugouArtistSummary? {
        val obj = value as? JsonValue.ObjectValue ?: return null
        val id = obj.numAny("author_id", "authorid", "singerid", "id") ?: return null
        val name = obj.strAny("author_name", "singername", "SingerName", "name")
            ?: return null
        return KugouArtistSummary(
            id = id,
            name = sanitize(name),
            coverUrl = secureUrl(
                obj.strAny(
                    "sizable_avatar",
                    "sizable_cover",
                    "avatar",
                    "avatar_url",
                    "img",
                    "pic",
                    "cover",
                )
            ),
            followers = obj.longAny("fans", "fansnums", "follower_count", "followers"),
            songCount = obj.intAny("song_count", "songcount", "audio_count"),
            albumCount = obj.intAny("album_count", "albumcount")
        )
    }

    private fun parsePlaylist(value: JsonValue): KugouCloudPlaylist? {
        val obj = value as? JsonValue.ObjectValue ?: return null
        val name = obj.strAny("specialname", "listname", "name") ?: return null
        return KugouCloudPlaylist(
            name = sanitize(name),
            count = obj.intAny("songcount", "count", "song_count") ?: 0,
            listId = obj.numAny("listid", "list_id"),
            globalCollectionId = obj.numAny("global_collection_id", "gid", "specialid"),
            coverUrl = secureUrl(obj.strAny("img", "imgurl", "pic", "cover"))
        )
    }

    private fun parseComment(
        value: JsonValue,
        isHot: Boolean = false,
    ): KugouComment? {
        val obj = value as? JsonValue.ObjectValue ?: return null
        val user = obj.get("user") as? JsonValue.ObjectValue
        val content = obj.strAny("content", "comment_text")?.let(::sanitizeLong)
            ?.takeIf { it.isNotBlank() }
            ?: return null
        val id = obj.numAny("commentid", "id") ?: content.hashCode().toString()
        val username = obj.strAny("user_name", "username", "nickname")
            ?: user?.strAny("name", "nickname")
            ?: "匿名用户"
        val avatar = obj.strAny("user_pic", "user_img", "avatar")
            ?: user?.strAny("avatar", "pic", "img")
        val like = obj.get("like") as? JsonValue.ObjectValue
        val likes = like?.intAny("count")
            ?: obj.intAny("like_count", "likes", "like_num", "reply_like_count")
            ?: 0
        val artist = (obj.intAny("isAuthor", "is_author") == 1) ||
            ((obj.get("vinfo9") as? JsonValue.ObjectValue)?.intAny("singer_status") == 4)
        return KugouComment(
            id = id,
            username = sanitize(username),
            avatarUrl = secureUrl(avatar),
            content = content,
            createdSeconds = obj.longAny("createtime", "addtime", "time"),
            likes = likes.coerceAtLeast(0),
            replies = (obj.intAny("reply_num", "reply_count") ?: 0).coerceAtLeast(0),
            isHot = isHot || obj.intAny("is_hot", "isHot") == 1,
            isArtist = artist,
            userId = obj.numAny("user_id", "userid", "kugouid")
                ?: user?.numAny("user_id", "userid", "kugouid", "id"),
            specialId = obj.numAny(
                "special_child_id",
                "special_id",
                "specialId",
                "childrenid",
            ),
            topCommentId = obj.numAny("tid", "id", "comment_id") ?: id,
            mixSongId = obj.numAny("mixsongid", "album_audio_id", "audio_id"),
            code = obj.strAny("code"),
        )
    }

    private fun commentArray(
        data: JsonValue.ObjectValue,
        vararg names: String,
    ): List<JsonValue> {
        val output = mutableListOf<JsonValue>()
        for (name in names) {
            when (val value = data.get(name)) {
                is JsonValue.ArrayValue -> output += value.values()
                is JsonValue.ObjectValue -> {
                    val nested = value.get("list") as? JsonValue.ArrayValue
                    if (nested != null) output += nested.values()
                }
                else -> Unit
            }
        }
        return output
    }

    private fun resolveCommentChildrenId(
        mixSongId: String,
        credential: KugouApiCredential,
    ): String? {
        if (mixSongId.isBlank()) return null
        return when (val result = songComments(mixSongId, page = 1, pageSize = 1, credential)) {
            is KugouCloudResult.Success -> result.value.childrenId?.takeIf { it.isNotBlank() }
            is KugouCloudResult.Failure, is KugouCloudResult.NoCredential -> null
        }
    }

    private fun executeCommentWrite(
        spec: KugouCommentHttpSpec,
        credential: KugouApiCredential,
    ): JsonValue.ObjectValue? {
        val url = HttpUrl.https(
            HOST,
            KugouCommentProtocol.INDEX_PATH,
            spec.params.entries.map { it.key to it.value },
        )
        val headers = buildList {
            add(HttpHeader.of("User-Agent", USER_AGENT))
            add(HttpHeader.of("dfid", credential.dfid))
            add(HttpHeader.of("mid", credential.mid))
            add(HttpHeader.of("clienttime", spec.params["clienttime"] ?: "0"))
            add(HttpHeader.of("x-router", KugouCommentProtocol.COMMENT_ROUTER))
            add(
                HttpHeader.of(
                    "Cookie",
                    buildString {
                        append("token=").append(credential.token)
                        append("; userid=").append(credential.userId)
                        append("; dfid=").append(credential.dfid)
                        append("; mid=").append(credential.mid)
                        append("; KUGOU_API_MID=").append(credential.mid)
                    },
                )
            )
        }
        val request = when (spec.method) {
            "GET" -> HttpRequest.get(url, headers)
            else -> {
                val body = spec.body
                if (body == null) {
                    HttpRequest.postWithoutBody(url, headers)
                } else {
                    HttpRequest.post(
                        url,
                        headers,
                        body.encodeToByteArray(),
                        "application/json; charset=UTF-8",
                        expectedResponseContentType = null,
                    )
                }
            }
        }
        return execute(request)
    }

    private fun commentWriteResult(
        root: JsonValue.ObjectValue,
    ): KugouCloudResult<KugouCommentWriteReceipt> {
        val status = root.rawIntAny("status")
        val errorCode = root.rawIntAny("error_code", "err_code")
        val eventId = root.strAny("ssaCode")
            ?: root.objectField("data")?.strAny("event_id", "ssaCode")
        if (status == 1 && (errorCode == null || errorCode == 0)) {
            return KugouCloudResult.Success(
                KugouCommentWriteReceipt(
                    verificationEventId = if (
                        errorCode == 20028 || errorCode == 60045
                    ) {
                        eventId?.takeIf { it.isNotBlank() }
                    } else {
                        null
                    },
                )
            )
        }
        if (
            (errorCode == 20028 || errorCode == 60045) &&
            !eventId.isNullOrBlank()
        ) {
            return KugouCloudResult.Failure(
                "请完成安全验证后再次发送",
                KugouCloudFailureKind.REJECTED,
            )
        }
        val serverMessage = root.strAny("msg", "error_msg", "message")
            ?.let(::sanitize)
            ?.takeIf { it.isNotBlank() }
        val reason = serverMessage ?: when {
            errorCode == 20018 -> "酷狗拒绝了该凭证"
            errorCode != null -> "评论操作失败（错误码 $errorCode）"
            status == 0 -> "评论操作失败"
            else -> "评论操作暂不可用"
        }
        return KugouCloudResult.Failure(reason, KugouCloudFailureKind.REJECTED)
    }

    private fun executeGet(
        path: String,
        extraParams: Map<String, String>,
        credential: KugouApiCredential?,
        router: String? = null,
        extraHeaders: List<HttpHeader> = emptyList()
    ): JsonValue.ObjectValue? {
        val params = baseParams(credential).apply { putAll(extraParams) }
        val signed = signed(params, "")
        val url = HttpUrl.https(
            HOST,
            path,
            signed.entries.map { it.key to it.value }
        )
        return execute(
            HttpRequest.get(url, requestHeaders(credential, signed, router, extraHeaders))
        )
    }

    private fun executePost(
        path: String,
        body: String,
        credential: KugouApiCredential?,
        host: String = HOST,
        router: String? = null,
        extraHeaders: List<HttpHeader> = emptyList()
    ): JsonValue.ObjectValue? {
        val signed = signed(baseParams(credential), body)
        val url = HttpUrl.https(
            host,
            path,
            signed.entries.map { it.key to it.value }
        )
        return execute(
            HttpRequest.post(
                url,
                requestHeaders(credential, signed, router, extraHeaders),
                body.encodeToByteArray(),
                "application/json",
                expectedResponseContentType = null
            )
        )
    }

    private fun executePostQuery(
        path: String,
        extraParams: Map<String, String>,
        credential: KugouApiCredential?,
        router: String? = null,
    ): JsonValue.ObjectValue? {
        val params = baseParams(credential).apply { putAll(extraParams) }
        val signed = signed(params, "")
        val url = HttpUrl.https(
            HOST,
            path,
            signed.entries.map { it.key to it.value }
        )
        return execute(
            HttpRequest.post(
                url,
                requestHeaders(credential, signed, router, emptyList()),
                ByteArray(0),
                "application/json",
                expectedResponseContentType = null,
            )
        )
    }

    private fun execute(request: HttpRequest): JsonValue.ObjectValue? {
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

    private fun baseParams(credential: KugouApiCredential?): LinkedHashMap<String, String> =
        linkedMapOf(
            "dfid" to (credential?.dfid ?: identity.deviceId),
            "mid" to (credential?.mid ?: identity.machineId),
            "uuid" to "-",
            "appid" to identity.pollAppId.toString(),
            "clientver" to identity.clientVer.toString(),
            "clienttime" to (clock.nowEpochMillis() / 1000L).toString()
        ).apply {
            credential?.token?.takeIf { it.isNotBlank() }?.let { put("token", it) }
            credential?.userId?.takeIf { it.isNotBlank() && it != "0" }?.let {
                put("userid", it)
            }
        }

    private fun signed(
        params: LinkedHashMap<String, String>,
        body: String
    ): LinkedHashMap<String, String> =
        LinkedHashMap(params).apply {
            put("signature", KugouAndroidSignature.sign(this, body))
        }

    private fun requestHeaders(
        credential: KugouApiCredential?,
        signed: Map<String, String>,
        router: String?,
        extraHeaders: List<HttpHeader>
    ): List<HttpHeader> = buildList {
        add(HttpHeader.of("User-Agent", USER_AGENT))
        add(HttpHeader.of("dfid", credential?.dfid ?: identity.deviceId))
        add(HttpHeader.of("mid", credential?.mid ?: identity.machineId))
        add(HttpHeader.of("clienttime", signed["clienttime"] ?: "0"))
        if (!router.isNullOrBlank()) add(HttpHeader.of("x-router", router))
        addAll(extraHeaders)
    }

    private fun failureFromRoot(root: JsonValue.ObjectValue): KugouCloudResult.Failure? {
        val status = root.intAny("status")
        val errorCode = root.intAny("error_code", "errcode")
        if (status == null && errorCode == null) return null
        if (status == 1 && (errorCode == null || errorCode == 0)) return null
        if (status == 0 || (errorCode != null && errorCode != 0)) {
            return KugouCloudResult.Failure(
                "酷狗发现接口失败（status=${status ?: "?"}，error=${errorCode ?: "?"}）",
                KugouCloudFailureKind.REJECTED
            )
        }
        return null
    }

    private fun networkFailure(): KugouCloudResult.Failure =
        KugouCloudResult.Failure("网络不可用", KugouCloudFailureKind.NETWORK)

    private fun emptySearchPage(
        page: Int,
        pageSize: Int
    ): KugouCloudResult<KugouDiscoveryPage<KugouCloudTrack>> =
        KugouCloudResult.Success(KugouDiscoveryPage(emptyList(), page, pageSize, 0))

    private fun JsonValue.ObjectValue.objectField(name: String): JsonValue.ObjectValue? =
        get(name) as? JsonValue.ObjectValue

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
            str(name)?.takeIf { it.isNotBlank() }?.let { return it }
        }
        for (container in NESTED_CONTAINERS) {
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
        for (container in NESTED_CONTAINERS) {
            val nested = get(container) as? JsonValue.ObjectValue ?: continue
            for (name in names) {
                nested.num(name)?.takeIf { it.isNotBlank() && it != "0" }?.let { return it }
            }
        }
        return null
    }

    private fun JsonValue.ObjectValue.arrayFirstNum(vararg names: String): String? {
        for (name in names) {
            val array = get(name) as? JsonValue.ArrayValue ?: continue
            for (value in array.values()) {
                when (value) {
                    is JsonValue.NumberValue ->
                        if (value.value % 1.0 == 0.0) return value.value.toLong().toString()
                    is JsonValue.StringValue ->
                        value.value().takeIf { it.isNotBlank() && it != "0" }?.let { return it }
                    else -> Unit
                }
            }
        }
        return null
    }

    private fun JsonValue.ObjectValue.arrayObjectFirstNum(
        arrayNames: List<String>,
        fieldNames: List<String>,
    ): String? {
        for (arrayName in arrayNames) {
            val array = get(arrayName) as? JsonValue.ArrayValue ?: continue
            val firstObject = array.values().firstOrNull() as? JsonValue.ObjectValue
                ?: continue
            firstObject.numAny(*fieldNames.toTypedArray())?.let { return it }
        }
        return null
    }

    private fun JsonValue.ObjectValue.arrayObjectFirstString(
        arrayNames: List<String>,
        fieldNames: List<String>,
    ): String? {
        for (arrayName in arrayNames) {
            val array = get(arrayName) as? JsonValue.ArrayValue ?: continue
            val firstObject = array.values().firstOrNull() as? JsonValue.ObjectValue
                ?: continue
            firstObject.strAny(*fieldNames.toTypedArray())?.let { return it }
        }
        return null
    }

    private fun JsonValue.ObjectValue.intAny(vararg names: String): Int? =
        numAny(*names)?.toIntOrNull()

    private fun JsonValue.ObjectValue.rawIntAny(vararg names: String): Int? {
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

    private fun JsonValue.ObjectValue.durationMs(): Long? {
        val raw = numAny(
            "Duration",
            "duration",
            "time_length",
            "timelength",
            "duration_128"
        ) ?: return null
        val value = raw.toDoubleOrNull() ?: return null
        if (value <= 0.0) return null
        return if (value > 10_000.0) value.toLong() else (value * 1000.0).toLong()
    }

    private fun JsonValue.ObjectValue.str(name: String): String? =
        (get(name) as? JsonValue.StringValue)?.value()

    private fun JsonValue.ObjectValue.num(name: String): String? =
        when (val value = get(name)) {
            is JsonValue.NumberValue ->
                if (value.value % 1.0 == 0.0) value.value.toLong().toString() else null
            is JsonValue.StringValue -> value.value()
            else -> null
        }

    private fun sanitize(value: String): String =
        value.filterNot { it.isISOControl() }.trim().take(MAX_TEXT_LENGTH)

    private fun sanitizeLong(value: String): String =
        value.filterNot { it.isISOControl() }.trim().take(MAX_LONG_TEXT_LENGTH)

    private fun secureUrl(value: String?): String? {
        val trimmed = value?.trim()?.replace("{size}", "400") ?: return null
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) return null
        return trimmed.replaceFirst("http://", "https://")
    }

    private fun jsonEscape(value: String): String = jsonEscapeForKugou(value)

    private companion object {
        const val HOST = "gateway.kugou.com"
        const val USER_AGENT = "Android15-1070-11083-46-0-DiscoveryDRADProtocol-wifi"
        const val MAX_RESPONSE_BYTES = 1_048_576
        const val MAX_TEXT_LENGTH = 180
        const val MAX_LONG_TEXT_LENGTH = 2_000

        val NESTED_CONTAINERS = listOf(
            "rec_song_info",
            "base",
            "info",
            "audio_info",
            "audio",
            "song_info",
            "album_info",
            "albuminfo",
            "trans_param",
            "author_info",
            "singer_info"
        )
    }
}
