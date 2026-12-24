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

class KugouDiscoveryApiTest {

    @Test
    fun searchSongsParsesUppercaseSearchShape() {
        val transport = FixtureTransport(
            """/song_search_v2""" to
                """{"status":1,"error_code":0,"data":{"page":1,"pagesize":5,"total":1,"lists":[{"SongName":"晴天","SingerName":"周杰伦","SingerId":[7],"FileHash":"ABC123","AlbumID":123,"AlbumName":"叶惠美","Duration":269,"Image":"http://img.test/{size}/cover.jpg","Privilege":10,"PayType":3}]}}"""
        )
        val api = KugouDiscoveryApi(transport, clock = FakeKugouClock())
        val result = api.searchSongs("周杰伦", pageSize = 5)

        val page = assertIs<KugouCloudResult.Success<KugouDiscoveryPage<KugouCloudTrack>>>(result)
            .value
        val song = page.items.single()
        assertEquals("晴天", song.title)
        assertEquals("周杰伦", song.artist)
        assertEquals("7", song.artistId)
        assertEquals("ABC123", song.hash)
        assertEquals(269_000L, song.durationMs)
        assertEquals("https://img.test/400/cover.jpg", song.coverUrl)
        assertEquals(10, song.privilege)
        assertEquals(3, song.payType)
        assertTrue("signature" in transport.requests.single().url.queryNames())
    }

    @Test
    fun suggestionsAndMixedSearchParseLists() {
        val transport = FixtureTransport(
            """/v2/getSearchTip""" to
                """{"status":1,"data":[{"keyword":"周杰伦 晴天"},{"keyword":"周杰伦 稻香"}]}""",
            """/v3/search/mixed""" to
                """{"status":1,"data":{"correctiontip":"","songs":[{"SongName":"晴天","SingerName":"周杰伦","FileHash":"ABC"}],"albums":[{"albumid":1,"albumname":"叶惠美","singername":"周杰伦"}],"artists":[{"author_id":2,"author_name":"周杰伦"}],"playlists":[{"specialid":"collection_1","specialname":"周杰伦歌单","songcount":20}]}}"""
        )
        val api = KugouDiscoveryApi(transport, clock = FakeKugouClock())

        val suggestions = assertIs<KugouCloudResult.Success<KugouSearchSuggestions>>(
            api.searchSuggestions("周杰伦")
        ).value
        assertEquals(listOf("周杰伦 晴天", "周杰伦 稻香"), suggestions.items)

        val mixed = assertIs<KugouCloudResult.Success<KugouMixedSearchResult>>(
            api.mixedSearch("周杰伦")
        ).value
        assertEquals(1, mixed.songs.size)
        assertEquals(1, mixed.albums.size)
        assertEquals(1, mixed.artists.size)
        assertEquals(1, mixed.playlists.size)
    }

    @Test
    fun rankListAndSongsParse() {
        val transport = FixtureTransport(
            """/ocean/v6/rank/list""" to
                """{"status":1,"error_code":0,"data":{"info":[{"rankid":8888,"rankname":"TOP500","banner_9":"http://img.test/{size}/rank.png","play_times":123,"new_cycle":1800}]}}""",
            """/openapi/kmr/v2/rank/audio""" to
                """{"status":1,"error_code":0,"data":{"total":1,"songlist":[{"base":{"audio_name":"A - B","album_id":9,"album_audio_id":10},"audio_info":{"hash":"RANKHASH","duration":180000},"album_info":{"album_name":"Album"},"authors":[{"author_name":"A"}]}]}}"""
        )
        val api = KugouDiscoveryApi(transport, clock = FakeKugouClock())

        val ranks = assertIs<KugouCloudResult.Success<List<KugouRankSummary>>>(
            api.rankList()
        ).value
        assertEquals("8888", ranks.single().id)
        assertEquals("TOP500", ranks.single().name)

        val songs = assertIs<KugouCloudResult.Success<KugouDiscoveryPage<KugouCloudTrack>>>(
            api.rankSongs("8888")
        ).value
        assertEquals("B", songs.items.single().title)
        assertEquals("RANKHASH", songs.items.single().hash)
    }

