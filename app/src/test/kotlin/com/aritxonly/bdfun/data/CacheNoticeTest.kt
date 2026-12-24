package com.aritxonly.bdfun.data

import com.aritxonly.bdfun.core.model.cache.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CacheNoticeTest {
    private fun video(progress: Float, status: CacheStatus = CacheStatus.Downloading) = CachedVideo(
        "id", CacheVideoInfo("BV", 1L, 2L, "标题", "", "", 0L, 0), CacheVideoFiles(80, ""),
        CacheTransferState(progress = progress, status = status), 0L,
    )

    @Test fun noNoticeWhenNothingIsActive() {
        assertNull(cacheNotice(emptyList()))
        assertNull(cacheNotice(listOf(video(1f, CacheStatus.Completed), video(0f, CacheStatus.Failed))))
    }

    @Test fun unchangedVisibleProgressReusesNotice() {
        val expected = CacheNotice("标题 · 29%", 29)
        assertEquals(expected, cacheNotice(listOf(video(.29f))))
        assertEquals(expected, cacheNotice(listOf(video(.299f))))
    }

    @Test fun averageOnlyIncludesQueuedAndDownloading() {
        val items = listOf(video(.5f), video(0f, CacheStatus.Queued), video(1f, CacheStatus.Completed))
        assertEquals(CacheNotice("2 个视频 · 25%", 25), cacheNotice(items))
    }
}
