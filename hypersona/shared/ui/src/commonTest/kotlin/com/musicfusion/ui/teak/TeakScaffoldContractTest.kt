package com.musicfusion.ui.teak

import kotlin.test.Test
import kotlin.test.assertEquals

class TeakScaffoldContractTest {
    @Test
    fun interfaceStyleUsesBdFunStorageValues() {
        assertEquals(TeakInterfaceStyle.Official, TeakInterfaceStyle.fromStoredValue(0))
        assertEquals(TeakInterfaceStyle.Classic, TeakInterfaceStyle.fromStoredValue(1))
        assertEquals(TeakInterfaceStyle.HyperOs4, TeakInterfaceStyle.fromStoredValue(2))
        assertEquals(TeakInterfaceStyle.Official, TeakInterfaceStyle.fromStoredValue(Int.MAX_VALUE))
    }

    @Test
    fun adaptiveTeakUiRevisionIsPinned() {
        assertEquals(40, TeakScaffoldContract.adaptiveTeakUiRevision.length)
    }
}
