package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.model.video.Quality
import com.aritxonly.bdfun.core.model.video.VideoDetail
import com.aritxonly.bdfun.core.model.video.VideoDetailCounts
import com.aritxonly.bdfun.core.model.video.VideoDetailInfo
import com.aritxonly.bdfun.core.model.video.VideoDetailInteraction
import com.aritxonly.bdfun.core.model.video.VideoDetailOwner
import com.aritxonly.bdfun.core.model.video.VideoDimension
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.core.model.video.VideoItemExtras
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoAspectRatioTest {
    private fun item(width: Int, height: Int) = VideoItem(
        bvid = "BV1", aid = 1, title = "", cover = "", ownerName = "", ownerFace = "",
        ownerMid = 0, play = 0, danmaku = 0, duration = 0, pubdate = 0,
        extras = VideoItemExtras(videoDimension = VideoDimension(width, height)),
    )

    private fun detail(width: Int, height: Int) = VideoDetail(
        bvid = "BV1", aid = 1, title = "", cover = "", desc = "",
        owner = VideoDetailOwner("", "", 0, ""),
        counts = VideoDetailCounts(0, 0, 0, 0, 0, 0, 0),
        info = VideoDetailInfo(0, 0, 0, "", emptyList()),
        interaction = VideoDetailInteraction(),
        videoDimension = VideoDimension(width, height),
    )

    @Test fun entrySnapshotGivesPortraitRatioBeforeLoad() {
        val ratio = resolveVideoAspectRatio(null, null, item(1080, 1920))
        assertEquals(1080f / 1920f, ratio!!, 0.0001f)
        assertTrue(isPortraitAspectRatio(ratio))
    }

    @Test fun detailDimensionOverridesEntrySnapshotUntilPlayInfoArrives() {
        val ratio = resolveVideoAspectRatio(null, detail(2160, 2880), item(1920, 1080))
        assertEquals(2160f / 2880f, ratio!!, 0.0001f)
    }

    @Test fun playInfoQualityHasHighestPriority() {
        val quality = Quality(id = 80, label = "", width = 1920, height = 1080, frameRate = "", codec = "", videoUrl = "")
        val ratio = resolveVideoAspectRatio(quality, detail(1080, 1920), item(1080, 1920))
        assertEquals(1920f / 1080f, ratio!!, 0.0001f)
        assertFalse(isPortraitAspectRatio(ratio))
    }

    @Test fun unknownDimensionsFallBackToNullLandscape() {
        assertNull(resolveVideoAspectRatio(null, detail(0, 0), item(0, 0)))
        assertFalse(isPortraitAspectRatio(null))
        assertFalse(isPortraitAspectRatio(1f))
    }
}
