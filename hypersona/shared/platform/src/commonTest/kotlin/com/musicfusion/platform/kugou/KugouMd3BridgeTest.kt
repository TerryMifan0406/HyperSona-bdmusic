package com.musicfusion.platform.kugou

import com.musicfusion.network.CancellationToken
import com.musicfusion.network.HttpRequest
import com.musicfusion.network.HttpResponse
import com.musicfusion.network.HttpTransport
import com.musicfusion.network.NetworkResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class KugouMd3BridgeTest {

    @Test
    fun vipPlaybackUsesRustPrivUrlAndPersistedVipToken() {
        val account = KugouAccountService(FakeKugouCredentialStore())
        account.importCookie(
            "token=TOKEN; userid=12345; vip_token=VIP_TOKEN; vip_type=6; dfid=-; mid=-"
        )
        val transport = RecordingTransport(
            mapOf(
                "/song/url/new" to
                    """{"status":1,"data":{"priv_status":1,"url":"https://cdn.test/song.mp3","fileSize":9000000,"timeLength":240,"bitRate":320000,"extName":"mp3","quality":"128"}}"""
            )
        )
        val bridge = KugouMd3Bridge(transport, account)

        val result = bridge.trackUrl(
            KugouCloudTrack(
                title = "歌曲",
                artist = "歌手",
                hash = "HASH",
                albumAudioId = "100",
            ),
            quality = "128",
        )

        val success = assertIs<KugouCloudResult.Success<KugouCloudTrackUrl>>(result).value
        assertEquals("https://cdn.test/song.mp3", success.url)
        assertEquals("md3-rust-v6", success.resolver)
        val request = transport.requests.single { it.path == "/song/url/new" }
        assertEquals("/song/url/new", request.path)
        assertTrue(request.cookieHeader.orEmpty().contains("vip_token=VIP_TOKEN"))
        assertTrue(request.bypassCache)
    }

    @Test
    fun listsUseMd3RustServerRoutes() {
        val account = KugouAccountService(FakeKugouCredentialStore())
        account.importCookie("token=TOKEN; userid=12345; dfid=-; mid=-")
        val transport = RecordingTransport(
            mapOf(
                "/recommend/songs" to
                    """{"status":1,"data":{"song_list":[{"songname":"每日歌曲","author_name":"歌手","hash":"H1"}]}}""",
                "/user/playlist" to
                    """{"status":1,"data":{"total":1,"info":[{"listname":"收藏歌单","count":2,"listid":9,"global_collection_id":"g1"}]}}""",
            )
        )
        val bridge = KugouMd3Bridge(transport, account)

        val daily = assertIs<KugouCloudResult.Success<List<KugouCloudTrack>>>(
            bridge.dailyRecommendations()
        ).value
        val playlists = assertIs<KugouCloudResult.Success<KugouCloudPlaylistPage>>(
            bridge.playlistPage(1, 30)
        ).value

        assertEquals("每日歌曲", daily.single().title)
        assertEquals("收藏歌单", playlists.items.single().name)
        assertEquals(
            listOf("/recommend/songs", "/user/playlist"),
            transport.requests.map { it.path }.filter { it != "/register/dev" },
        )
    }

    @Test
    fun favoriteAddUsesMd3RustCloudlistRouteWithPipePayload() {
        val account = KugouAccountService(FakeKugouCredentialStore())
        account.importCookie("token=TOKEN; userid=12345; dfid=-; mid=-")
        val transport = RecordingTransport(
            mapOf(
                "/user/playlist" to
                    """{"status":1,"data":{"total":1,"info":[{"listname":"我喜欢","count":2,"listid":"88","is_def":2}]}}""",
                "/playlist/track/all/new" to
                    """{"status":1,"data":{"info":[]}}""",
                "/playlist/tracks/add" to
                    """{"status":1,"error_code":0}""",
            )
        )
        val repository = KugouCloudRepository(
            account,
            KugouCloudApi(
                object : HttpTransport {
                    override fun execute(
                        request: HttpRequest,
                        cancellation: CancellationToken,
                    ): NetworkResult<HttpResponse> =
                        error("favorite write should stay on the MD3 Rust route")
                }
            ),
            transport,
        )

        val playlists = assertIs<KugouCloudResult.Success<List<KugouCloudPlaylist>>>(
            repository.playlists()
        ).value
        val favorite = playlists.single()
        assertTrue(favorite.isDefaultFavorite)
        assertEquals("88", favorite.listId)

        val added = repository.addTrackToPlaylist(
            favorite,
            KugouCloudTrack(
                title = "歌曲|名,字",
                artist = "歌手",
                hash = "HASH1",
                albumAudioId = "100",
                albumId = "9",
            ),
        )

        assertIs<KugouCloudResult.Success<Unit>>(added)
        val write = transport.requests.single { it.path == "/playlist/tracks/add" }
        assertEquals("88", write.query.first { it.first == "listid" }.second)
        assertEquals("歌曲 名 字|HASH1|9|100", write.query.first { it.first == "data" }.second)
        assertTrue(write.bypassCache)
        assertTrue(write.cookieHeader.orEmpty().contains("token=TOKEN"))
        assertTrue(write.cookieHeader.orEmpty().contains("userid=12345"))
    }

    @Test
    fun favoriteRemoveResolvesRecordFileIdAndUsesMd3DeleteRoute() {
        val account = KugouAccountService(FakeKugouCredentialStore())
        account.importCookie("token=TOKEN; userid=12345; dfid=-; mid=-")
        val transport = RecordingTransport(
            mapOf(
                "/playlist/track/all/new" to
                    """{"status":1,"data":{"info":[{"songname":"歌曲","author_name":"歌手","hash":"HASH1","fileid":777,"album_id":9,"mixsongid":100}]}}""",
                "/playlist/tracks/del" to
                    """{"status":1,"error_code":0}""",
            )
        )
        val repository = KugouCloudRepository(
            account,
            KugouCloudApi(
                object : HttpTransport {
                    override fun execute(
                        request: HttpRequest,
                        cancellation: CancellationToken,
                    ): NetworkResult<HttpResponse> =
                        error("favorite delete should stay on the MD3 Rust route")
                }
            ),
            transport,
        )
        val playlist = KugouCloudPlaylist(
            name = "我喜欢",
            count = 1,
            listId = "88",
            globalCollectionId = null,
            coverUrl = null,
            isDefaultFavorite = true,
        )

        val removed = repository.removeTrackFromPlaylist(playlist, "hash1")

        assertIs<KugouCloudResult.Success<Unit>>(removed)
        val listRequest = transport.requests.single { it.path == "/playlist/track/all/new" }
        assertEquals("88", listRequest.query.first { it.first == "listid" }.second)
        val delete = transport.requests.single { it.path == "/playlist/tracks/del" }
        assertEquals("88", delete.query.first { it.first == "listid" }.second)
        assertEquals("777", delete.query.first { it.first == "fileids" }.second)
        assertTrue(delete.bypassCache)
    }

    @Test
    fun favoriteWriteFailureIsRejectedWithoutLegacyFallback() {
        val account = KugouAccountService(FakeKugouCredentialStore())
        account.importCookie("token=TOKEN; userid=12345; dfid=-; mid=-")
        val transport = RecordingTransport(
            mapOf(
                "/playlist/track/all/new" to
                    """{"status":1,"data":{"info":[]}}""",
                "/playlist/tracks/add" to
                    """{"status":0,"error_code":20010}""",
            )
        )
        val repository = KugouCloudRepository(
            account,
            KugouCloudApi(
                object : HttpTransport {
                    override fun execute(
                        request: HttpRequest,
                        cancellation: CancellationToken,
                    ): NetworkResult<HttpResponse> =
                        error("rejected MD3 write must not fall back to legacy HTTP")
                }
            ),
            transport,
        )
        val playlist = KugouCloudPlaylist(
            name = "我喜欢",
            count = 0,
            listId = "88",
            globalCollectionId = null,
            coverUrl = null,
            isDefaultFavorite = true,
        )

        val result = repository.addTrackToPlaylist(
            playlist,
            KugouCloudTrack(title = "歌曲", artist = "歌手", hash = "HASH1", albumAudioId = "100", albumId = "9"),
        )

        val failure = assertIs<KugouCloudResult.Failure>(result)
        assertEquals(KugouCloudFailureKind.REJECTED, failure.kind)
    }

    @Test
    fun playlistTrackStripsFileExtensionAndParsesNestedMetadata() {
        val account = KugouAccountService(FakeKugouCredentialStore())
        account.importCookie("token=TOKEN; userid=12345; dfid=-; mid=-")
        val transport = RecordingTransport(
            mapOf(
                "/playlist/track/all/new" to
                    """{"status":1,"data":{"info":[""" +
                    """{"name":"LANY - dna.mp3","hash":"H1","singerinfo":[{"id":1,"name":"LANY"}],""" +
                    """"albuminfo":{"id":48534811,"name":"mama's boy"},"album_id":48534811,""" +
                    """"mixsongid":335133827,"fileid":326,"timelen":177423,""" +
                    """"cover":"http://imge.kugou.com/stdmusic/{size}/cover.jpg"},""" +
                    """{"name":"Kygo、Ava Max - Whatever.flac","hash":"H2","Singers":[{"name":"Kygo"},{"name":"Ava Max"}],""" +
                    """"album_info":{"name":"Album"},"timelen":178311}""" +
                    """]}}""",
            )
        )
        val bridge = KugouMd3Bridge(transport, account)
        val playlist = KugouCloudPlaylist(
            name = "我喜欢",
            count = 2,
            listId = "2",
            globalCollectionId = null,
            coverUrl = null,
            isDefaultFavorite = true,
        )

        val tracks = assertIs<KugouCloudResult.Success<List<KugouCloudTrack>>>(
            bridge.playlistTracks(playlist, 1, 100)
        ).value

        assertEquals(2, tracks.size)
        val first = tracks[0]
        assertEquals("dna", first.title)
        assertEquals("LANY", first.artist)
        assertEquals("mama's boy", first.album)
        assertEquals("326", first.fileId)
        assertEquals("335133827", first.albumAudioId)
        assertEquals(177423L, first.durationMs)
        assertEquals("https://imge.kugou.com/stdmusic/400/cover.jpg", first.coverUrl)
        val second = tracks[1]
        assertEquals("Whatever", second.title)
        assertEquals("Kygo、Ava Max", second.artist)
        assertEquals("Album", second.album)
        assertEquals(178311L, second.durationMs)
    }

    @Test
    fun cloudDriveListAndUrlUseMd3RustRoutes() {
        val account = KugouAccountService(FakeKugouCredentialStore())
        account.importCookie("token=TOKEN; userid=12345; dfid=-; mid=-")
        val transport = RecordingTransport(
            mapOf(
                "/user/cloud" to
                    """{"status":1,"data":{"info":[""" +
                    """{"songname":"云盘歌曲","singername":"云盘歌手","hash":"H1","kv_id":77,"album_audio_id":100,"album_id":9,"duration":245,"filesize":12345},""" +
                    """{"filename":"歌手乙 - 文件名.mp3","hash":"H2","duration":245}""" +
                    """],"used_size":12345,"max_size":99999,"list_count":2}}""",
                "/user/cloud/url" to
                    """{"status":1,"data":{"url":"http://cdn.test/cloud.mp3"}}""",
            )
        )
        val repository = KugouCloudRepository(
            account,
            KugouCloudApi(
                object : HttpTransport {
                    override fun execute(
                        request: HttpRequest,
                        cancellation: CancellationToken,
                    ): NetworkResult<HttpResponse> =
                        error("cloud route should not fall back to Kotlin HTTP")
                }
            ),
            transport,
        )

        val page = assertIs<KugouCloudResult.Success<KugouCloudDrivePage>>(
            repository.cloudDrivePage(1, 100)
        ).value
        assertEquals(2, page.items.size)
        assertEquals(12345L, page.usedBytes)
        assertEquals(99999L, page.quotaBytes)
        assertEquals("云盘歌曲", page.items.first().title)
        assertEquals("77", page.items.first().kvId)
        assertEquals(245_000L, page.items.first().durationMs)
        assertEquals("文件名", page.items[1].title)
        assertEquals("歌手乙", page.items[1].artist)

        val resolved = assertIs<KugouCloudResult.Success<KugouCloudTrackUrl>>(
            repository.cloudDriveTrackUrl(page.items.first())
        ).value
        assertEquals("http://cdn.test/cloud.mp3", resolved.url)
        assertEquals("md3-rust-cloud", resolved.resolver)

        val requests = transport.requests.filter { it.path != "/register/dev" }
        assertEquals(listOf("/user/cloud", "/user/cloud/url"), requests.map { it.path })
        assertTrue(requests[0].query.contains("page" to "1"))
        assertTrue(requests[0].query.contains("pagesize" to "100"))
        assertTrue(requests[1].query.contains("kv_id" to "77"))
        assertTrue(requests[1].query.contains("hash" to "h1"))
    }

    @Test
    fun cloudDriveAcceptsStringEncodedInfo() {
        val account = KugouAccountService(FakeKugouCredentialStore())
        account.importCookie("token=TOKEN; userid=12345; dfid=-; mid=-")
        val transport = RecordingTransport(
            mapOf(
                "/user/cloud" to
                    """{"status":1,"data":"{\"info\":\"[{\\\"songname\\\":\\\"字符串云盘\\\",\\\"hash\\\":\\\"H3\\\"}]\",\"list_count\":1}"}"""
            )
        )
        val bridge = KugouMd3Bridge(transport, account)

        val page = assertIs<KugouCloudResult.Success<KugouCloudDrivePage>>(
            bridge.cloudDrivePage(1, 100)
        ).value

        assertEquals(1, page.total)
        assertEquals("字符串云盘", page.items.single().title)
        assertEquals("H3", page.items.single().hash)
    }

    @Test
    fun lyricsFetchLrcKrcAndLanguageMetadataThroughRustRoutes() {
        val account = KugouAccountService(FakeKugouCredentialStore())
        account.importCookie("token=TOKEN; userid=12345; dfid=-; mid=-")
        val krc = """
            [id:$00000000]
            [language:eyJjb250ZW50IjpbeyJsYW5ndWFnZSI6MCwibHlyaWNDb250ZW50IjpbWyLnv7vor5HkuIAiXSxbIue/u+ivkeS6jCJdXX0seyJsYW5ndWFnZSI6MSwibHlyaWNDb250ZW50IjpbWyJ5aSIsImVyIl0sWyJzYW4iLCJzaSJdXX1dfQ==]
            [1000,800]<0,400,0>你<400,400,0>好
            [3000,800]<0,400,0>再<400,400,0>见
        """.trimIndent()
        val transport = object : KugouMd3Transport {
            val requests = mutableListOf<CapturedRequest>()
            override fun execute(
                method: String,
                path: String,
                query: List<Pair<String, String>>,
                body: String?,
                cookieHeader: String?,
                bypassCache: Boolean,
            ): KugouMd3TransportResponse {
                requests += CapturedRequest(path, query, cookieHeader, bypassCache)
                val response = when {
                    path == "/register/dev" ->
                        """{"status":1,"data":{"dfid":"DFID"}}"""
                    path == "/search/lyric" ->
                        """{"status":1,"candidates":[{"id":"lyric-id","accesskey":"lyric-key"}]}"""
                    path == "/lyric" && query.any { it == "fmt" to "krc" } ->
                        """{"status":1,"decodeContent":${krc.encodeJsonString()}}"""
                    path == "/lyric" && query.any { it == "fmt" to "lrc" } ->
                        """{"status":1,"decodeContent":"[00:01.00]你好\n[00:03.00]再见"}"""
                    else -> error("unexpected $path")
                }
                return KugouMd3TransportResponse(200, response)
            }
        }
        val repository = KugouCloudRepository(
            account,
            KugouCloudApi(
                object : HttpTransport {
                    override fun execute(
                        request: HttpRequest,
                        cancellation: CancellationToken,
                    ): NetworkResult<HttpResponse> =
                        error("lyrics should stay on Rust Core")
                }
            ),
            transport,
        )

        val payload = assertIs<KugouCloudResult.Success<KugouLyricPayload>>(
            repository.lyrics(
                hash = "ABC123",
                songName = "测试歌曲",
                albumAudioId = "100",
                durationMs = 180_000L,
            )
        ).value

        assertTrue(payload.decodedKrc.orEmpty().contains("[1000,800]"))
        assertTrue(payload.decodedLrc.orEmpty().contains("[00:01.00]"))
        assertTrue(payload.translationLrc.orEmpty().contains("翻译一"))
        assertTrue(payload.romaLrc.orEmpty().contains("yi er"))
        val requests = transport.requests.filter { it.path != "/register/dev" }
        assertEquals(
            listOf("/search/lyric", "/lyric", "/lyric"),
            requests.map { it.path },
        )
        assertTrue(requests[0].query.contains("hash" to "abc123"))
        assertTrue(requests[0].query.contains("man" to "yes"))
        assertTrue(requests[1].query.contains("decode" to "true"))
        assertTrue(requests[1].query.contains("accesskey" to "lyric-key"))
    }

    @Test
    fun nativeCoreFailureFallsBackInsteadOfCrashing() {
        val account = KugouAccountService(FakeKugouCredentialStore())
        val api = KugouCloudApi(
            object : HttpTransport {
                override fun execute(
                    request: HttpRequest,
                    cancellation: CancellationToken,
                ): NetworkResult<HttpResponse> = NetworkResult.Success(
                    HttpResponse(
                        200,
                        "application/json",
                        emptyList(),
                        """{"status":1,"data":{"song_list":[{"songname":"回退歌曲","author_name":"歌手","hash":"H1"}]}}"""
                            .encodeToByteArray(),
                    )
                )
            }
        )
        val brokenCore = object : KugouMd3Transport {
            override fun execute(
                method: String,
                path: String,
                query: List<Pair<String, String>>,
                body: String?,
                cookieHeader: String?,
                bypassCache: Boolean,
            ): KugouMd3TransportResponse {
                throw UnsatisfiedLinkError("native unavailable")
            }
        }
        val repository = KugouCloudRepository(account, api, brokenCore)

        val result = repository.dailyRecommendations()

        val tracks = assertIs<KugouCloudResult.Success<List<KugouCloudTrack>>>(result).value
        assertEquals("回退歌曲", tracks.single().title)
    }

    private data class CapturedRequest(
        val path: String,
        val query: List<Pair<String, String>>,
        val cookieHeader: String?,
        val bypassCache: Boolean,
    )

    private class RecordingTransport(
        private val responses: Map<String, String>,
    ) : KugouMd3Transport {
        val requests = mutableListOf<CapturedRequest>()

        override fun execute(
            method: String,
            path: String,
            query: List<Pair<String, String>>,
            body: String?,
            cookieHeader: String?,
            bypassCache: Boolean,
        ): KugouMd3TransportResponse {
            requests += CapturedRequest(path, query, cookieHeader, bypassCache)
            val response = if (path == "/register/dev") {
                """{"status":1,"data":{"dfid":"DFID"}}"""
            } else {
                responses[path] ?: error("unexpected path $path")
            }
            return KugouMd3TransportResponse(200, response)
        }
    }
}

private fun String.encodeJsonString(): String = buildString {
    append('"')
    for (ch in this@encodeJsonString) {
        when (ch) {
            '\\' -> append("\\\\")
            '"' -> append("\\\"")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> append(ch)
        }
    }
    append('"')
}
