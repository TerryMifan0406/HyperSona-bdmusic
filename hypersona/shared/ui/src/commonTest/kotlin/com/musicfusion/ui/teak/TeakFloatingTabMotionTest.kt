package com.musicfusion.ui.teak

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TeakFloatingTabMotionTest {
    @Test
    fun stretchScalesWithVelocityAndClampsAtMaximum() {
        val width = 60f
        val slow = teakFloatingTabStretch(120f, width)
        val fast = teakFloatingTabStretch(480f, width)
        val beyond = teakFloatingTabStretch(1_200f, width)

        assertTrue(slow > 0f)
        assertTrue(fast > slow)
        assertTrue(abs(beyond - 0.18f) < 0.0001f)
    }

    @Test
    fun targetUsesNearestRoundedTabAndClampsToRange() {
        assertEquals(0, teakFloatingTabTarget(-4f, 5))
        assertEquals(2, teakFloatingTabTarget(2.49f, 5))
        assertEquals(3, teakFloatingTabTarget(2.51f, 5))
        assertEquals(4, teakFloatingTabTarget(8f, 5))
        assertEquals(0, teakFloatingTabTarget(2f, 0))
    }

    @Test
    fun transformOriginLeansInVelocityDirection() {
        val right = teakFloatingTabTransformOriginX(600f, 0.18f)
        val left = teakFloatingTabTransformOriginX(-600f, 0.18f)
        assertEquals(0.5f, teakFloatingTabTransformOriginX(0f, 0.18f))
        assertTrue(right > 0.5f)
        assertTrue(left < 0.5f)
    }
}
