package com.aritxonly.teakui.material

import org.junit.Assert.*
import org.junit.Test

class GlassRegionsTest {
    @Test fun homeGroupsFloatingButtonWithDockWithoutBlurringMiddle() {
        val widgets = listOf(
            GlassRegion(290, 160, 921, 286), GlassRegion(1040, 160, 1172, 292),
            GlassRegion(150, 2400, 887, 2564), GlassRegion(920, 2400, 1084, 2564),
            GlassRegion(1046, 2120, 1172, 2246),
        )
        val input = widgets.map { requireNotNull(it.padded(94, 94, 1216, 2640)) }
        val groups = planGlassRegions(input)
        assertEquals(setOf(setOf(0, 1), setOf(2, 3, 4)), groups.map { it.indices.toSet() }.toSet())
        for (batch in groups) for (i in batch.indices) {
            assertEquals(batch.region, batch.region.union(input[i]))
        }
    }

    @Test fun progressiveAndOpticalUseOnlyRequiredPixels() {
        val input = listOf(
            GlassRegion(0, 0, 1216, 397).padded(101, 101, 1216, 2640),
            GlassRegion(290, 160, 921, 286).padded(0, 0, 1216, 2640),
            GlassRegion(150, 2400, 887, 2564).padded(0, 0, 1216, 2640),
            GlassRegion(920, 2400, 1084, 2564).padded(0, 0, 1216, 2640),
            GlassRegion(1046, 2120, 1172, 2246).padded(0, 0, 1216, 2640),
        ).requireNoNulls()
        val groups = planGlassRegions(input, 101).sortedBy { it.region.top }
        assertEquals(2, groups.size)
        assertEquals(GlassRegion(0, 0, 1216, 512), groups.first().region)
        assertEquals(setOf(2, 3, 4), groups.last().indices.toSet())
        assertEquals(GlassRegion(128, 2112, 1184, 2592), groups.last().region)
    }

    @Test fun movingOrTransformedConsumerCannotReadPastSharedPixels() {
        val r = GlassRegion(0, 0, 1216, 512)
        assertTrue(r.covers(0f, 0f, 1216, 397, 101, 1216, 2640))
        assertFalse(r.covers(0f, 14.5f, 1216, 397, 101, 1216, 2640))
        assertFalse(r.covers(Float.NaN, 0f, 120, 90, 0, 1216, 2640))
        assertFalse(r.covers(0f, 120f, 1216, 397, 0, 1216, 2640))
        assertFalse(r.covers(-.1f, 0f, 120, 90, 0, 1216, 2640))
    }

    @Test fun clipsHaloAndRejectsUnplacedOrPartlyOutside() {
        assertEquals(GlassRegion(0, 0, 101, 103), GlassRegion(2, 3, 88, 90).padded(16, 16, 101, 103))
        assertNull(GlassRegion(0, 0, 0, 30).padded(10, 10, 80, 80))
        assertNull(GlassRegion(-1, 0, 20, 30).padded(10, 10, 80, 80))
        assertNull(GlassRegion(41, 0, 81, 30).padded(10, 10, 80, 80))
    }

    @Test fun isolatedSparseLargeOrCrowdedSurfacesUseOriginal() {
        val a = GlassRegion(0, 0, 100, 100)
        assertTrue(planGlassRegions(listOf(a)).isEmpty())
        assertTrue(planGlassRegions(listOf(a, a.copy(top = 700, bottom = 800))).isEmpty())
        assertTrue(planGlassRegions(List(25) { a }).isEmpty())
        assertTrue(planGlassRegions(List(2) { GlassRegion(0, 0, 2000, 2000) }).isEmpty())
        assertEquals(a, planGlassRegions(listOf(a, a)).single().region)
    }
}
