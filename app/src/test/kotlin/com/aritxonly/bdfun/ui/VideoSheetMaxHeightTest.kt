package com.aritxonly.bdfun.ui

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class VideoSheetMaxHeightTest {
    @Test fun topEdgeTouchesPlayerBottom() {
        // 1011dp 高的窗口、半屏播放器底边 261dp：面板最高正好 750dp，顶边落在 261dp。
        assertEquals(742.dp, resolveVideoSheetMaxHeight(1011.dp, 261.dp, 600.dp))
        assertEquals(261.dp, 1011.dp - 750.dp)
    }

    @Test fun unknownPlayerBottomKeepsTheFallback() {
        assertEquals(600.dp, resolveVideoSheetMaxHeight(1011.dp, null, 600.dp))
        assertEquals(600.dp, resolveVideoSheetMaxHeight(1011.dp, 0.dp, 600.dp))
    }

    @Test fun shortWindowsKeepAUsableMinimum() {
        assertEquals(12.dp, resolveVideoSheetMaxHeight(400.dp, 380.dp, 600.dp))
    }
}
