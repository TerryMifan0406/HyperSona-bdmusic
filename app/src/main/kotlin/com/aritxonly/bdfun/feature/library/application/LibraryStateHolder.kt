package com.aritxonly.bdfun.feature.library.application

import com.aritxonly.bdfun.core.common.*
import com.aritxonly.bdfun.core.domain.LibraryRepository
import com.aritxonly.bdfun.core.domain.HistoryDeleteTarget
import com.aritxonly.bdfun.core.model.library.*
import com.aritxonly.bdfun.core.model.video.VideoItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal data class FavoriteUiState(
    val folders: List<FavoriteFolder> = emptyList(), val index: Int = 0,
    val videos: List<VideoItem> = emptyList(), val page: Int = 1,
    val hasMore: Boolean = false, val loadingMore: Boolean = false, val ready: Boolean = false,
    val revision: Int = 0,
)
internal data class HistoryUiState(
    val entries: List<HistoryItem> = emptyList(), val max: Long = 0, val viewAt: Long = 0,
    val business: String = "", val hasMore: Boolean = false, val loadingMore: Boolean = false,
    val revision: Int = 0,
)
internal data class LibraryUiState(
    val favorites: FavoriteUiState = FavoriteUiState(), val history: HistoryUiState = HistoryUiState(),
    val watchLater: List<HistoryItem> = emptyList(), val loading: Map<Int, Boolean> = emptyMap(),
    val errors: Map<Int, String?> = emptyMap(), val busy: Boolean = false,
    /** 手动删除的 key 与序号：只有这些项消失时才播放粒子，换页/刷新不炸。 */
    val removedKeys: Set<String> = emptySet(), val removalSeq: Int = 0,
)

