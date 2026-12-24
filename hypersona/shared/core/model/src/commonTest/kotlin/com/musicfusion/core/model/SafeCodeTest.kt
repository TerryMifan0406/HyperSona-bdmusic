package com.musicfusion.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SafeCodeTest {

    @Test
    fun m06T03_fixedWhitelistIsExplicitAndUnique() {
        val values = SafeCode.entries
        assertTrue(values.isNotEmpty())
        assertEquals(values.size, values.toSet().size)
        assertTrue(values.contains(SafeCode.OK))
        assertTrue(values.contains(SafeCode.AUTH_DENIED))
        assertTrue(values.contains(SafeCode.STORAGE_UNAVAILABLE))
    }

    @Test
    fun arbitraryUserOrServerTextCannotBecomeACode() {
        assertEquals(SafeCode.UNKNOWN, SafeCode.fromWireOrUnknown("TEST_COOKIE_DO_NOT_LOG_7f29"))
        assertEquals(SafeCode.UNKNOWN, SafeCode.fromWireOrUnknown("AUTH_DENIED; token=TEST_TOKEN_DO_NOT_LOG_8c31"))
        assertEquals(SafeCode.UNKNOWN, SafeCode.fromWireOrUnknown(null))
        assertEquals(SafeCode.UNKNOWN, SafeCode.fromWireOrUnknown(""))
    }

    @Test
    fun knownNamesMapOnlyToTheirEnumValue() {
        assertEquals(SafeCode.AUTH_DENIED, SafeCode.fromWireOrUnknown("AUTH_DENIED"))
        assertEquals(SafeCode.UNKNOWN, SafeCode.fromWireOrUnknown("auth_denied"))
    }
}
