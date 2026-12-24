package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.model.feed.FeedAuthor
import org.junit.Assert.assertEquals
import org.junit.Test

class FeedUpPagingPolicyTest {
    @Test
    fun refreshUpdatesAuthorDataAndPaginationKeepsExistingNeighbors() {
        val liveEntry = FeedAuthor(1L, "直播入口", "")
        val first = FeedAuthor(2L, "UP 2", "", hasUpdate = true)
        val second = FeedAuthor(3L, "UP 3", "")
        val appended = FeedAuthor(4L, "UP 4", "")
        val seen = first.copy(hasUpdate = false)
        assertEquals(
            listOf(liveEntry, seen, second, appended),
            mergeFeedUpAuthors(listOf(liveEntry, first, second), listOf(second, seen, appended, appended)),
        )
    }
}
