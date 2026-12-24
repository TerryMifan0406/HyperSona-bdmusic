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

class KugouCloudApiTest {

    @Test
    fun playlistTracksParsesCloudSongFields() {
        val transport = FakeCloudTransport(
            """{"status":1,"data":{"info":[{"audio_name":"Song A","author_name":"Artist A","hash":"ABC123","album_audio_id":123,"album_id":456,"album_name":"Album A","time_length":245}]}}"""
        )
        val api = KugouCloudApi(transport, clock = FakeKugouClock())
        val result = api.playlistTracks(credential(), "collection-1")

        val success = assertIs<KugouCloudResult.Success<List<KugouCloudTrack>>>(result)
        val track = success.value.single()
        assertEquals("Song A", track.title)
        assertEquals("Artist A", track.artist)
        assertEquals("Album A", track.album)
        assertEquals("ABC123", track.hash)
        assertEquals("123", track.albumAudioId)
        assertEquals("456", track.albumId)
        assertEquals(245_000L, track.durationMs)
        assertEquals("/pubsongs/v2/get_other_list_file_nofilt", transport.requests.single().url.path)
        assertTrue("signature" in transport.requests.single().url.queryNames())
        assertTrue("global_collection_id" in transport.requests.single().url.queryNames())
        assertTrue("appid" in transport.requests.single().url.queryNames())
        assertTrue("clientver" in transport.requests.single().url.queryNames())
    }

    @Test
    fun userPlaylistTracksUseListIdEndpointAndStandardIdentity() {
        val transport = FakeCloudTransport(
            """{"status":1,"data":{"info":[{"audio_name":"Owned Song","author_name":"Artist","hash":"HASH1","album_audio_id":88,"time_length":180}]}}"""
        )
        val api = KugouCloudApi(transport, clock = FakeKugouClock())
        val result = api.playlistTracksByListId(credential(), "123456")

        val success = assertIs<KugouCloudResult.Success<List<KugouCloudTrack>>>(result)
        assertEquals("Owned Song", success.value.single().title)
        val request = transport.requests.single()
        assertEquals("/v4/get_list_all_file", request.url.path)
        assertTrue(request.bodySize > 0)
        assertTrue("signature" in request.url.queryNames())
        assertTrue("appid" in request.url.queryNames())
        assertTrue("clientver" in request.url.queryNames())
    }

    @Test
    fun userPlaylistTracksParsesTracksContainerAndNestedSongFields() {
        val transport = FakeCloudTransport(
            """{"status":1,"data":{"tracks":[{"audio_info":{"hash":"HASH128","duration":180000},"album_info":{"id":55,"album_name":"Nested Album"},"base":{"audio_name":"Nested Artist - Nested Song"}}]}}"""
        )
        val api = KugouCloudApi(transport, clock = FakeKugouClock())
        val result = api.playlistTracksByListId(credential(), "123456")

        val track = assertIs<KugouCloudResult.Success<List<KugouCloudTrack>>>(result)
            .value
            .single()
        assertEquals("Nested Song", track.title)
        assertEquals("Nested Artist", track.artist)
        assertEquals("Nested Album", track.album)
        assertEquals("HASH128", track.hash)
        assertEquals("55", track.albumId)
        assertEquals(180_000L, track.durationMs)
    }

    @Test
    fun unmappedPlaylistItemsReturnSafeFieldDiagnostics() {
        val transport = FakeCloudTransport(
            """{"status":1,"data":{"tracks":[{"unexpected_a":1,"unexpected_b":"x"}]}}"""
        )
        val api = KugouCloudApi(transport, clock = FakeKugouClock())
        val result = api.playlistTracksByListId(credential(), "123456")
        val failure = assertIs<KugouCloudResult.Failure>(result)
        assertTrue(failure.reason.contains("返回 1 项"))
        assertTrue(failure.reason.contains("unexpected_a"))
    }