/** 收藏夹切换使用版本号隔离，分页保留接口的原始游标与去重行为。 */
internal class LibraryStateHolder(
    private val repository: LibraryRepository,
    private val currentOwner: () -> Boolean = { true },
    private val deleteWait: suspend (Long) -> Unit = { kotlinx.coroutines.delay(it) },
) {
    private val mutable = MutableStateFlow(LibraryUiState())
    val state = mutable.asStateFlow()
    private var closed = false
    val isActive get() = !closed && currentOwner()
    fun close() {
        if (closed) return
        closed = true
        mutable.update { it.copy(
            busy = false,
            loading = it.loading.mapValues { false },
            favorites = it.favorites.copy(
                loadingMore = false,
            ),
            history = it.history.copy(
                loadingMore = false,
            ),
        ) }
    }
    private suspend fun <T> request(action: suspend () -> Outcome<T>): Outcome<T> {
        if (!isActive) throw CancellationException("媒体库页面已关闭")
        val result = action()
        currentCoroutineContext().ensureActive()
        if (!isActive) throw CancellationException("媒体库页面已关闭")
        return result
    }
    private fun loading(tab: Int, value: Boolean) = mutable.update { if (!isActive) it else it.copy(loading = it.loading + (tab to value)) }
    private fun error(tab: Int, value: String?) = mutable.update { if (!isActive) it else it.copy(errors = it.errors + (tab to value)) }

    suspend fun loadFavorites() {
        if (!isActive || mutable.value.loading[0] == true || mutable.value.busy) return
        loading(0, true); error(0, null)
        try {
            when (val result = request { repository.folders() }) {
                is Outcome.Success -> {
                    mutable.update { it.copy(
                        favorites = it.favorites.copy(
                            folders = result.value,
                            index = 0,
                        ),
                    ) }
                    if (result.value.isEmpty()) error(0, "还没有收藏夹") else loadFolder(0)
                }
                is Outcome.Failure -> error(0, result.error.messageOr("收藏夹加载失败"))
            }
        } finally { loading(0, false) }
    }

    /** 移动/复制/删除只影响收藏夹数量：只换收藏夹列表，不动当前列表与滚动位置。 */
    suspend fun refreshFolderCounts() {
        if (!isActive) return
        when (val result = request { repository.folders() }) {
            is Outcome.Success -> mutable.update { state ->
                val current = state.favorites
                val currentId = current.folders.getOrNull(current.index)?.id
                val index = result.value.indexOfFirst { it.id == currentId }
                    .takeIf { it >= 0 }
                    ?: current.index.coerceIn(0, (result.value.size - 1).coerceAtLeast(0))
                state.copy(favorites = current.copy(folders = result.value, index = index))
            }
            is Outcome.Failure -> Unit
        }
    }

    suspend fun loadFolder(index: Int) {        if (!isActive || mutable.value.busy) return
        val initial = mutable.value.favorites
        val folder = initial.folders.getOrNull(index) ?: return
        val revision = initial.revision + 1
        mutable.update { it.copy(
            favorites = it.favorites.copy(
                index = index,
                revision = revision,
                loadingMore = false,
            ),
        ) }
        loading(0, true); error(0, null)
        try {
            when (val result = request { repository.videos(folder.id, 1) }) {
                is Outcome.Success -> updateFavorite(revision) { it.copy(videos = result.value.first,
                    page = 1, hasMore = result.value.second, ready = true) }
                is Outcome.Failure -> if (mutable.value.favorites.revision == revision) {
                    error(0, result.error.messageOr("收藏夹加载失败"))
                    updateFavorite(revision) { it.copy(videos = emptyList(), page = 1, hasMore = false, ready = true) }
                }
            }
        } finally { if (mutable.value.favorites.revision == revision) loading(0, false) }
    }

    suspend fun loadMoreFolders() {
        val initial = mutable.value.favorites
        if (!isActive || !initial.hasMore || initial.loadingMore || mutable.value.loading[0] == true || mutable.value.busy) return
        val folder = initial.folders.getOrNull(initial.index) ?: return
        error(0, null)
        updateFavorite(initial.revision) { it.copy(loadingMore = true) }
        try {
            when (val result = request { repository.videos(folder.id, initial.page + 1) }) {
                is Outcome.Success -> updateFavorite(initial.revision) { it.copy(
                    videos = (it.videos + result.value.first).distinctBy { video -> video.bvid },
                    page = initial.page + 1, hasMore = result.value.second,
                ) }
                is Outcome.Failure -> if (mutable.value.favorites.revision == initial.revision)
                    error(0, result.error.messageOr("收藏夹加载失败"))
            }
        } finally { updateFavorite(initial.revision) { it.copy(loadingMore = false) } }
    }

    /** 切换收藏夹、账号或关闭页面时丢弃未完成的后台分页。 */
    suspend fun completeFavoritePlaylist(revision: Int, onPage: (List<VideoItem>) -> Boolean) {
        val initial = state.value.favorites
        if (initial.revision != revision) return
        val folder = initial.folders.getOrNull(initial.index) ?: return
        var items = initial.videos
        var page = initial.page
        var more = initial.hasMore
        while (more && page < 1000 && isActive && state.value.favorites.revision == initial.revision) {
            when (val result = favoritePlaylistPage(folder.id, page + 1)) {
                is Outcome.Failure -> return
                is Outcome.Success -> {
                    if (!isActive || state.value.favorites.revision != initial.revision) return
                    val merged = (items + result.value.first).distinctBy { it.bvid }
                    items = merged
                    page++
                    more = result.value.second
                    if (!onPage(items)) return
                }
            }
        }
    }

    private suspend fun favoritePlaylistPage(folderId: Long, page: Int): Outcome<Pair<List<VideoItem>, Boolean>> {
        var result = request { repository.videos(folderId, page) }
        repeat(2) { attempt ->
            if (result !is Outcome.Failure || (result as Outcome.Failure).error !is AppError.Network) return result
            kotlinx.coroutines.delay((attempt + 1) * 500L)
            result = request { repository.videos(folderId, page) }
        }
        return result
    }

    suspend fun loadHistory() {
        if (!isActive || mutable.value.loading[1] == true || mutable.value.busy) return
        val revision = mutable.value.history.revision + 1
        mutable.update { it.copy(history = it.history.copy(revision = revision, loadingMore = false)) }
        loading(1, true); error(1, null)
        try {
            when (val result = request { repository.history(0, 0, "") }) {
                is Outcome.Success -> {
                    val page = result.value
                    val entries = enrich(page.items)
                    updateHistory(revision) { it.copy(entries = entries, max = page.max, viewAt = page.viewAt,
                        business = page.business, hasMore = entries.isNotEmpty() || page.hasMore) }
                }
                is Outcome.Failure -> error(1, result.error.messageOr("历史记录加载失败"))
            }
        } finally { if (mutable.value.history.revision == revision) loading(1, false) }
    }

    suspend fun loadMoreHistory(includeStats: Boolean = true) {
        val initial = mutable.value.history
        if (!isActive || !initial.hasMore || initial.loadingMore || mutable.value.loading[1] == true || mutable.value.busy) return
        error(1, null)
        updateHistory(initial.revision) { it.copy(loadingMore = true) }
        try {
            when (val result = request { repository.history(initial.max, initial.viewAt, initial.business) }) {
                is Outcome.Success -> {
                    val page = result.value
                    // 全选只需要历史条目和删除标识，避免为每条记录额外请求一次详情。
                    val enriched = if (includeStats) enrich(page.items) else page.items
                    updateHistory(initial.revision) {
                        val existing = it.entries.mapTo(HashSet()) { entry -> entry.bvid }
                        val added = enriched.filter { entry -> existing.add(entry.bvid) }
                        it.copy(entries = it.entries + added, max = page.max, viewAt = page.viewAt,
                            business = page.business, hasMore = added.isNotEmpty() ||
                                (page.hasMore && (page.max != initial.max || page.viewAt != initial.viewAt ||
                                    page.business != initial.business)))
                    }
                }
                is Outcome.Failure -> if (mutable.value.history.revision == initial.revision)
                    error(1, result.error.messageOr("历史记录加载失败"))
            }
        } finally { updateHistory(initial.revision) { it.copy(loadingMore = false) } }
    }

    suspend fun loadWatchLater() {
        if (!isActive || mutable.value.loading[2] == true || mutable.value.busy) return
        loading(2, true); error(2, null)
        try {
            when (val result = request { repository.watchLater() }) {
                is Outcome.Success -> mutable.update { it.copy(watchLater = result.value) }
                is Outcome.Failure -> error(2, result.error.messageOr("稍后再看加载失败"))
            }
        } finally { loading(2, false) }
    }

    private suspend fun enrich(items: List<HistoryItem>): List<HistoryItem> = if (items.isEmpty()) items else
        when (val result = request { repository.enrich(items) }) {
            is Outcome.Success -> result.value
            is Outcome.Failure -> items
        }

    private fun updateFavorite(revision: Int, transform: (FavoriteUiState) -> FavoriteUiState) = mutable.update {
        if (isActive && it.favorites.revision == revision) it.copy(
            favorites = transform(it.favorites),
        ) else it
    }
    private fun updateHistory(revision: Int, transform: (HistoryUiState) -> HistoryUiState) = mutable.update {
        if (isActive && it.history.revision == revision) it.copy(history = transform(it.history)) else it
    }

    suspend fun deleteSelected(mode: Int, ids: Set<String>): String? {
        if (!isActive || ids.isEmpty() || mutable.value.busy || mutable.value.loading[mode] == true) return null
        mutable.update { it.copy(busy = true) }
        val successful = mutableSetOf<String>()
        try {
            val snapshot = mutable.value
            val targets = when (mode) {
                0 -> snapshot.favorites.videos.filter { it.bvid in ids }.map { it.bvid to it.aid }
                1 -> snapshot.history.entries.filter { it.bvid in ids }.map { it.bvid to it.aid }
                else -> snapshot.watchLater.filter { it.bvid in ids }.map { it.bvid to it.aid }
            }
            val folder = snapshot.favorites.folders.getOrNull(snapshot.favorites.index)
            if (mode == 0 && folder != null) {
                val valid = targets.filter { it.second > 0 }
                for ((index, chunk) in valid.chunked(repository.favoriteBatchSize.coerceIn(1, 20)).withIndex()) {
                    if (index > 0) deleteWait(800)
                    val result = request { repository.removeFavorites(chunk.map { it.second }, folder.id) }
                    if (result is Outcome.Success) {
                        val removed = chunk.filter { it.second in result.value }.mapTo(mutableSetOf()) { it.first }
                        successful += removed
                        if (removed.isNotEmpty()) remove(mode, removed)
                    }
                }
            } else {
                val historyByBvid = snapshot.history.entries.associateBy { it.bvid }
                val valid = targets.filter { (bvid, aid) ->
                    if (mode == 1) (historyByBvid[bvid]?.historyKid ?: 0) > 0 || aid > 0 else aid > 0
                }
                val batchSize = if (mode == 1) repository.historyBatchSize else repository.watchLaterBatchSize
                var failures = 0
                for ((index, chunk) in valid.chunked(batchSize.coerceIn(1, 20)).withIndex()) {
                    if (index > 0) deleteWait(800)
                    val removed = if (mode == 1) {
                        val keyed = chunk.map { (bvid, aid) ->
                            val history = historyByBvid.getValue(bvid)
                            bvid to HistoryDeleteTarget(history.historyKid.takeIf { it > 0 } ?: aid, history.business)
                        }
                        val result = request { repository.deleteHistoryBatch(keyed.map { it.second }) }
                        if (result is Outcome.Success) keyed.filter { it.second in result.value }.mapTo(mutableSetOf()) { it.first } else emptySet()
                    } else {
                        val result = request { repository.deleteWatchLaterBatch(chunk.map { it.second }) }
                        if (result is Outcome.Success) chunk.filter { it.second in result.value }.mapTo(mutableSetOf()) { it.first } else emptySet()
                    }
                    successful += removed
                    if (removed.isNotEmpty()) remove(mode, removed)
                    if (removed.size == chunk.size) failures = 0 else if (++failures >= 3) break
                }
            }
            return if (successful.size == ids.size) "已删除 ${ids.size} 项" else "部分删除失败，请重试"
        } finally {
            // 每批确认后立即落到数据状态。整次删除结束再向可见列表发送一次动画事件。
            mutable.update { state ->
                if (!isActive || successful.isEmpty()) state.copy(busy = false)
                else state.copy(busy = false, removedKeys = successful.toSet(), removalSeq = state.removalSeq + 1)
            }
        }
    }

    suspend fun transferSelected(moving: Boolean, target: FavoriteFolder, ids: Set<String>): String? {
        if (!isActive || ids.isEmpty() || mutable.value.busy || mutable.value.loading[0] == true) return null
        val snapshot = mutable.value.favorites
        val source = snapshot.folders.getOrNull(snapshot.index) ?: return null
        // 移动到原收藏夹不应把刚添加成功的视频再删除。
        if (moving && target.id == source.id) return "已在「${target.title}」中"
        mutable.update { it.copy(busy = true) }
        var allOk = true
        try {
            for (video in snapshot.videos.filter { it.bvid in ids }) {
                val added = request { repository.addFavorite(video.aid, target.id) }
                if (added !is Outcome.Success || !added.value) { allOk = false; continue }
                if (moving) {
                    val removed = request { repository.removeFavorite(video.aid, source.id) }
                    if (removed is Outcome.Success && removed.value) remove(0, setOf(video.bvid)) else allOk = false                }
            }
            return if (!allOk) "部分操作失败，请重试" else if (moving) "已移动到「${target.title}」" else "已复制到「${target.title}」"
        } finally { mutable.update { it.copy(busy = false) } }
    }

    private fun remove(mode: Int, ids: Set<String>) = mutable.update { state ->
        if (!isActive) return@update state
        when (mode) {
            0 -> state.copy(
                favorites = state.favorites.copy(
                    videos = state.favorites.videos.filterNot { video -> video.bvid in ids },
                ),
            )
            1 -> state.copy(history = state.history.copy(entries = state.history.entries.filterNot { entry -> entry.bvid in ids }))
            else -> state.copy(watchLater = state.watchLater.filterNot { entry -> entry.bvid in ids })
        }
    }
}
