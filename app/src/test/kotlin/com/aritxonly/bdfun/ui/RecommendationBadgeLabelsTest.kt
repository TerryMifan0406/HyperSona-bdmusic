package com.aritxonly.bdfun.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class RecommendationBadgeLabelsTest {
    @Test
    fun verticalMarkerAndRecommendationBecomeSeparateCapsules() {
        assertEquals(listOf("竖屏", "2万点赞"), recommendationBadgeLabels("竖屏 | 2万点赞", followed = false))
        assertEquals(listOf("继续观看", "竖屏"), recommendationBadgeLabels("继续观看｜竖屏", followed = false))
    }

    @Test
    fun otherReasonsKeepTheirTextAndFollowBadgeAppearsAtMostOnce() {
        assertEquals(listOf("继续观看 | 已追番"), recommendationBadgeLabels("继续观看 | 已追番", followed = false))
        assertEquals(listOf("竖屏", "已关注"), recommendationBadgeLabels("竖屏│已关注", followed = true))
        assertEquals(listOf("2万点赞", "已关注"), recommendationBadgeLabels("2万点赞", followed = true))
    }
}