    @Test
    fun playlistParserKeepsListIdAndGlobalCollectionIdSeparate() {
        val transport = FakeCloudTransport(
            """{"status":1,"data":{"info":[{"listname":"收藏歌单","count":12,"listid":123456,"global_collection_id":"collection_3_123_4_0"}]}}"""
        )
        val api = KugouCloudApi(transport, clock = FakeKugouClock())
        val result = api.playlists(credential())
        val playlist = assertIs<KugouCloudResult.Success<List<KugouCloudPlaylist>>>(result).value.single()
        assertEquals("123456", playlist.listId)
        assertEquals("collection_3_123_4_0", playlist.globalCollectionId)
    }

    @Test
    fun playlistPageUsesRequestedPageAndParsesDeclaredTotal() {
        val transport = FakeCloudTransport(
            """{"status":1,"data":{"total":77,"info":[{"listname":"收藏歌单","count":12,"listid":123456}]}}"""
        )
        val api = KugouCloudApi(transport, clock = FakeKugouClock())
        val result = api.playlistPage(credential(), page = 2, pageSize = 10)

        val page = assertIs<KugouCloudResult.Success<KugouCloudPlaylistPage>>(result).value
        assertEquals(2, page.page)
        assertEquals(10, page.pageSize)
        assertEquals(77, page.total)
        assertEquals("收藏歌单", page.items.single().name)
        val request = transport.requests.single()
        assertEquals("/v7/get_all_list", request.url.path)
        assertTrue(request.bodySize > 0)
    }

    @Test
    fun accountProfileParsesNicknameAndAvatarForQrCredential() {
        val transport = FakeCloudTransport(
            """{"status":1,"error_code":0,"data":{"nickname":"Terry","user_pic":"http://imge.kugou.com/avatar/photo.jpg"}}"""
        )
        val api = KugouCloudApi(transport, clock = FakeKugouClock())
        val result = api.accountProfile(
            KugouApiCredential(
                token = "TEST_TOKEN_DO_NOT_LOG",
                userId = "1234567890",
            )
        )

        val profile = assertIs<KugouCloudResult.Success<KugouCloudProfile>>(result).value
        assertEquals("Terry", profile.displayName)
        assertEquals("https://imge.kugou.com/avatar/photo.jpg", profile.avatarUrl)
        val request = transport.requests.single()
        assertEquals("/v1/get_my_userinfo", request.url.path)
        assertTrue("signature" in request.url.queryNames())
        assertTrue("appid" in request.url.queryNames())
        assertTrue("clientver" in request.url.queryNames())
    }

    @Test
    fun standardAndroidSignatureMatchesReferenceVector() {
        val params = mapOf(
            "appid" to "1005",
            "clientver" to "20489",
            "clienttime" to "1700000000",
            "dfid" to "-",
            "mid" to "-",
            "token" to "TEST_TOKEN_DO_NOT_LOG",
            "userid" to "TEST_USER_DO_NOT_LOG",
            "uuid" to "-"
        )
        assertEquals(
            "f4b177cfab94f4338b7453c98cd105de",
            KugouAndroidSignature.signStandard(params, "")
        )
    }

    @Test
    fun playlistStatusZeroWithoutCredentialErrorIsNotReportedAsRejection() {
        val transport = FakeCloudTransport("""{"status":0,"data":{}}""")
        val api = KugouCloudApi(transport, clock = FakeKugouClock())
        val result = api.playlistTracks(credential(), "collection-1")
        val failure = assertIs<KugouCloudResult.Failure>(result)
        assertEquals(KugouCloudFailureKind.UNKNOWN_SHAPE, failure.kind)
        assertTrue(failure.reason.contains("status=0"))
    }

