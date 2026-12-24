package com.aritxonly.bdfun.infra.storage

import com.aritxonly.bdfun.core.model.user.SentRecord
import org.junit.Assert.*
import org.junit.Test

class SentHistoryMergeTest {
    private fun entry(id: Long, kind: String, time: Long) =
        SentRecord(id, kind, "text", "BV1", "title", 0, time)

    @Test fun recentRecordsMixBothKindsByTimeAndReplaceMatchingIds() {
        val initial = listOf(entry(1, "danmaku", 10), entry(2, "comment", 20), entry(3, "danmaku", 30))
        val updated = mergeSentRecord(initial, entry(4, "comment", 40), 500)
        assertEquals(listOf(4L, 3L, 2L), updated.take(3).map { it.id })
        val replaced = mergeSentRecord(updated, entry(3, "danmaku", 45), 3)
        assertEquals(listOf(3L, 4L, 2L), replaced.map { it.id })
    }

    @Test fun sameTimeAndClearReachExistingObserver() {
        val older = entry(1, "danmaku", 10)
        val latest = entry(2, "comment", 10)
        val state = SentHistoryState(listOf(older))
        val observed = state.records
        state.publish(mergeSentRecord(observed.value, latest, 500))
        assertEquals(listOf(latest, older), observed.value)
        state.publish(emptyList())
        assertTrue(observed.value.isEmpty())
    }
}
