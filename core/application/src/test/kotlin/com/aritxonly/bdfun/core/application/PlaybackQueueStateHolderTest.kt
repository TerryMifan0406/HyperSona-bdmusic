package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.model.video.VideoItem
import org.junit.Assert.*
import org.junit.Test

class PlaybackQueueStateHolderTest {
    @Test fun stalePaginationCompletionDoesNotUnlockNewQueue() {
        val queue = PlaybackQueueStateHolder()
        queue.set(listOf(video("a")), "a")
        val old = queue.generation()
        queue.setLoadingMore(old, true)
        queue.set(listOf(video("b")), "b")
        val current = queue.generation()
        queue.setLoadingMore(current, true)
        queue.setLoadingMore(old, false)
        assertTrue(queue.state.value.loadingMore)
        queue.setLoadingMore(current, false)
        assertFalse(queue.state.value.loadingMore)
    }
    private fun video(id: String) = VideoItem(id, 1, id, "", "", "", 0, 0, 0, 0, 0)
    @Test fun pagedUpdateKeepsCurrentSelectionAndRejectsStaleGeneration() {
        val queue = PlaybackQueueStateHolder()
        queue.set(listOf(video("a"), video("b")), "a")
        val generation = queue.generation()
        queue.select("b")
        assertTrue(queue.replaceItems(generation, listOf(video("a"), video("b"), video("c"))))
        assertEquals("c", queue.next()?.bvid)
        queue.set(listOf(video("x")), "x")
        assertFalse(queue.replaceItems(generation, listOf(video("a"))))
        assertEquals("x", queue.state.value.items.single().bvid)
    }
    @Test fun disabledQueueDoesNotAutoAdvanceAndSelectionTracksCurrentVideo() {
        val queue = PlaybackQueueStateHolder()
        queue.set(listOf(video("a"), video("b"), video("c")), "a", "", autoContinue = false)
        assertFalse(queue.hasNext())
        assertNull(queue.next())
        queue.set(listOf(video("a"), video("b"), video("c")), "a")
        queue.select("b")
        assertEquals("c", queue.next()?.bvid)
    }
    @Test fun queueKeepsOrderAndDoesNotWrapAtEnd() {
        val queue = PlaybackQueueStateHolder()
        queue.set(listOf(video("a"), video("b"), video("c")), "a")
        assertEquals("b", queue.next()?.bvid)
        assertEquals("c", queue.next()?.bvid)
        assertNull(queue.next())
    }
    @Test fun missingAnchorCannotStartQueueFromWrongItem() {
        val queue = PlaybackQueueStateHolder()
        queue.set(listOf(video("a")), "missing")
        assertFalse(queue.hasNext())
        assertNull(queue.next())
    }
    @Test fun publishedQueueIsIndependentOfMutableCallerList() {
        val queue = PlaybackQueueStateHolder()
        val items = mutableListOf(video("a"), video("b"))
        queue.set(items, "a"); items.clear()
        assertEquals("b", queue.next()?.bvid)
        queue.clear()
        assertFalse(queue.contains("a"))
        assertFalse(queue.hasNext())
    }
}