    @Test
    fun trackUrlUpgradesHttpCdnAndParsesMetadata() {
        val transport = FakeCloudTransport(
            """{"status":1,"data":{"url":"http://cdn.example.test/song.mp3","bitRate":320000,"extName":"mp3","fileSize":9600000,"timeLength":240}}"""
        )
        val api = KugouCloudApi(transport, clock = FakeKugouClock())
        val result = api.trackUrl(
            KugouCloudTrack(
                title = "Song A",
                artist = "Artist A",
                hash = "ABC123",
                albumAudioId = "123"
            )
        )

        val success = assertIs<KugouCloudResult.Success<KugouCloudTrackUrl>>(result)
        assertEquals("http://cdn.example.test/song.mp3", success.value.url)
        assertEquals(320, success.value.bitrate)
        assertEquals("mp3", success.value.extension)
        assertEquals("320", success.value.quality)
        assertEquals("md3-v5-url", success.value.resolver)
        assertEquals("/v5/url", transport.requests.single().url.path)
        assertEquals("trackercdn.kugou.com", transport.requests.single().url.host)
        assertTrue("hash" in transport.requests.single().url.queryNames())
        assertTrue("cmd" in transport.requests.single().url.queryNames())
        assertTrue("key" in transport.requests.single().url.queryNames())
        assertTrue("signature" in transport.requests.single().url.queryNames())
    }

    @Test
    fun vipTrackUrlUsesMd3PrivUrlProtocolFirst() {
        val transport = FakeCloudTransport(
            """{"status":1,"data":{"priv_status":1,"url":["https://cdn.example.test/128.mp3","https://cdn.example.test/320.mp3"],"fileSize":9600000,"timeLength":240,"bitRate":320000,"extName":"mp3"}}"""
        )
        val api = KugouCloudApi(transport, clock = FakeKugouClock())
        val result = api.trackUrl(
            KugouCloudTrack(
                title = "Song A",
                artist = "Artist A",
                hash = "ABC123",
                albumAudioId = "123"
            ),
            KugouApiCredential(
                token = "TEST_TOKEN_DO_NOT_LOG",
                userId = "TEST_USER_DO_NOT_LOG",
                vipToken = "VIP_TOKEN",
                vipType = 6,
            ),
            quality = "128",
        )

        val success = assertIs<KugouCloudResult.Success<KugouCloudTrackUrl>>(result)
        assertEquals("https://cdn.example.test/128.mp3", success.value.url)
        assertEquals("128", success.value.quality)
        assertEquals("md3-v6-priv-url", success.value.resolver)
        val request = transport.requests.single()
        assertEquals("tracker.kugou.com", request.url.host)
        assertEquals("/v6/priv_url", request.url.path)
        assertTrue(request.bodySize > 0)
        assertTrue("signature" in request.url.queryNames())
        assertTrue("appid" in request.url.queryNames())
        assertTrue("clientver" in request.url.queryNames())
    }

    @Test
    fun trackUrlFailsClosedWhenNoPlayableAddressExists() {
        val transport = FakeCloudTransport(
            """{"status":0,"errcode":20006,"error":"signature"}"""
        )
        val api = KugouCloudApi(transport, clock = FakeKugouClock())
        val result = api.trackUrl(
            KugouCloudTrack("Song", "Artist", "ABC123", null)
        )
        assertIs<KugouCloudResult.Failure>(result)
    }

    private fun credential() = KugouApiCredential(
        token = "TEST_TOKEN_DO_NOT_LOG",
        userId = "TEST_USER_DO_NOT_LOG"
    )

    private class FakeCloudTransport(
        var body: String
    ) : HttpTransport {
        val requests = mutableListOf<HttpRequest>()

        override fun execute(
            request: HttpRequest,
            cancellation: CancellationToken
        ): NetworkResult<HttpResponse> {
            requests += request
            require(request.url.scheme == "https")
            return NetworkResult.Success(
                HttpResponse(
                    statusCode = 200,
                    contentType = "application/json",
                    headers = emptyList(),
                    body = body.encodeToByteArray()
                )
            )
        }
    }
}
