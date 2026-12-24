package com.musicfusion.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MfIconsTest {
    @Test
    fun everySemanticIconResolvesThroughTheRegistry() {
        val specs = MfIconKind.entries.associateWith { it.iconSpec() }

        assertEquals(MfIconKind.entries.size, specs.size)
        assertTrue(specs.values.all { it.vector.name.isNotBlank() })
    }

    @Test
    fun miuixIsThePrimaryIconSource() {
        val sourceCounts = MfIconKind.entries
            .map { it.iconSpec().source }
            .groupingBy { it }
            .eachCount()

        assertTrue(sourceCounts.getValue(MfIconSource.MIUIX) > sourceCounts.getValue(MfIconSource.LUCIDE_FALLBACK))
        assertEquals(8, sourceCounts.getValue(MfIconSource.LUCIDE_FALLBACK))
    }
}
