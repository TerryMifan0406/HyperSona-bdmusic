package com.aritxonly.bdfun

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class MainTabMotionTest {
    @Test fun restoredPageAndHomeRequestKeepSelectionAndPositionTogether() = runBlocking {
        val motion = MainTabMotion.saver(3).restore(2)!!
        assertEquals(2, motion.currentPage)
        assertEquals(2f, motion.position, 0f)
        motion.scrollToPage(0)
        assertEquals(0, motion.settledPage)
        assertEquals(0, motion.targetPage)
        assertEquals(0f, motion.position, 0f)
        assertFalse(motion.isScrollInProgress)
    }
}
