package com.aritxonly.bdfun.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class FullscreenRecommendationScrimTest {
    @Test fun overlappingMasksCrossFadeWithoutABrightnessDip() {
        val target = 0.62f
        for (old in listOf(0f, 0.35f, 0.62f, 0.82f)) {
            for (progress in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
                val incoming = target * progress
                val outgoing = old * recommendationChromeOpacity(progress)
                val blended = incoming + outgoing * (1f - incoming)
                assertEquals(old + (target - old) * progress, blended, 0.0001f)
            }
        }
    }
}
