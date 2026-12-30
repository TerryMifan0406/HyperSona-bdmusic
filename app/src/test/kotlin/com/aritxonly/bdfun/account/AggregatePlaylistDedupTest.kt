package com.aritxonly.bdfun.account

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AggregatePlaylistDedupTest {
    private fun track(id: String, title: String, artist: String = "Singer") = HyperSonaTrack(
        id = id,
        title = title,
        artist = artist,
    )

    private fun entry(provider: HyperSonaProvider, id: String, title: String, artist: String = "Singer") =
        AggregatePlaylistTrack(provider, track(id, title, artist), addedAtMs = 100L)

    @Test fun dedupKeepsHigherPriorityPlatformByTitleAndArtist() {
        val entries = listOf(
            entry(HyperSonaProvider.NETEASE, "n1", "晴天", "周杰伦"),
            entry(HyperSonaProvider.QQ, "q1", " 晴天 ", "周杰伦 "),
            entry(HyperSonaProvider.KUGOU, "k1", "晴天", "周杰伦"),
            entry(HyperSonaProvider.NETEASE, "n2", "七里香", "周杰伦"),
        )
        val priority = listOf(HyperSonaProvider.KUGOU, HyperSonaProvider.NETEASE, HyperSonaProvider.QQ)
        val deduped = dedupeAggregateTracks(entries, priority)
        assertEquals(2, deduped.size)
        assertEquals("k1", deduped[0].track.id)
        assertEquals("n2", deduped[1].track.id)
    }

    @Test fun dedupReplacesEarlierEntryWhenLaterHigherPriorityCopyAppears() {
        val entries = listOf(
            entry(HyperSonaProvider.QQ, "q1", "Same Song", "Same Artist").copy(addedAtMs = 500L),
            entry(HyperSonaProvider.KUGOU, "k1", "same song", "same artist").copy(addedAtMs = 600L),
        )
        val deduped = dedupeAggregateTracks(entries, AggregatePlaylistSettings.DEFAULT_PRIORITY)
        assertEquals(1, deduped.size)
        assertEquals(HyperSonaProvider.KUGOU, deduped.single().provider)
        assertEquals("k1", deduped.single().track.id)
        assertEquals(500L, deduped.single().addedAtMs)
    }

    @Test fun mergeWithoutDedupKeepsCrossPlatformDuplicates() {
        val existing = listOf(entry(HyperSonaProvider.NETEASE, "n1", "Song", "Artist"))
        val result = mergeAggregateTracks(
            existing = existing,
            provider = HyperSonaProvider.KUGOU,
            incoming = listOf(track("k1", "Song", "Artist")),
            deduplicate = false,
            priority = AggregatePlaylistSettings.DEFAULT_PRIORITY,
            nowMs = 1_000L,
        )
        assertEquals(2, result.tracks.size)
        assertEquals(1, result.added)
        assertEquals(0, result.skipped)
    }

    @Test fun mergeWithDedupReplacesLowerPriorityAndSkipsLowerPriorityIncoming() {
        val existing = listOf(entry(HyperSonaProvider.NETEASE, "n1", "Song", "Artist"))
        val upgraded = mergeAggregateTracks(
            existing = existing,
            provider = HyperSonaProvider.KUGOU,
            incoming = listOf(track("k1", "Song", "Artist")),
            deduplicate = true,
            priority = AggregatePlaylistSettings.DEFAULT_PRIORITY,
            nowMs = 2_000L,
        )
        assertEquals(1, upgraded.tracks.size)
        assertEquals(HyperSonaProvider.KUGOU, upgraded.tracks.single().provider)
        assertEquals(1, upgraded.added)
        assertEquals(0, upgraded.skipped)

        val skipped = mergeAggregateTracks(
            existing = upgraded.tracks,
            provider = HyperSonaProvider.QQ,
            incoming = listOf(track("q1", "Song", "Artist")),
            deduplicate = true,
            priority = AggregatePlaylistSettings.DEFAULT_PRIORITY,
            nowMs = 3_000L,
        )
        assertEquals(1, skipped.tracks.size)
        assertEquals(HyperSonaProvider.KUGOU, skipped.tracks.single().provider)
        assertEquals(0, skipped.added)
        assertEquals(1, skipped.skipped)
        assertTrue(skipped.tracks.single().addedAtMs > 0L)
    }

    @Test fun mergeWithDedupAlsoSatisfiesProviderPriorityFromSettingOrder() {
        val priority = listOf(HyperSonaProvider.QQ, HyperSonaProvider.NETEASE, HyperSonaProvider.KUGOU)
        val existing = listOf(entry(HyperSonaProvider.KUGOU, "k1", "Song", "Artist"))
        val result = mergeAggregateTracks(
            existing = existing,
            provider = HyperSonaProvider.QQ,
            incoming = listOf(track("q1", "Song", "Artist")),
            deduplicate = true,
            priority = priority,
            nowMs = 1_000L,
        )
        assertEquals(HyperSonaProvider.QQ, result.tracks.single().provider)
        assertEquals(1, result.added)
    }
}
