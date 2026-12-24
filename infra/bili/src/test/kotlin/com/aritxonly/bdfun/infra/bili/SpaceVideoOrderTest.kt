package com.aritxonly.bdfun.infra.bili

import org.junit.Assert.assertEquals
import org.junit.Test

class SpaceVideoOrderTest {
    @Test fun usesServerSortParameters() {
        assertEquals("pubdate", spaceVideoOrder(false))
        assertEquals("click", spaceVideoOrder(true))
    }
}
