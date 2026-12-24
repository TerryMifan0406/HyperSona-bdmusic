package com.aritxonly.bdfun.infra.bili

import org.junit.Assert.*
import org.junit.Test

class SpaceCountsAndWebImTest {
    @Test fun onlyCookieLoginUsesWebMessages() {
        assertTrue(useWebIm(true, ""))
        assertFalse(useWebIm(false, ""))
        assertFalse(useWebIm(true, "app"))
    }

}
