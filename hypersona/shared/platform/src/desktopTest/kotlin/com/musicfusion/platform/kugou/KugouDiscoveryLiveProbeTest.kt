package com.musicfusion.platform.kugou

import com.musicfusion.network.createPlatformHttpTransport
import kotlin.test.Test
import kotlin.test.assertTrue

/** Env-gated public-endpoint probe. It never prints titles, hashes or URLs. */
class KugouDiscoveryLiveProbeTest {

    @Test
    fun publicDiscoveryEndpoints() {
        if (System.getenv("KUGOU_DISCOVERY_PROBE") != "1") return
        val api = KugouDiscoveryApi(createPlatformHttpTransport())

        val search = api.searchSongs("周杰伦", pageSize = 3)
        val searchCount = (search as? KugouCloudResult.Success)?.value?.items?.size ?: -1
        println("DISCOVERY search=$searchCount kind=${search::class.simpleName}")

        val mixed = api.mixedSearch("周杰伦")
        val mixedValue = (mixed as? KugouCloudResult.Success)?.value
        if (mixed is KugouCloudResult.Failure) {
            println("DISCOVERY mixedFailure=${mixed.reason}")
        }
        println(
            "DISCOVERY mixed songs=${mixedValue?.songs?.size ?: -1} " +
                "albums=${mixedValue?.albums?.size ?: -1} " +
                "artists=${mixedValue?.artists?.size ?: -1} " +
                "playlists=${mixedValue?.playlists?.size ?: -1}"
        )

        val ranks = api.rankList()
        val rankItems = (ranks as? KugouCloudResult.Success)?.value
        println("DISCOVERY ranks=${rankItems?.size ?: -1}")
        val firstRank = rankItems?.firstOrNull()
        if (firstRank != null) {
            val rankSongs = api.rankSongs(firstRank.id, pageSize = 3)
            if (rankSongs is KugouCloudResult.Failure) {
                println("DISCOVERY rankSongsFailure=${rankSongs.reason}")
            }
            println(
                "DISCOVERY rankSongs=" +
                    ((rankSongs as? KugouCloudResult.Success)?.value?.items?.size ?: -1)
            )
        }

        val albums = api.newAlbums(pageSize = 3)
        val albumItems = (albums as? KugouCloudResult.Success)?.value?.items
        println("DISCOVERY newAlbums=${albumItems?.size ?: -1}")
        val firstAlbum = albumItems?.firstOrNull()
        if (firstAlbum != null) {
            val detail = api.albumDetail(firstAlbum.id)
            println("DISCOVERY albumDetail=${detail::class.simpleName}")
            val albumSongs = api.albumSongs(firstAlbum.id, pageSize = 3)
            if (albumSongs is KugouCloudResult.Failure) {
                println("DISCOVERY albumSongsFailure=${albumSongs.reason}")
            }
            println(
                "DISCOVERY albumSongs=" +
                    ((albumSongs as? KugouCloudResult.Success)?.value?.items?.size ?: -1)
            )
        }

        val firstArtist = mixedValue?.artists?.firstOrNull()
        if (firstArtist != null) {
            val detail = api.artistDetail(firstArtist.id)
            println("DISCOVERY artistDetail=${detail::class.simpleName}")
            val artistAlbums = api.artistAlbums(firstArtist.id, pageSize = 3)
            println(
                "DISCOVERY artistAlbums=" +
                    ((artistAlbums as? KugouCloudResult.Success)?.value?.items?.size ?: -1)
            )
            val artistSongs = api.artistSongs(firstArtist.id, pageSize = 3)
            println(
                "DISCOVERY artistSongs=" +
                    ((artistSongs as? KugouCloudResult.Success)?.value?.items?.size ?: -1)
            )
        }

        assertTrue(searchCount >= 0)
    }
}
