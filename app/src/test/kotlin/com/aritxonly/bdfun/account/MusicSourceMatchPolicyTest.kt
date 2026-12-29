package com.aritxonly.bdfun.account

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicSourceMatchPolicyTest {
    private fun track(
        id: String,
        title: String,
        artist: String,
        album: String = "",
        durationMs: Long? = null,
    ) = HyperSonaTrack(id = id, title = title, artist = artist, album = album, durationMs = durationMs)

    @Test fun matchesExactTitleSingerAndDurationOnOtherPlatforms() {
        val results = linkedMapOf(
            HyperSonaProvider.KUGOU to listOf(track("kg1", "回声", "那英", "回声", 305_410L)),
            HyperSonaProvider.QQ to listOf(track("tx1", "回声", "那英", "回声", 305_000L)),
            HyperSonaProvider.NETEASE to listOf(track("wy1", "回声", "那英", "回声", 305_000L)),
        )
        val ranked = MusicSourceMatchPolicy.rank(
            sourceProvider = HyperSonaProvider.QQ,
            title = "回声",
            artist = "那英",
            album = "回声",
            durationMs = 305_000L,
            results = results,
        )
        assertEquals(listOf(HyperSonaProvider.KUGOU, HyperSonaProvider.NETEASE), ranked.map { it.provider })
    }

    @Test fun rejectsCandidatesWithDifferentDuration() {
        val results = mapOf(
            HyperSonaProvider.NETEASE to listOf(track("wy1", "LA Girls", "Charlie Puth", "", 212_000L)),
        )
        val ranked = MusicSourceMatchPolicy.rank(
            sourceProvider = HyperSonaProvider.QQ,
            title = "LA Girls",
            artist = "Charlie Puth",
            album = "",
            durationMs = 197_000L,
            results = results,
        )
        assertTrue(ranked.isEmpty())
    }

    @Test fun distinguishesLiveVersionFromStudioVersion() {
        val results = mapOf(
            HyperSonaProvider.KUGOU to listOf(track("kg1", "Hello (Live)", "Adele", "", 295_000L)),
        )
        val ranked = MusicSourceMatchPolicy.rank(
            sourceProvider = HyperSonaProvider.QQ,
            title = "Hello",
            artist = "Adele",
            album = "25",
            durationMs = 295_000L,
            results = results,
        )
        assertTrue(ranked.isEmpty())
    }

    @Test fun normalizesSingerOrderAndDuplicateSingers() {
        val results = mapOf(
            HyperSonaProvider.NETEASE to listOf(track("wy1", "Song", "B & A", "", 200_000L)),
        )
        val ranked = MusicSourceMatchPolicy.rank(
            sourceProvider = HyperSonaProvider.QQ,
            title = "Song",
            artist = "A / B",
            album = "",
            durationMs = 200_000L,
            results = results,
        )
        assertEquals("wy1", ranked.single().track.id)
    }

    @Test fun matchesKuwoExternalCandidateWhenOnlyKuwoHasSong() {
        val results = linkedMapOf(
            HyperSonaProvider.NETEASE to listOf(track("wy1", "夜色", "艺涛", "夜色", 361_000L)),
            HyperSonaProvider.KUGOU to listOf(track("kg1", "夜色", "艺涛", "夜色", 361_000L)),
        )
        val external = mapOf(
            "kw" to listOf(
                LxFallbackTrack(
                    source = "kw",
                    track = track("5073569", "夜色", "玉置浩二", "惠威试音碟-人声篇", 313_000L),
                ),
            ),
        )
        val ranked = MusicSourceMatchPolicy.rank(
            sourceProvider = HyperSonaProvider.QQ,
            title = "夜色 (Night)",
            artist = "玉置浩二 (たまき こうじ)",
            album = "惠威试音碟-人声篇",
            durationMs = 313_000L,
            results = results,
            externalResults = external,
        )
        assertEquals("5073569", ranked.single().track.id)
        assertEquals("kw", ranked.single().lxSource)
    }

    @Test fun albumMatchOutranksTitleOnlyMatchWhenIntervalDiffers() {
        val results = linkedMapOf(
            HyperSonaProvider.NETEASE to listOf(track("wy-other", "LA Girls", "Charlie Puth", "Other", 198_000L)),
            HyperSonaProvider.KUGOU to listOf(track("kg-album", "LA Girls", "Charlie Puth", "Voicenotes", 199_000L)),
        )
        val ranked = MusicSourceMatchPolicy.rank(
            sourceProvider = HyperSonaProvider.QQ,
            title = "LA Girls",
            artist = "Charlie Puth",
            album = "Voicenotes",
            durationMs = 197_000L,
            results = results,
        )
        assertEquals(listOf("kg-album", "wy-other"), ranked.map { it.track.id })
    }
}
