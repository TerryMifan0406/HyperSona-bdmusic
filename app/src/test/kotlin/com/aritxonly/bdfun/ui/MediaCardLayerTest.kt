package com.aritxonly.bdfun.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaCardLayerTest {
    @Test fun smallCardsFitWithoutAllocatingOversizedSurfaces() {
        assertTrue(fitsMediaCardLayer(554f, 570f))
        assertTrue(fitsMediaCardLayer(1024f, 512f))
        assertFalse(fitsMediaCardLayer(1024f, 513f))
        assertFalse(fitsMediaCardLayer(1216f, 2640f))
    }

    @Test fun sharedRowsRespectTheSamePixelBudgetRegardlessOfOrientation() {
        assertTrue(fitsMediaCardLayer(1140f, 320f))
        assertTrue(fitsMediaCardLayer(320f, 1140f))
        assertFalse(fitsMediaCardLayer(1140f, 560f))
        assertFalse(fitsMediaCardLayer(560f, 1140f))
    }

    @Test fun unmeasuredOrInvalidBoundsUseNormalCompositing() {
        assertFalse(fitsMediaCardLayer(0f, 100f))
        assertFalse(fitsMediaCardLayer(-10f, -10f))
        assertFalse(fitsMediaCardLayer(Float.NaN, 570f))
        assertFalse(fitsMediaCardLayer(554f, Float.POSITIVE_INFINITY))
    }

    @Test fun sceneCanUseALargerBudgetWithoutChangingTheDefault() {
        assertTrue(fitsMediaCardLayer(1170f, 800f, 1_500_000f))
        assertFalse(fitsMediaCardLayer(1170f, 1300f, 1_500_000f))
        assertFalse(fitsMediaCardLayer(1170f, 800f))
    }
}
