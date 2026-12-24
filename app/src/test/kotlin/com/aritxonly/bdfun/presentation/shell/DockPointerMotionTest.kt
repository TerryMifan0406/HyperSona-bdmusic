package com.aritxonly.bdfun

import androidx.compose.ui.geometry.Offset
import com.aritxonly.bdfun.feature.video.application.DiscReleaseAction
import com.aritxonly.bdfun.ui.DiscGestureGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DockPointerMotionTest {
    private val geometry = DiscGestureGeometry(32f, 8f, 8f)

    @Test
    fun smallRepeatedMovementsLeaveTheDiscTapAndHoldEligible() {
        val disc = DockPointerMotion(true, 6f, geometry)
        val search = DockPointerMotion(false, 6f, geometry)
        for (motion in listOf(disc, search)) {
            motion.move(Offset(4f, 0f), Offset(4f, 0f))
            motion.move(Offset.Zero, Offset(-4f, 0f))
        }
        assertFalse(disc.dragging)
        assertTrue(search.dragging)
        assertEquals(DiscReleaseAction.Open, disc.discAction(Offset.Zero, false))
        assertEquals(DiscReleaseAction.None, disc.discAction(Offset.Zero, true))
    }

    @Test
    fun exactTouchSlopDoesNotCancelHoldAndReturningInsideOpensTheDisc() {
        val disc = DockPointerMotion(true, 6f, geometry)
        disc.move(Offset(8f, 0f), Offset(8f, 0f))
        assertFalse(disc.dragging)
        assertEquals(DiscReleaseAction.None, disc.discAction(Offset(8f, 0f), false))
        disc.move(Offset(9f, 0f), Offset(1f, 0f))
        assertTrue(disc.dragging)
        disc.move(Offset(7f, 0f), Offset(-2f, 0f))
        assertEquals(DiscReleaseAction.Open, disc.discAction(Offset(7f, 0f), false))
    }

    @Test
    fun downwardSwipeTogglesPlaybackAndCommitsTheStackSwitch() {
        val disc = DockPointerMotion(true, 6f, geometry)
        assertEquals(DiscReleaseAction.None, disc.discAction(Offset(0f, 31f), false))
        val action = disc.discAction(Offset(0f, 32f), false)
        assertEquals(DiscReleaseAction.TogglePlayback, action)
        assertEquals(DockGesture.Switch, DockGesture.Horizontal.onDiscRelease(action))
        assertEquals(DiscReleaseAction.None, disc.discAction(Offset(0f, 48f), true))
        val up = disc.discAction(Offset(0f, -32f), false)
        assertEquals(DiscReleaseAction.Exit, up)
        assertEquals(DockGesture.Dismiss, DockGesture.Switch.onDiscRelease(up))
    }

    @Test
    fun equalDiagonalPrefersHorizontalOnlyOnDiscAndUsesTheFinalAxis() {
        val diagonal = Offset(-32f, 32f)
        val disc = DockPointerMotion(true, 6f, geometry)
        val search = DockPointerMotion(false, 6f, geometry)
        assertTrue(disc.isHorizontal(diagonal))
        assertFalse(search.isHorizontal(diagonal))
        val action = disc.discAction(diagonal, false)
        assertEquals(DiscReleaseAction.Next, action)
        assertEquals(DockGesture.Horizontal, DockGesture.Switch.onDiscRelease(action))
        assertEquals(DiscReleaseAction.None, search.discAction(diagonal, false))
        assertEquals(DockGesture.Switch, DockGesture.Switch.onDiscRelease(DiscReleaseAction.None))
    }
}
