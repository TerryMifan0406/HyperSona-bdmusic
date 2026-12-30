package com.aritxonly.bdfun.account

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistArrangementTest {
    private fun track(id: String, title: String) = HyperSonaTrack(
        id = id,
        title = title,
        artist = "artist-$id",
    )

    private val a = track("a", "Alpha")
    private val b = track("b", "beta")
    private val c = track("c", "Gamma")
    private val d = track("d", "delta")

    @Test fun reconcileCreatesSingleDefaultBatchAndTracksAddedTimes() {
        val result = reconcilePlaylistArrangement(
            stored = null,
            tracks = listOf(b, a, c),
            fallbackAddedAt = mapOf("a" to 100L, "b" to 200L),
            nowMs = 1_000L,
        )
        assertEquals(1, result.batches.size)
        assertEquals(DEFAULT_PLAYLIST_BATCH_NAME, result.batches.single().name)
        assertEquals(PlaylistSortMode.CUSTOM, result.batches.single().mode)
        assertEquals(listOf("b", "a", "c"), result.batches.single().trackKeys)
        assertEquals(100L, result.addedAtMs["a"])
        assertEquals(200L, result.addedAtMs["b"])
        assertEquals(1_000L, result.addedAtMs["c"])
    }

    @Test fun reconcileDropsRemovedKeysAndAppendsNewOnesToLastBatch() {
        val stored = PlaylistArrangement(
            batches = listOf(
                PlaylistBatch("one", "第一段", PlaylistSortMode.ALPHABETICAL_ASC, listOf("a", "b")),
                PlaylistBatch("two", "第二段", PlaylistSortMode.CUSTOM, listOf("c")),
            ),
            addedAtMs = mapOf("a" to 1L, "b" to 2L, "c" to 3L),
        )
        val result = reconcilePlaylistArrangement(
            stored = stored,
            tracks = listOf(a, c, d),
            fallbackAddedAt = mapOf("d" to 9L),
            nowMs = 1_000L,
        )
        assertEquals(listOf("one", "two"), result.batches.map { it.id })
        assertEquals(listOf("a"), result.batches[0].trackKeys)
        assertEquals(listOf("c", "d"), result.batches[1].trackKeys)
        assertEquals(mapOf("a" to 1L, "c" to 3L, "d" to 9L), result.addedAtMs)
    }

    @Test fun alphabeticalAndAddedTimeSortBothDirections() {
        val tracks = listOf(b, a, c)
        val arrangement = PlaylistArrangement(
            batches = listOf(PlaylistBatch("one", "全部", PlaylistSortMode.CUSTOM, listOf("b", "a", "c"))),
            addedAtMs = mapOf("a" to 300L, "b" to 100L, "c" to 200L),
        )
        assertEquals(listOf("a", "b", "c"), arrangePlaylistTracks(tracks, setPlaylistAllBatchesMode(arrangement, PlaylistSortMode.ALPHABETICAL_ASC, tracks)).map { it.id })
        assertEquals(listOf("c", "b", "a"), arrangePlaylistTracks(tracks, setPlaylistAllBatchesMode(arrangement, PlaylistSortMode.ALPHABETICAL_DESC, tracks)).map { it.id })
        assertEquals(listOf("b", "c", "a"), arrangePlaylistTracks(tracks, setPlaylistAllBatchesMode(arrangement, PlaylistSortMode.ADDED_ASC, tracks)).map { it.id })
        assertEquals(listOf("a", "c", "b"), arrangePlaylistTracks(tracks, setPlaylistAllBatchesMode(arrangement, PlaylistSortMode.ADDED_DESC, tracks)).map { it.id })
    }

    @Test fun switchingBackToCustomKeepsCurrentlyVisibleOrder() {
        var arrangement = PlaylistArrangement(
            batches = listOf(PlaylistBatch("one", "全部", PlaylistSortMode.CUSTOM, listOf("b", "a", "c"))),
            addedAtMs = mapOf("a" to 1L, "b" to 2L, "c" to 3L),
        )
        arrangement = setPlaylistAllBatchesMode(arrangement, PlaylistSortMode.ALPHABETICAL_ASC, listOf(b, a, c))
        arrangement = setPlaylistAllBatchesMode(arrangement, PlaylistSortMode.CUSTOM, listOf(b, a, c))
        assertEquals(listOf("a", "b", "c"), arrangement.batches.single().trackKeys)
        assertEquals(PlaylistSortMode.CUSTOM, arrangement.batches.single().mode)
    }

    @Test fun splitRenameAndMergeBatches() {
        var arrangement = PlaylistArrangement(
            batches = listOf(PlaylistBatch("one", "全部", PlaylistSortMode.ALPHABETICAL_ASC, listOf("b", "a", "c"))),
            addedAtMs = mapOf("a" to 1L, "b" to 2L, "c" to 3L),
        )
        arrangement = splitPlaylistBatch(
            arrangement = arrangement,
            batchId = "one",
            boundaryIndex = 1,
            tracks = listOf(b, a, c),
            newId = { "two" },
        )
        assertEquals(2, arrangement.batches.size)
        assertEquals(listOf("a"), arrangement.batches[0].trackKeys)
        assertEquals(listOf("b", "c"), arrangement.batches[1].trackKeys)
        assertEquals("批次 1", arrangement.batches[1].name)
        assertEquals(PlaylistSortMode.ALPHABETICAL_ASC, arrangement.batches[1].mode)
        assertEquals(listOf("a", "b", "c"), arrangePlaylistTracks(listOf(b, a, c), arrangement).map { it.id })

        // Invalid split boundaries are ignored.
        assertEquals(arrangement, splitPlaylistBatch(arrangement, "one", 0, listOf(b, a, c), newId = { "x" }))
        assertEquals(arrangement, splitPlaylistBatch(arrangement, "one", 1, listOf(b, a, c), newId = { "x" }))

        arrangement = renamePlaylistBatch(arrangement, "two", "  副歌  ")
        assertEquals("副歌", arrangement.batches[1].name)

        arrangement = mergePlaylistBatchWithPrevious(arrangement, "two", listOf(b, a, c))
        assertEquals(1, arrangement.batches.size)
        assertEquals("全部", arrangement.batches.single().name)
        assertEquals(listOf("a", "b", "c"), arrangement.batches.single().trackKeys)
        assertEquals(PlaylistSortMode.ALPHABETICAL_ASC, arrangement.batches.single().mode)
    }

    @Test fun moveBatchesAndTracksWithinBatch() {
        var arrangement = PlaylistArrangement(
            batches = listOf(
                PlaylistBatch("one", "一", PlaylistSortMode.CUSTOM, listOf("a", "b")),
                PlaylistBatch("two", "二", PlaylistSortMode.ALPHABETICAL_ASC, listOf("c", "d")),
            ),
            addedAtMs = mapOf("a" to 1L, "b" to 2L, "c" to 3L, "d" to 4L),
        )
        arrangement = movePlaylistBatch(arrangement, 0, 1)
        assertEquals(listOf("two", "one"), arrangement.batches.map { it.id })

        val c2 = track("c", "Ccc")
        val d2 = track("d", "Ddd")
        val tracks = listOf(a, b, c2, d2)
        // Alphabetical order is c(Ccc), d(Ddd); switching to custom freezes that visible order.
        val originalCustom = setPlaylistBatchMode(arrangement, "two", PlaylistSortMode.CUSTOM, tracks)
        // Track c starts at visible index 0 in custom [c,d]; dragging c down swaps with d.
        val moved = movePlaylistTrackInBatchBy(originalCustom, "two", "c", 1, tracks)
        val batch = moved.batches.first { it.id == "two" }
        assertEquals(PlaylistSortMode.CUSTOM, batch.mode)
        assertEquals(listOf("d", "c"), batch.trackKeys)
    }

    @Test fun dragOnSortedBatchConvertsToCustomBeforeMoving() {
        var arrangement = PlaylistArrangement(
            batches = listOf(PlaylistBatch("one", "一", PlaylistSortMode.ALPHABETICAL_ASC, listOf("b", "a", "c"))),
            addedAtMs = mapOf("a" to 1L, "b" to 2L, "c" to 3L),
        )
        arrangement = movePlaylistTrackInBatchBy(arrangement, "one", "a", 1, listOf(b, a, c))
        val batch = arrangement.batches.single()
        assertEquals(PlaylistSortMode.CUSTOM, batch.mode)
        assertEquals(listOf("b", "a", "c"), batch.trackKeys)
    }

    @Test fun resetArrangementRestoresSourceOrderAndKeepsAddedTimes() {
        val existing = PlaylistArrangement(
            batches = listOf(PlaylistBatch("x", "x", PlaylistSortMode.ADDED_DESC, listOf("a", "b"))),
            addedAtMs = mapOf("a" to 5L, "b" to 6L),
        )
        val reset = resetPlaylistArrangement(listOf(b, a), existing, nowMs = 99L)
        assertEquals(listOf("b", "a"), reset.batches.single().trackKeys)
        assertEquals(PlaylistSortMode.CUSTOM, reset.batches.single().mode)
        assertEquals(mapOf("b" to 6L, "a" to 5L), reset.addedAtMs)
    }

    @Test fun arrangementJsonRoundTrip() {
        val arrangement = PlaylistArrangement(
            batches = listOf(
                PlaylistBatch("one", "开头", PlaylistSortMode.ADDED_DESC, listOf("a", "b")),
                PlaylistBatch("two", "结尾", PlaylistSortMode.CUSTOM, listOf("c")),
            ),
            addedAtMs = mapOf("a" to 10L, "b" to 20L, "c" to 30L),
        )
        val raw = encodePlaylistArrangement(arrangement).toString()
        val decoded = decodePlaylistArrangement(raw)
        assertNotNull(decoded)
        assertEquals(arrangement, decoded)
        assertNull(decodePlaylistArrangement("not-json"))
        val fallbackMode = decodePlaylistArrangement(
            """{"batches":[{"id":"x","name":"","mode":"UNKNOWN","trackKeys":["a","a","b"]}]}""",
        )
        assertEquals(PlaylistSortMode.CUSTOM, fallbackMode?.batches?.single()?.mode)
        assertEquals("全部歌曲", fallbackMode?.batches?.single()?.name)
        assertEquals(listOf("a", "b"), fallbackMode?.batches?.single()?.trackKeys)
        assertTrue(decodePlaylistArrangement("{}")?.batches?.isEmpty() == true)
    }
}
