package com.aritxonly.bdfun.core.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class MusicTrackFilterPolicyTest {
    private data class Track(val name: String, val vip: Boolean)

    private val tracks = listOf(
        Track("free-a", false),
        Track("vip-b", true),
        Track("free-c", false),
    )

    @Test fun disabledKeepsEveryTrackInOriginalOrder() {
        assertEquals(tracks, filterVipTracks(false, tracks) { it.vip })
    }

    @Test fun enabledRemovesVipTracksAndKeepsOrder() {
        assertEquals(listOf("free-a", "free-c"), filterVipTracks(true, tracks) { it.vip }.map { it.name })
    }

    @Test fun enabledOnAllVipListReturnsEmpty() {
        val allVip = listOf(Track("vip-a", true), Track("vip-b", true))
        assertEquals(emptyList<Track>(), filterVipTracks(true, allVip) { it.vip })
    }
}
