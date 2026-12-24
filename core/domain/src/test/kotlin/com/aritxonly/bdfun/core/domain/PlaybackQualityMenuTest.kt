package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.model.video.PlayInfo
import com.aritxonly.bdfun.core.model.video.Quality
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackQualityMenuTest {
    private val info = PlayInfo(
        qualities = listOf(Quality(80, "1080P", 1920, 1080, "", "", "url")),
        audioUrl = "audio",
        fallbackUrl = null,
        durationMs = 1_000,
        acceptQuality = listOf(120, 80, 74),
        supportedQualities = mapOf(120 to "4K", 80 to "1080P", 74 to "720P60"),
    )

    @Test
    fun nonVipSeesOnlyAdvertisedVipFormatsAsLocked() {
        assertEquals(
            listOf(PlaybackQualityOption(120, "4K", vipLocked = true), PlaybackQualityOption(80, "1080P")),
            playbackQualityMenu(info, viewerVip = false),
        )
        assertEquals(listOf(80), info.qualities.map { it.id })
    }

    @Test
    fun vipSeesOnlyPlayableFormatsAndNoMembershipPromptOptions() {
        assertEquals(listOf(PlaybackQualityOption(80, "1080P")), playbackQualityMenu(info, viewerVip = true))
    }

    @Test
    fun anAdvertisedVipTierWithAnActualStreamRemainsPlayable() {
        val withStream = info.copy(qualities = info.qualities + Quality(120, "4K", 3840, 2160, "", "", "url4k"))
        assertEquals(
            listOf(PlaybackQualityOption(120, "4K"), PlaybackQualityOption(80, "1080P")),
            playbackQualityMenu(withStream, viewerVip = false),
        )
    }
}