    @Test
    fun newAlbumsAlbumDetailAndAlbumSongsParse() {
        val transport = FixtureTransport(
            """/musicadservice/v1/mobile_newalbum_sp""" to
                """{"status":1,"error_code":0,"data":{"chn":[{"albumid":100,"albumname":"新专辑","singername":"歌手A","imgurl":"http://img/album","publishtime":"2026-12-14","songcount":3}]}}""",
            """/kmr/v2/albums""" to
                """{"status":1,"data":[{"album_id":100,"album_name":"专辑详情","author_name":"歌手A","sizable_cover":"http://img/detail","publish_date":"2026-12-14"}]}""",
            """/v1/album_audio/lite""" to
                """{"status":1,"data":{"total":1,"songs":[{"base":{"audio_name":"歌手A - 歌曲A","album_id":100,"album_audio_id":200},"audio_info":{"hash":"ALBUMHASH","duration":240},"album_info":{"album_name":"专辑详情"},"authors":[{"author_name":"歌手A"}]}]}}"""
        )
        val api = KugouDiscoveryApi(transport, clock = FakeKugouClock())

        val albums = assertIs<KugouCloudResult.Success<KugouDiscoveryPage<KugouAlbumSummary>>>(
            api.newAlbums()
        ).value
        assertEquals("100", albums.items.single().id)
        assertEquals("新专辑", albums.items.single().name)

        val detail = assertIs<KugouCloudResult.Success<KugouAlbumSummary>>(
            api.albumDetail("100")
        ).value
        assertEquals("专辑详情", detail.name)

        val songs = assertIs<KugouCloudResult.Success<KugouDiscoveryPage<KugouCloudTrack>>>(
            api.albumSongs("100")
        ).value
        assertEquals("歌曲A", songs.items.single().title)
        assertEquals("ALBUMHASH", songs.items.single().hash)
    }

    @Test
    fun artistDetailAlbumsAndSongsParse() {
        val transport = FixtureTransport(
            """/kmr/v3/author""" to
                """{"status":1,"data":{"author_id":7,"author_name":"歌手A","avatar":"http://img/avatar","intro":"介绍","fans":99,"song_count":20,"album_count":2}}""",
            """/kmr/v1/author/albums""" to
                """{"status":1,"data":{"total":1,"info":[{"albumid":101,"albumname":"歌手专辑","singername":"歌手A"}]}}""",
            """/kmr/v1/audio_group/author""" to
                """{"status":1,"data":{"total":1,"info":[{"songname":"歌手歌曲","author_name":"歌手A","hash":"ARTISTHASH","album_audio_id":301}]}}"""
        )
        val api = KugouDiscoveryApi(transport, clock = FakeKugouClock())

        val detail = assertIs<KugouCloudResult.Success<KugouArtistDetail>>(
            api.artistDetail("7")
        ).value
        assertEquals("歌手A", detail.name)
        assertEquals("介绍", detail.intro)

        val albums = assertIs<KugouCloudResult.Success<KugouDiscoveryPage<KugouAlbumSummary>>>(
            api.artistAlbums("7")
        ).value
        assertEquals("歌手专辑", albums.items.single().name)

        val songs = assertIs<KugouCloudResult.Success<KugouDiscoveryPage<KugouCloudTrack>>>(
            api.artistSongs("7")
        ).value
        assertEquals("歌手歌曲", songs.items.single().title)
        assertEquals("ARTISTHASH", songs.items.single().hash)
    }

