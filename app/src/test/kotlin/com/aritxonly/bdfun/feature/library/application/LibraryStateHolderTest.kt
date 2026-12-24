package com.aritxonly.bdfun.feature.library.application

import com.aritxonly.bdfun.core.common.*
import com.aritxonly.bdfun.core.domain.LibraryRepository
import com.aritxonly.bdfun.core.domain.HistoryDeleteTarget
import com.aritxonly.bdfun.core.model.library.*
import com.aritxonly.bdfun.core.model.video.VideoItem
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class LibraryStateHolderTest {
    private fun video(id: Long) = VideoItem("BV$id", id, "标题", "", "UP", "", 1, 0, 0, 1, 0)
    private fun history(id: Long, business: String = "") = HistoryItem("BV$id", "标题", "", "UP", 0, 0, 10,
        source = com.aritxonly.bdfun.core.model.library.HistoryItemSource(aid = id, business = business))
    private class Fake : LibraryRepository {
        var videos = emptyList<VideoItem>()
        var history = HistoryPage(emptyList(), 0, 0, "", false)
        var later = emptyList<HistoryItem>()
        var success = true
        var historyBatch = 1
        var laterBatch = 1
        override val historyBatchSize get() = historyBatch
        override val watchLaterBatchSize get() = laterBatch
        val historyBatches = mutableListOf<List<HistoryDeleteTarget>>()
        val laterBatches = mutableListOf<List<Long>>()
        var failBatch = false
        override suspend fun deleteHistoryBatch(targets: List<HistoryDeleteTarget>): Outcome<Set<HistoryDeleteTarget>> {
            historyBatches += targets
            if (historyBatch == 1) return super.deleteHistoryBatch(targets)
            return if (failBatch && historyBatches.size == 2) Outcome.Failure(AppError.Network("offline")) else Outcome.Success(targets.toSet())
        }
        override suspend fun deleteWatchLaterBatch(aids: List<Long>): Outcome<Set<Long>> {
            laterBatches += aids
            if (laterBatch == 1) return super.deleteWatchLaterBatch(aids)
            return if (failBatch && laterBatches.size == 2) Outcome.Failure(AppError.Network("offline")) else Outcome.Success(aids.toSet())
        }
        var batchSize = 1
        override val favoriteBatchSize get() = batchSize
        val batchCalls = mutableListOf<List<Long>>()
        var batchResult: ((List<Long>) -> Outcome<Set<Long>>)? = null
        override suspend fun removeFavorites(aids: List<Long>, folderId: Long): Outcome<Set<Long>> {
            batchCalls += aids
            return batchResult?.invoke(aids) ?: super.removeFavorites(aids, folderId)
        }
        val historyDeletes = mutableListOf<Pair<Long, String>>()
        override suspend fun deleteHistory(aid: Long, business: String): Outcome<Boolean> {
            historyDeletes += aid to business
            return Outcome.Success(success)
        }
        val removed = mutableListOf<Pair<Long, Long>>()
        val added = mutableListOf<Pair<Long, Long>>()
        var requestedCursor: Triple<Long, Long, String>? = null
        var loadingVideo: (suspend (Long) -> Unit)? = null
        var videoPage: ((Int) -> Outcome<Pair<List<VideoItem>, Boolean>>)? = null
        override suspend fun folders() = Outcome.Success(listOf(FavoriteFolder(1, "原夹", 2, ""), FavoriteFolder(2, "目标夹", 2, "")))
        override suspend fun videos(folderId: Long, page: Int): Outcome<Pair<List<VideoItem>, Boolean>> {
            loadingVideo?.invoke(folderId)
            videoPage?.let { return it(page) }
            return Outcome.Success(videos to (page == 1))
        }
        override suspend fun history(max: Long, viewAt: Long, business: String): Outcome<HistoryPage> {
            requestedCursor = Triple(max, viewAt, business); return Outcome.Success(history)
        }
        override suspend fun enrich(items: List<HistoryItem>) = Outcome.Failure(AppError.Network("offline"))
        override suspend fun watchLater() = Outcome.Success(later)
        override suspend fun removeFavorite(aid: Long, folderId: Long): Outcome<Boolean> {
            removed += aid to folderId; return Outcome.Success(success)
        }
        override suspend fun addFavorite(aid: Long, folderId: Long): Outcome<Boolean> {
            added += aid to folderId; return Outcome.Success(success)
        }
        override suspend fun deleteHistory(aid: Long) = Outcome.Success(success)
        override suspend fun deleteWatchLater(aid: Long) = Outcome.Success(success)
    }

    @Test fun favoritePlaylistContinuesPastHundredAndAnEmptyMappedPage() = runBlocking {
        val source = Fake()
        val requested = mutableListOf<Int>()
        source.videoPage = { page ->
            requested += page
            val items = if (page == 6) emptyList() else (0 until 20).map { video((page * 100 + it).toLong()) }
            Outcome.Success(items to (page < 8))
        }
        val holder = LibraryStateHolder(source)
        holder.loadFavorites()
        var result = emptyList<VideoItem>()
        holder.completeFavoritePlaylist(holder.state.value.favorites.revision) { result = it; true }
        assertEquals((1..8).toList(), requested)
        assertEquals(140, result.size)
        assertEquals("BV800", result[120].bvid)
    }

    @Test fun favoritePlaylistRetriesFailedPageWithoutLosingOrder() = runBlocking {
        val source = Fake()
        var attempts = 0
        source.videoPage = { page ->
            if (page == 2 && attempts++ == 0) Outcome.Failure(AppError.Network("offline"))
            else Outcome.Success(listOf(video(page.toLong())) to (page < 3))
        }
        val holder = LibraryStateHolder(source)
        holder.loadFavorites()
        var result = emptyList<VideoItem>()
        holder.completeFavoritePlaylist(holder.state.value.favorites.revision) { result = it; true }
        assertEquals(listOf("BV1", "BV2", "BV3"), result.map { it.bvid })
        assertEquals(2, attempts)
    }

    @Test fun historyAndLaterUseChunksAndRetainFailedBatch() = runBlocking {
        for (mode in 1..2) {
            val source = Fake(); val entries = (1L..25L).map {
                history(it).copy(source = com.aritxonly.bdfun.core.model.library.HistoryItemSource(
                    aid = it, historyKid = it + 1000, business = "pgc"))
            }
            source.history = HistoryPage(entries, 0, 0, "", false); source.later = entries
            source.historyBatch = 20; source.laterBatch = 20; source.failBatch = true
            val holder = LibraryStateHolder(source, deleteWait = {})
            if (mode == 1) holder.loadHistory() else holder.loadWatchLater()
            assertEquals("部分删除失败，请重试", holder.deleteSelected(mode, entries.map { it.bvid }.toSet()))
            val remaining = if (mode == 1) holder.state.value.history.entries else holder.state.value.watchLater
            assertEquals((21L..25L).map { "BV$it" }, remaining.map { it.bvid })
            if (mode == 1) {
                assertEquals(listOf(20, 5), source.historyBatches.map { it.size })
                assertEquals(HistoryDeleteTarget(1001, "pgc"), source.historyBatches.first().first())
            } else assertEquals(listOf(20, 5), source.laterBatches.map { it.size })
            source.failBatch = false
            assertEquals("已删除 5 项", holder.deleteSelected(mode, remaining.map { it.bvid }.toSet()))
        }
    }

    @Test fun multipleSuccessfulChunksPublishOnlyOneRemovalPerTab() = runBlocking {
        for (mode in 0..2) {
            val fake = Fake()
            val ids = 1L..43L
            fake.videos = ids.map(::video)
            fake.later = ids.map(::history)
            fake.history = HistoryPage(fake.later, 0, 0, "", false)
            fake.historyBatch = 20
            fake.laterBatch = 20
            fake.batchSize = 20
            fake.batchResult = { Outcome.Success(it.toSet()) }
            val holder = LibraryStateHolder(fake, deleteWait = {})
            when (mode) {
                0 -> holder.loadFavorites()
                1 -> holder.loadHistory()
                else -> holder.loadWatchLater()
            }
            val keys = ids.map { "BV$it" }.toSet()
            holder.deleteSelected(mode, keys)
            assertEquals(1, holder.state.value.removalSeq)
            assertEquals(keys, holder.state.value.removedKeys)
        }
    }

    @Test fun favoriteChunksKeepFailedBatchForRetry() = runBlocking {
        val source = Fake(); source.videos = (1L..25L).map { video(it) }; source.batchSize = 20
        source.batchResult = { if (it.first() == 1L) Outcome.Success(it.toSet()) else Outcome.Failure(AppError.Network("offline")) }
        val waits = mutableListOf<Long>(); val holder = LibraryStateHolder(source, deleteWait = { waits += it })
        holder.loadFavorites()
        assertEquals("部分删除失败，请重试", holder.deleteSelected(0, source.videos.map { it.bvid }.toSet()))
        assertEquals(listOf(20, 5), source.batchCalls.map { it.size })
        assertEquals(listOf(800L), waits)
        assertEquals((21L..25L).map { "BV$it" }, holder.state.value.favorites.videos.map { it.bvid })
        source.batchResult = { Outcome.Success(it.toSet()) }
        assertEquals("已删除 5 项", holder.deleteSelected(0, holder.state.value.favorites.videos.map { it.bvid }.toSet()))
    }

    @Test fun historyPreservesBusinessAndStopsAfterConsecutiveFailures() = runBlocking {
        val source = Fake(); source.history = HistoryPage((1L..4L).map { history(it, if (it == 1L) "pgc" else "archive") }, 0, 0, "", false)
        val waits = mutableListOf<Long>(); val holder = LibraryStateHolder(source, deleteWait = { waits += it })
        holder.loadHistory(); source.success = false
        holder.deleteSelected(1, (1L..4L).map { "BV$it" }.toSet())
        assertEquals(listOf(1L to "pgc", 2L to "archive", 3L to "archive"), source.historyDeletes)
        assertEquals(listOf(800L, 800L), waits)
        assertEquals(4, holder.state.value.history.entries.size)
    }

    @Test fun failedDeletesStayVisibleAcrossAllThreeTabs() = runBlocking {
        val source = Fake(); source.videos = listOf(video(1)); source.later = listOf(history(1))
        source.history = HistoryPage(source.later, 10, 20, "archive", true)
        val holder = LibraryStateHolder(source)
        holder.loadFavorites(); holder.loadHistory(); holder.loadWatchLater(); source.success = false
        for (tab in 0..2) assertEquals("部分删除失败，请重试", holder.deleteSelected(tab, setOf("BV1")))
        assertEquals(1, holder.state.value.favorites.videos.size)
        assertEquals(1, holder.state.value.history.entries.size)
        assertEquals(1, holder.state.value.watchLater.size)
        assertFalse(holder.state.value.busy)
    }

    @Test fun successfulDeleteRemovesOnlySelectedItem() = runBlocking {
        val source = Fake(); source.videos = listOf(video(1), video(2))
        val holder = LibraryStateHolder(source); holder.loadFavorites()
        assertEquals("已删除 1 项", holder.deleteSelected(0, setOf("BV1")))
        assertEquals(listOf("BV2"), holder.state.value.favorites.videos.map { it.bvid })
        assertEquals(listOf(1L to 1L), source.removed)
    }

    @Test fun failedMoveKeepsSourceAndNeverDeletesAfterFailedAdd() = runBlocking {
        val source = Fake(); source.videos = listOf(video(1))
        val holder = LibraryStateHolder(source); holder.loadFavorites(); source.success = false
        holder.transferSelected(true, FavoriteFolder(2, "目标夹", 0, ""), setOf("BV1"))
        assertTrue(source.removed.isEmpty())
        assertEquals(1, holder.state.value.favorites.videos.size)
    }

    @Test fun moveIntoSameFolderCannotDeleteSource() = runBlocking {
        val source = Fake(); source.videos = listOf(video(1))
        val holder = LibraryStateHolder(source); holder.loadFavorites()
        assertEquals("已在「原夹」中", holder.transferSelected(true, FavoriteFolder(1, "原夹", 1, ""), setOf("BV1")))
        assertTrue(source.added.isEmpty()); assertTrue(source.removed.isEmpty())
        assertEquals(1, holder.state.value.favorites.videos.size)
    }

    @Test fun selectionContinuesPastFilteredOrDuplicateHistoryPages() = runBlocking {
        val source = Fake()
        source.history = HistoryPage(listOf(history(1)), 10, 20, "archive", true)
        val holder = LibraryStateHolder(source)
        holder.loadHistory()
        source.history = HistoryPage(emptyList(), 11, 21, "live", true)
        holder.loadMoreHistory(includeStats = false)
        assertTrue(holder.state.value.history.hasMore)
        source.history = HistoryPage(listOf(history(2)), 12, 22, "archive", false)
        holder.loadMoreHistory(includeStats = false)
        assertEquals(listOf("BV1", "BV2"), holder.state.value.history.entries.map { it.bvid })
    }

    @Test fun historyKeepsAllCursorFieldsAndStopsOnDuplicatePage() = runBlocking {
        val source = Fake(); source.history = HistoryPage(listOf(history(1)), 10, 20, "archive", true)
        val holder = LibraryStateHolder(source); holder.loadHistory(); holder.loadMoreHistory()
        assertEquals(Triple(10L, 20L, "archive"), source.requestedCursor)
        assertFalse(holder.state.value.history.hasMore)
        assertEquals(1, holder.state.value.history.entries.size)
    }

    @Test fun staleFolderResponseCannotReplaceNewSelection() = runBlocking {
        val source = Fake(); source.videos = listOf(video(1))
        val holder = LibraryStateHolder(source); holder.loadFavorites()
        val gate = CompletableDeferred<Unit>()
        source.loadingVideo = { if (it == 1L) gate.await() }
        val old = launch(start = CoroutineStart.UNDISPATCHED) { holder.loadFolder(0) }
        source.videos = listOf(video(2)); holder.loadFolder(1)
        source.videos = listOf(video(1)); gate.complete(Unit); old.join()
        assertEquals(1, holder.state.value.favorites.index)
        assertEquals(listOf("BV2"), holder.state.value.favorites.videos.map { it.bvid })
        assertFalse(holder.state.value.loading[0] == true)
    }

    @Test fun cancellationDoesNotLeavePaginationLocked() = runBlocking {
        val source = Fake(); source.videos = listOf(video(1))
        val holder = LibraryStateHolder(source); holder.loadFavorites()
        source.loadingVideo = { awaitCancellation() }
        val job = launch(start = CoroutineStart.UNDISPATCHED) { holder.loadMoreFolders() }
        job.cancelAndJoin()
        assertFalse(holder.state.value.favorites.loadingMore)
        assertTrue(holder.state.value.favorites.hasMore)
    }
}
