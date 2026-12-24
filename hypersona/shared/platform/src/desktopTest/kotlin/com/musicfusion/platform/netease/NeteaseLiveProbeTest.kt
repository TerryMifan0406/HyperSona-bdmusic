package com.musicfusion.platform.netease

import com.musicfusion.network.createPlatformHttpTransport
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class NeteaseLiveProbeTest {
    @Test
    fun publicWeapiPathParsesDailyHotPlaylistAndHttpsMedia() {
        if (System.getenv("RUN_NETEASE_LIVE_PROBE") != "1") return
        val api = NeteaseCloudApi(createPlatformHttpTransport())

        val daily = assertIs<NeteaseCloudResult.Success<List<NeteaseTrack>>>(
            api.dailyRecommendations(null)
        ).value
        assertTrue(daily.isNotEmpty(), "daily recommendations should be non-empty")

        val charts = assertIs<NeteaseCloudResult.Success<List<NeteaseChart>>>(
            api.hotCharts(null)
        ).value
        assertTrue(charts.isNotEmpty(), "toplist should be non-empty")

        val hotTracks = assertIs<NeteaseCloudResult.Success<List<NeteaseTrack>>>(
            api.playlistTracks(null, charts.first().id)
        ).value
        assertTrue(hotTracks.isNotEmpty(), "hot chart should contain tracks")

        val url = assertIs<NeteaseCloudResult.Success<NeteaseTrackUrl>>(
            api.trackUrl(null, daily.first().id)
        ).value
        assertTrue(url.url.startsWith("https://"))
        assertTrue(url.url.isNotBlank())
        assertEquals(true, !url.toString().contains("http"))

        val searchResults = assertIs<NeteaseCloudResult.Success<List<NeteaseTrack>>>(
            api.searchSongs(null, "Miku", 3, 0)
        ).value
        assertTrue(searchResults.isNotEmpty(), "cloud search should return songs")

        val albums = assertIs<NeteaseCloudResult.Success<List<NeteaseAlbumSummary>>>(
            api.searchAlbums(null, "Miku", 3, 0)
        ).value
        assertTrue(albums.isNotEmpty(), "cloud search should return albums")
        val album = assertIs<NeteaseCloudResult.Success<NeteaseAlbumDetail>>(
            api.albumDetail(null, albums.first().id)
        ).value
        assertTrue(album.name.isNotBlank(), "album detail should contain a title")

        val artists = assertIs<NeteaseCloudResult.Success<List<NeteaseArtistSummary>>>(
            api.searchArtists(null, "Miku", 3, 0)
        ).value
        assertTrue(artists.isNotEmpty(), "cloud search should return artists")
        val artistTracks = assertIs<NeteaseCloudResult.Success<List<NeteaseTrack>>>(
            api.artistSongs(null, artists.first().id, 5, 0)
        ).value
        assertTrue(artistTracks.isNotEmpty(), "artist songs should be present")

        val lyric = assertIs<NeteaseCloudResult.Success<NeteaseLyricPayload>>(
            api.lyrics(null, daily.first().id)
        ).value
        assertTrue(!lyric.lrc.isNullOrBlank() || !lyric.yrc.isNullOrBlank(), "lyrics should be present")

        val fm = assertIs<NeteaseCloudResult.Success<List<NeteaseTrack>>>(
            api.personalFm(null)
        ).value
        assertTrue(fm.isNotEmpty(), "personal FM should return tracks")

        val comments = assertIs<NeteaseCloudResult.Success<List<NeteaseComment>>>(
            api.comments(null, daily.first().id, 5, 0)
        ).value
        assertTrue(comments.isNotEmpty(), "comments should be present")
    }
}