    @Test
    fun searchArtistsAndAlbumsParse() {
        val transport = FixtureTransport(
            """/api/v3/search/singer""" to
                """{"status":1,"data":{"page":1,"pagesize":20,"total":1,"lists":[{"author_id":7,"author_name":"歌手A","avatar":"http://img/avatar","fans":99,"song_count":20,"album_count":2}]}}""",
            """/api/v3/search/album""" to
                """{"status":1,"data":{"page":1,"pagesize":20,"total":1,"lists":[{"albumid":101,"albumname":"专辑A","singername":"歌手A","imgurl":"http://img/album","songcount":8}]}}"""
        )
        val api = KugouDiscoveryApi(transport, clock = FakeKugouClock())

        val artists = assertIs<KugouCloudResult.Success<KugouDiscoveryPage<KugouArtistSummary>>>(
            api.searchArtists("歌手A")
        ).value
        assertEquals(1, artists.total)
        assertEquals("歌手A", artists.items.single().name)
        assertEquals("https://img/avatar", artists.items.single().coverUrl)

        val albums = assertIs<KugouCloudResult.Success<KugouDiscoveryPage<KugouAlbumSummary>>>(
            api.searchAlbums("专辑A")
        ).value
        assertEquals("101", albums.items.single().id)
        assertEquals("专辑A", albums.items.single().name)
        assertEquals(8, albums.items.single().songCount)
    }

    @Test
    fun personalFmAndSongCommentsParse() {
        val transport = FixtureTransport(
            """/v2/personal_recommend""" to
                """{"status":1,"data":{"song_list":[{"base":{"audio_name":"歌手 - FM歌曲","album_id":9,"album_audio_id":10},"audio_info":{"hash":"FMHASH","duration":210},"album_info":{"album_name":"FM专辑"},"info":{"image":"http://img.test/{size}/fm.jpg","duration":210000},"singerinfo":[{"name":"歌手"}],"authors":[{"author_name":"歌手"}],"songid":7788,"rec_song_info":{"cur_mark":"FM-TOKEN"}}]}}""",
            """/mcomment/v1/cmtlist""" to
                """{"status":1,"data":{"total":2,"childrenid":"child_1","list":[{"commentid":"c1","user_name":"听众A","user_id":9911,"special_child_id":"child_1","tid":"c1","user_pic":"http://img/avatar","content":"很好听","createtime":1700000000,"like_count":12,"reply_num":3}],"hot_list":{"list":[{"commentid":"c2","username":"歌手B","content":"谢谢大家","like":{"count":99},"isAuthor":1}]}}}"""
        )
        val api = KugouDiscoveryApi(transport, clock = FakeKugouClock())

        val fm = assertIs<KugouCloudResult.Success<List<KugouCloudTrack>>>(
            api.personalFm(KugouPersonalFmRequest(mode = "normal", songPoolId = 2))
        ).value
        assertEquals("FM歌曲", fm.single().title)
        assertEquals("FMHASH", fm.single().hash)
        assertEquals("歌手", fm.single().artist)
        assertEquals("https://img.test/400/fm.jpg", fm.single().coverUrl)
        assertEquals("7788", fm.single().songId)
        assertEquals("FM-TOKEN", fm.single().curMark)

        val comments = assertIs<KugouCloudResult.Success<KugouCommentPage>>(
            api.songComments("10")
        ).value
        assertEquals(2, comments.total)
        assertEquals("child_1", comments.childrenId)
        assertEquals("很好听", comments.comments.single().content)
        assertEquals(12, comments.comments.single().likes)
        assertEquals("9911", comments.comments.single().userId)
        assertEquals("child_1", comments.comments.single().specialId)
        assertEquals("c1", comments.comments.single().topCommentId)
        assertEquals(99, comments.hotComments.single().likes)
        assertTrue(comments.hotComments.single().isArtist)
    }

    private class FixtureTransport(
        private vararg val fixtures: Pair<String, String>
    ) : HttpTransport {
        val requests = mutableListOf<HttpRequest>()

        override fun execute(
            request: HttpRequest,
            cancellation: CancellationToken
        ): NetworkResult<HttpResponse> {
            requests += request
            require(request.url.scheme == "https")
            val body = fixtures.firstOrNull { request.url.path == it.first }?.second
                ?: error("unexpected path ${request.url.path}")
            return NetworkResult.Success(
                HttpResponse(200, "application/json", emptyList(), body.encodeToByteArray())
            )
        }
    }
}
