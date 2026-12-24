package com.musicfusion.ui.teak

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TeakSearchTransitionStateTest {

    @Test
    fun immediateOpenAndCloseUseSettledValues() = runBlocking {
        val state = TeakSearchTransitionState()

        assertEquals(0f, state.progress.value)
        assertFalse(state.foregroundVisible)

        state.showImmediately()
        assertEquals(1f, state.progress.value)
        assertEquals(0f, state.underlayAlpha.value)
        assertEquals(1f, state.foregroundAlpha.value)
        assertTrue(state.foregroundVisible)

        state.hideImmediately()
        assertEquals(0f, state.progress.value)
        assertEquals(1f, state.underlayAlpha.value)
        assertEquals(0f, state.foregroundAlpha.value)
        assertFalse(state.foregroundVisible)
    }
}
