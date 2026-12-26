package com.aritxonly.bdfun.core.domain

import org.junit.Assert.*
import org.junit.Test

class HomeChannelPolicyTest {
    @Test fun recommendedCannotBeDisabledAndUnknownKeysAreIgnored() {
        assertEquals(setOf("recommend"), HomeChannelPolicy.normalize(emptySet()))
        assertEquals(setOf("recommend"), HomeChannelPolicy.normalize(setOf("unknown")))
    }
    @Test fun filteringKeepsStableIdentityAndOrder() {
        val visible = HomeChannelPolicy.visible(setOf("playlist", "local", "cinema", "live"))
        assertEquals(listOf("recommend", "playlist", "local"), visible.map { it.key })
        assertEquals(listOf(0, 1, 2), visible.map { it.ordinal })
        assertEquals(listOf("recommend", "local"), HomeChannelPolicy.visible(setOf("local")).map { it.key })
    }
    @Test fun removingCurrentChannelFallsBackToRecommend() {
        assertEquals(0, HomeChannelPolicy.selected(4, setOf("live")))
        assertEquals(2, HomeChannelPolicy.selected(2, setOf("local")))
        assertEquals(0, HomeChannelPolicy.selected(99, HomeChannelPolicy.defaults))
    }
}
