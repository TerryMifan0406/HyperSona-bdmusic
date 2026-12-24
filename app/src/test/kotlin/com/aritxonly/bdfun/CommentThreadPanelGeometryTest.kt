package com.aritxonly.bdfun.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 楼中楼面板几何：原来写进 Dialog 窗口参数的那套数值，改成覆盖层后必须逐值复刻。
 */
class CommentThreadPanelGeometryTest {

    private fun rect(
        width: Int = 1080,
        height: Int = 2400,
        playerBottom: Float = 607.5f,
        minTop: Float = 0f,
        paneWidth: Int? = null,
        safeRight: Int = 0,
        overlap: Float = 0f,
    ) = resolveCommentThreadPanelRect(
        containerWidthPx = width, containerHeightPx = height,
        playerBottomPx = playerBottom, minTopPx = minTop,
        paneWidthPx = paneWidth, safeRightPx = safeRight, overlapPx = overlap,
    )

    @Test
    fun portraitPanelStartsAtPlayerBottomAndReachesScreenBottom() {
        val r = rect()
        assertEquals(0, r.x)
        assertEquals(607, r.y)
        assertEquals(1080, r.width)
        // 底边始终是屏幕底：高度 = 屏幕高 - 顶边。
        assertEquals(2400 - 607, r.height)
    }

    @Test
    fun collapsedPlayerMovesPanelDown() {
        val expanded = rect(playerBottom = 607.5f)
        val collapsed = rect(playerBottom = 1600f)
        assertTrue(collapsed.y > expanded.y)
        assertEquals(2400 - 1600, collapsed.height)
    }

    @Test
    fun minTopWinsWithoutPlayer() {
        // 动态详情没有播放器，播放器底边是 0，靠 minTop（状态栏 + 返回键）把面板压下来。
        val r = rect(playerBottom = 0f, minTop = 260f)
        assertEquals(260, r.y)
        assertEquals(2400 - 260, r.height)
    }

    @Test
    fun overlapPullsPanelUpByOnePixelBudget() {
        // 2dp 接缝补偿：顶边比播放器底边再高一点，避免露出主评论区。
        val r = rect(playerBottom = 600f, overlap = 6f)
        assertEquals(594, r.y)
    }

    @Test
    fun splitPaneSticksToRightAndLeavesSafeArea() {
        val r = rect(paneWidth = 420, safeRight = 60)
        assertEquals(1080 - 420 - 60, r.x)
        assertEquals(420, r.width)
        assertEquals(607, r.y)
    }

    @Test
    fun panelNeverEscapesContainer() {
        val r = rect(playerBottom = 2400f)
        assertEquals(2400, r.y)
        assertEquals(1, r.height)
        val wide = rect(playerBottom = 600f, paneWidth = 4000, safeRight = 0)
        assertEquals(1080, wide.width)
        assertEquals(0, wide.x)
    }

    @Test
    fun zeroSizedContainerYieldsEmptyRect() {
        val r = resolveCommentThreadPanelRect(
            containerWidthPx = 0, containerHeightPx = 0,
            playerBottomPx = 0f, minTopPx = 0f, paneWidthPx = null, safeRightPx = 0,
        )
        assertEquals(CommentThreadPanelRect(), r)
    }
}
