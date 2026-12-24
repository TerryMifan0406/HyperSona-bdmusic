package com.aritxonly.bdfun.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class CommentSingleImageWidthTest {
    @Test fun widthFollowsImageOrientation() {
        assertEquals(0.6f, commentSingleImageWidthFraction(0.5f), 0f)
        assertEquals(0.8f, commentSingleImageWidthFraction(1f), 0f)
        assertEquals(1f, commentSingleImageWidthFraction(1.5f), 0f)
        assertEquals(1f, commentSingleImageWidthFraction(0f), 0f)
    }
}
