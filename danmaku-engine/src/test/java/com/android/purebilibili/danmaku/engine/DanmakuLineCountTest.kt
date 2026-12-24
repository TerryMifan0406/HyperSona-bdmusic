package com.android.purebilibili.danmaku.engine

import kotlin.test.Test
import kotlin.test.assertEquals

class DanmakuLineCountTest {
    @Test
    fun minimumAreaKeepsOneLineOnBothShortAndTallScreens() {
        assertEquals(1, danmakuLineCount(0f, 200f, 28f))
        assertEquals(1, danmakuLineCount(0f, 2400f, 16f))
    }

    @Test
    fun otherAreasStillUseTheViewportAndLineHeight() {
        assertEquals(3, danmakuLineCount(0.25f, 360f, 28f))
        assertEquals(32, danmakuLineCount(1f, 900f, 28f))
        assertEquals(150, danmakuLineCount(1f, 2400f, 16f))
    }
}
