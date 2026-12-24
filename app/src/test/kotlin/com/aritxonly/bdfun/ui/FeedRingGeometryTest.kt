package com.aritxonly.bdfun.ui

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 头像环「从哪一侧滑进来」的纯几何规则。 */
class FeedRingGeometryTest {
    private val width = 400f

    private fun avatar(left: Float, size: Float = 34f) = Rect(left, 0f, left + size, size)

    @Test fun partiallyVisibleAvatarRemembersTheSideItPokesOut() {
        assertEquals(FeedRingSide.Left, feedRingExitSide(avatar(-20f), width))
        assertEquals(FeedRingSide.Right, feedRingExitSide(avatar(386f), width))
        assertEquals(FeedRingSide.Left, feedRingExitSide(avatar(-40f), width))
        assertEquals(FeedRingSide.Right, feedRingExitSide(avatar(420f), width))
    }

    @Test fun fullyVisibleAvatarHasNoExitSide() {
        assertNull(feedRingExitSide(avatar(120f), width))
    }

    @Test fun offscreenStartIsFullyOutsideAndAlignedToTheTargetRow() {
        val left = feedRingOffscreenStart(FeedRingSide.Left, avatarSize = 34f, centerY = 100f, viewportWidth = width)
        assertTrue("left start must stay outside: ${left.right}", left.right <= 0f)
        assertEquals(34f, left.width, 0.001f)
        assertEquals(100f, left.top + left.height / 2f, 0.001f)
        assertTrue(feedRingIsOffscreen(left, width))

        val right = feedRingOffscreenStart(FeedRingSide.Right, avatarSize = 34f, centerY = 100f, viewportWidth = width)
        assertTrue("right start must stay outside: ${right.left}", right.left >= width)
        assertEquals(100f, right.top + right.height / 2f, 0.001f)
        assertTrue(feedRingIsOffscreen(right, width))
    }

    @Test fun nearestSideFallbackMatchesTheCloserEdge() {
        assertEquals(FeedRingSide.Left, feedRingNearestSide(avatar(10f), width))
        assertEquals(FeedRingSide.Right, feedRingNearestSide(avatar(360f), width))
    }
    @Test fun estimatedPositionStaysContinuousWhenFirstItemIsRecycled() {
        val before = feedRingAvatarX(-10, -67, 0, 5, 68f, 56, 46f)
        val after = feedRingAvatarX(-10, 1, 1, 5, 68f, 56, 46f)
        assertEquals(before, after, 0.001f)
        val scrolled = feedRingAvatarX(-10, -9, 1, 5, 68f, 56, 46f)
        assertEquals(before - 10f, scrolled, 0.001f)
    }

}
