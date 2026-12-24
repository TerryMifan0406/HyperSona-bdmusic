package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.domain.shouldContinueOnVideoExit
import org.junit.Assert.*
import org.junit.Test

class VideoExitOwnershipTest {
    @Test fun relatedVideoCannotContinueOnReturnToThePreviousVideo() {
        assertFalse(shouldContinueOnVideoExit(enabled = true, returningToVideo = true))
        assertFalse(shouldContinueOnVideoExit(enabled = false, returningToVideo = true))
        assertTrue(shouldContinueOnVideoExit(enabled = true, returningToVideo = false))
        assertFalse(shouldContinueOnVideoExit(enabled = false, returningToVideo = false))
    }

    private val pauses = com.aritxonly.bdfun.core.application.PlaybackPauseRegistry()
    @Test fun aResumingVideoPausesTheOtherPageBeforeItPlays() {
        val first = Any()
        val related = Any()
        val calls = mutableListOf<String>()
        pauses.register(first) { allowResume -> calls += "first:$allowResume" }
        pauses.register(related) { allowResume -> calls += "related:$allowResume" }
        pauses.pauseOthers(first)
        pauses.pauseOthers(related)
        assertEquals(listOf("related:true", "first:true"), calls)
    }
    @Test fun finishingOldActivityDoesNotPauseTheNewVideo() {
        val old = Any()
        val next = Any()
        val calls = mutableListOf<String>()
        val oldHook: (Boolean) -> Unit = { calls += "old:$it" }
        val newHook: (Boolean) -> Unit = { calls += "new:$it" }
        pauses.register(old, oldHook)
        pauses.register(next, newHook)
        try {
            pauses.pauseFor(old)
            assertEquals(listOf("old:false"), calls)
        } finally {
            pauses.unregister(oldHook)
            pauses.unregister(newHook)
        }
    }
    @Test fun dismissedPipCannotAutomaticallyResume() {
        val owner = Any()
        var allowResume = true
        val hook: (Boolean) -> Unit = { allowResume = it }
        pauses.register(owner, hook)
        try {
            pauses.pauseFor(owner)
            assertFalse(allowResume)
        } finally { pauses.unregister(hook) }
    }
    @Test fun destroyedPlayerIsNotCalledAgain() {
        val owner = Any()
        var calls = 0
        val hook: (Boolean) -> Unit = { calls++ }
        pauses.register(owner, hook)
        pauses.unregister(hook)
        pauses.pauseFor(owner)
        assertEquals(0, calls)
    }
}
