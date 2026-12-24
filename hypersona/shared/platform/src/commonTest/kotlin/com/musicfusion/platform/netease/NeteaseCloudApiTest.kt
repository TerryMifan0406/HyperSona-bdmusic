package com.musicfusion.platform.netease

import com.musicfusion.network.CancellationToken
import com.musicfusion.network.HttpRequest
import com.musicfusion.network.HttpResponse
import com.musicfusion.network.HttpTransport
import com.musicfusion.network.NetworkResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class NeteaseCloudApiTest {
    @Test
    fun dailyRecommendationsParsesTracksAndUpgradesCoverUrl() {
        val api = NeteaseCloudApi(
            FakeTransport(
                """
                {
                  "code": 200,
                  "data": {
                    "dailySongs": [
                      {
                        "id": 123,
                        "name": "Test Song",
                        "ar": [{"name": "Artist A"}, {"name": "Artist B"}],
                        "al": {"name": "Test Album", "picUrl": "http://p1.music.126.net/a.jpg"},
                        "dt": 180000,
                        "fee": 8
                      }
                    ]
                  }
                }
                """.trimIndent()
            )
        )
        val result = api.dailyRecommendations(null)
        val tracks = assertIs<NeteaseCloudResult.Success<List<NeteaseTrack>>>(result).value
        assertEquals(1, tracks.size)
        assertEquals("123", tracks[0].id)
        assertEquals("Test Song", tracks[0].title)
        assertEquals("Artist A / Artist B", tracks[0].artist)
        assertEquals("Test Album", tracks[0].album)
        assertEquals(180000L, tracks[0].durationMs)
        assertEquals("https://p1.music.126.net/a.jpg", tracks[0].coverUrl)
    }

    @Test
    fun userPlaylistsMarksLikedPlaylistBySpecialType() {
        val api = NeteaseCloudApi(
            FakeTransport(
                """
                {
                  "code": 200,
                  "more": false,
                  "playlist": [
                    {"id": 10, "name": "我喜欢的音乐", "trackCount": 42, "specialType": 5, "coverImgUrl": "http://p1.music.126.net/liked.jpg", "creator": {"userId": 42}},
                    {"id": 11, "name": "通勤", "trackCount": 12, "specialType": 0}
                  ]
                }
                """.trimIndent()
            )
        )
        val credential = NeteaseCredential.parse("MUSIC_U=TEST_ONLY; __csrf=TEST_CSRF")!!
        val page = assertIs<NeteaseCloudResult.Success<NeteasePlaylistPage>>(
            api.userPlaylists(credential, "42")
        ).value
        assertEquals(2, page.items.size)
        assertTrue(page.items[0].isLiked)
        assertEquals("https://p1.music.126.net/liked.jpg", page.items[0].coverUrl)
        assertEquals(false, page.items[1].isLiked)
        assertEquals(false, page.hasMore)
    }

    @Test
    fun userPlaylistRequestIncludesCurrentUserId() {
        val api = NeteaseCloudApi(FakeTransport("""{"code":200,"more":false,"playlist":[]}"""))
        val credential = NeteaseCredential.parse("MUSIC_U=TEST_ONLY; __csrf=TEST_CSRF")!!

        val result = api.userPlaylists(credential, "123456", limit = 25, offset = 50)

        assertIs<NeteaseCloudResult.Success<NeteasePlaylistPage>>(result)
        assertEquals(
            "\"uid\":\"123456\",\"limit\":25,\"offset\":50,\"includeVideo\":false",
            api.userPlaylistFields("123456", 25, 50),
        )
    }

    @Test
    fun userPlaylistDoesNotMarkAnotherUsersLikedListAsCurrentFavorite() {
        val api = NeteaseCloudApi(
            FakeTransport(
                """{"code":200,"more":false,"playlist":[{"id":10,"name":"我喜欢的音乐","specialType":5,"creator":{"userId":99}}]}"""
            )
        )
        val credential = NeteaseCredential.parse("MUSIC_U=TEST_ONLY")!!

        val page = assertIs<NeteaseCloudResult.Success<NeteasePlaylistPage>>(
            api.userPlaylists(credential, "42")
        ).value

        assertEquals(false, page.items.single().isLiked)
    }

    @Test
    fun playlistTracksParsesArrayContent() {
        val api = NeteaseCloudApi(
            FakeTransport(
                """
                {
                  "code": 200,
                  "playlist": {
                    "id": 99,
                    "tracks": [
                      {
                        "id": 456,
                        "name": "Playlist Track",
                        "ar": [{"name": "Singer"}],
                        "al": {"name": "Album", "picUrl": "http://p1.music.126.net/b.jpg"},
                        "dt": 200000
                      }
                    ]
                  }
                }
                """.trimIndent()
            )
        )
        val tracks = assertIs<NeteaseCloudResult.Success<List<NeteaseTrack>>>(
            api.playlistTracks(null, "99")
        ).value
        assertEquals(1, tracks.size)
        assertEquals("Playlist Track", tracks[0].title)
        assertEquals("https://p1.music.126.net/b.jpg", tracks[0].coverUrl)
    }

    @Test
    fun playlistTracksUsesTrackIdsToCompletePartialTrackArrayInOriginalOrder() {
        val transport = FakeTransport(
            listOf(
                """{"code":200,"playlist":{"id":99,"tracks":[{"id":456,"name":"First","ar":[{"name":"Singer"}],"al":{"name":"Album"}}],"trackIds":[{"id":456},{"id":789}]}}""",
                """{"code":200,"songs":[{"id":789,"name":"Second","ar":[{"name":"Singer"}],"al":{"name":"Album"},"dt":170000}]}""",
            )
        )
        val api = NeteaseCloudApi(transport)

        val tracks = assertIs<NeteaseCloudResult.Success<List<NeteaseTrack>>>(
            api.playlistTracks(null, "99")
        ).value

        assertEquals(listOf("456", "789"), tracks.map { it.id })
        assertEquals(listOf("First", "Second"), tracks.map { it.title })
    }

    @Test
    fun trackUrlUpgradesHttpAndDetectsTrial() {
        val api = NeteaseCloudApi(
            FakeTransport(
                """
                {
                  "code": 200,
                  "data": [{
                    "id": 123,
                    "url": "http://m8.music.126.net/test.mp3",
                    "code": 200,
                    "br": 128000,
                    "type": "mp3",
                    "level": "standard",
                    "freeTrialInfo": {"start": 0, "end": 30}
                  }]
                }
                """.trimIndent()
            )
        )
        val url = assertIs<NeteaseCloudResult.Success<NeteaseTrackUrl>>(
            api.trackUrl(null, "123")
        ).value
        assertEquals("https://m8.music.126.net/test.mp3", url.url)
        assertEquals("mp3", url.extension)
        assertTrue(url.isTrial)
        assertTrue(!url.toString().contains("test.mp3"))
    }

    @Test
    fun accountProfileTreats301AsRejectedCredential() {
        val api = NeteaseCloudApi(
            FakeTransport("""{"code":301,"msg":"需要登录"}""")
        )
        val credential = NeteaseCredential.parse("MUSIC_U=TEST_ONLY")!!
        val result = api.accountProfile(credential)
        val failure = assertIs<NeteaseCloudResult.Failure>(result)
        assertEquals(NeteaseCloudFailureKind.REJECTED, failure.kind)
    }

    @Test
    fun searchSongsParsesAlbumAndArtistIdentifiers() {
        val api = NeteaseCloudApi(
            FakeTransport(
                """
                {
                  "code": 200,
                  "result": {
                    "songs": [{
                      "id": 321,
                      "name": "Search Song",
                      "ar": [{"id": 654, "name": "Search Artist"}],
                      "al": {"id": 987, "name": "Search Album", "picUrl": "//p1.music.126.net/c.jpg"},
                      "dt": 201000
                    }]
                  }
                }
                """.trimIndent()
            )
        )
        val tracks = assertIs<NeteaseCloudResult.Success<List<NeteaseTrack>>>(
            api.searchSongs(null, "Search Song", 20, 0)
        ).value
        assertEquals(1, tracks.size)
        assertEquals("321", tracks[0].id)
        assertEquals("987", tracks[0].albumId)
        assertEquals("654", tracks[0].artistId)
        assertEquals("https://p1.music.126.net/c.jpg", tracks[0].coverUrl)
    }

    @Test
    fun albumDetailParsesMetadataAndTracks() {
        val api = NeteaseCloudApi(
            FakeTransport(
                """
                {
                  "code": 200,
                  "album": {
                    "id": 88,
                    "name": "Album Detail",
                    "picUrl": "http://p1.music.126.net/album.jpg",
                    "publishTime": 1700000000000,
                    "artist": {"id": 77, "name": "Album Artist"}
                  },
                  "songs": [{
                    "id": 89,
                    "name": "Album Track",
                    "ar": [{"id": 77, "name": "Album Artist"}],
                    "al": {"id": 88, "name": "Album Detail"},
                    "dt": 150000
                  }]
                }
                """.trimIndent()
            )
        )
        val detail = assertIs<NeteaseCloudResult.Success<NeteaseAlbumDetail>>(
            api.albumDetail(null, "88")
        ).value
        assertEquals("Album Detail", detail.name)
        assertEquals("Album Artist", detail.artist)
        assertEquals("https://p1.music.126.net/album.jpg", detail.coverUrl)
        assertEquals(1, detail.tracks.size)
        assertEquals("Album Track", detail.tracks[0].title)
    }

    @Test
    fun artistSongsParsesHotSongs() {
        val api = NeteaseCloudApi(
            FakeTransport(
                """
                {
                  "code": 200,
                  "hotSongs": [{
                    "id": 1001,
                    "name": "Artist Track",
                    "ar": [{"id": 55, "name": "Artist Name"}],
                    "al": {"id": 66, "name": "Artist Album"},
                    "dt": 190000
                  }]
                }
                """.trimIndent()
            )
        )
        val tracks = assertIs<NeteaseCloudResult.Success<List<NeteaseTrack>>>(
            api.artistSongs(null, "55", 20, 0)
        ).value
        assertEquals(1, tracks.size)
        assertEquals("Artist Track", tracks[0].title)
        assertEquals("Artist Name", tracks[0].artist)
    }

    @Test
    fun lyricsParsesYrcLrcAndTranslation() {
        val api = NeteaseCloudApi(
            FakeTransport(
                """
                {
                  "code": 200,
                  "lrc": {"lyric": "[00:01.00]Line"},
                  "tlyric": {"lyric": "[00:01.00]Translation"},
                  "yrc": {"lyric": "[1000,2000](1000,500,0)Line"}
                }
                """.trimIndent()
            )
        )
        val payload = assertIs<NeteaseCloudResult.Success<NeteaseLyricPayload>>(
            api.lyrics(null, "123")
        ).value
        assertEquals("[00:01.00]Line", payload.lrc)
        assertEquals("[00:01.00]Translation", payload.translation)
        assertEquals("[1000,2000](1000,500,0)Line", payload.yrc)
    }

    @Test
    fun commentsMergeHotAndLatestWithoutDuplicates() {
        val api = NeteaseCloudApi(
            FakeTransport(
                """
                {
                  "code": 200,
                  "hotComments": [{
                    "commentId": 1,
                    "content": "Hot",
                    "likedCount": 9,
                    "time": 1700000000000,
                    "user": {"nickname": "Hot User", "avatarUrl": "http://p1.music.126.net/u.jpg"}
                  }],
                  "comments": [{
                    "commentId": 1,
                    "content": "Duplicate",
                    "likedCount": 9
                  }, {
                    "commentId": 2,
                    "content": "Latest",
                    "likedCount": 2,
                    "user": {"nickname": "Latest User"}
                  }]
                }
                """.trimIndent()
            )
        )
        val comments = assertIs<NeteaseCloudResult.Success<List<NeteaseComment>>>(
            api.comments(null, "123", 20, 0)
        ).value
        assertEquals(2, comments.size)
        assertEquals("Hot", comments[0].content)
        assertEquals("Latest", comments[1].content)
        assertEquals("https://p1.music.126.net/u.jpg", comments[0].avatarUrl)
    }

    @Test
    fun personalFmParsesDataArray() {
        val api = NeteaseCloudApi(
            FakeTransport(
                """
                {
                  "code": 200,
                  "data": [{
                    "id": 7001,
                    "name": "FM Track",
                    "ar": [{"name": "FM Artist"}],
                    "al": {"name": "FM Album"},
                    "dt": 180000
                  }]
                }
                """.trimIndent()
            )
        )
        val tracks = assertIs<NeteaseCloudResult.Success<List<NeteaseTrack>>>(
            api.personalFm(null)
        ).value
        assertEquals(1, tracks.size)
        assertEquals("FM Track", tracks[0].title)
    }

    @Test
    fun cloudSongsParsesNestedSimpleSong() {
        val api = NeteaseCloudApi(
            FakeTransport(
                """
                {
                  "code": 200,
                  "data": [{
                    "simpleSong": {
                      "id": 8001,
                      "name": "Cloud Track",
                      "ar": [{"name": "Cloud Artist"}],
                      "al": {"name": "Cloud Album", "picUrl": "http://p1.music.126.net/cloud.jpg"},
                      "dt": 160000
                    }
                  }]
                }
                """.trimIndent()
            )
        )
        val tracks = assertIs<NeteaseCloudResult.Success<List<NeteaseTrack>>>(
            api.cloudSongs(NeteaseCredential.parse("MUSIC_U=TEST_ONLY")!!, 20, 0)
        ).value
        assertEquals("Cloud Track", tracks[0].title)
        assertEquals("https://p1.music.126.net/cloud.jpg", tracks[0].coverUrl)
    }

    @Test
    fun songQualityDetailsParsesAvailableLevels() {
        val transport = FakeTransport(
            """
            {
              "code": 200,
              "data": {
                "l": {"br": 128000, "sr": 44100, "type": "mp3"},
                "m": {"br": 192000, "sr": 44100, "type": "mp3"},
                "h": {"br": 320000, "sr": 44100, "type": "mp3"},
                "sq": {"br": 935088, "sr": 44100, "type": "flac"},
                "db": {"br": 0, "sr": 48000, "bitDepth": 24, "type": "flac"}
              }
            }
            """.trimIndent()
        )
        val api = NeteaseCloudApi(transport)
        val details = assertIs<NeteaseCloudResult.Success<List<NeteaseQualityDetail>>>(
            api.songQualityDetails(null, "186016")
        ).value
        assertEquals(listOf("standard", "higher", "exhigh", "lossless", "dolby"), details.map { it.level })
        assertEquals("FLAC", details.last().codec)
        assertEquals(48000, details.last().sampleRate)
        assertEquals(24, details.last().bits)
        assertEquals(935088, details[3].bitrate)
        assertTrue(transport.requests.single().url.path.contains("/weapi/song/music/detail/get"))
    }

    @Test
    fun albumSubscriptionUsesCredentialAndWeapiPath() {
        val transport = FakeTransport("""{"code":200}""")
        val api = NeteaseCloudApi(transport)
        val credential = NeteaseCredential.parse("MUSIC_U=TEST_ONLY; __csrf=TEST_CSRF")!!
        assertIs<NeteaseCloudResult.Success<Unit>>(
            api.setAlbumSubscribed(credential, "88", true)
        )
        assertTrue(transport.requests.single().url.path.contains("/weapi/album/sub"))
    }

    private class FakeTransport(private val responseBodies: List<String>) : HttpTransport {
        constructor(responseBody: String) : this(listOf(responseBody))

        val requests = mutableListOf<HttpRequest>()
        private var nextResponse = 0

        override fun execute(
            request: HttpRequest,
            cancellation: CancellationToken
        ): NetworkResult<HttpResponse> {
            requests += request
            return NetworkResult.Success(
                HttpResponse(
                    statusCode = 200,
                    contentType = "application/json",
                    headers = emptyList(),
                    body = responseBodies.getOrElse(nextResponse++) { responseBodies.last() }.encodeToByteArray()
                )
            )
        }
    }
}
