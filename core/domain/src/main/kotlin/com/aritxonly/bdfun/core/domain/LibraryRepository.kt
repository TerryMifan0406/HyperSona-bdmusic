package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.model.library.*
import com.aritxonly.bdfun.core.model.video.VideoItem

data class HistoryDeleteTarget(val kid: Long, val business: String)

interface LibraryRepository {
    suspend fun folders(): Outcome<List<FavoriteFolder>>
    suspend fun videos(folderId: Long, page: Int): Outcome<Pair<List<VideoItem>, Boolean>>
    suspend fun history(max: Long, viewAt: Long, business: String): Outcome<HistoryPage>
    suspend fun enrich(items: List<HistoryItem>): Outcome<List<HistoryItem>>
    suspend fun watchLater(): Outcome<List<HistoryItem>>
    suspend fun removeFavorite(aid: Long, folderId: Long): Outcome<Boolean>
    val favoriteBatchSize: Int get() = 1
    /** 服务端批量删除；返回已确认删除的 aid。 */
    suspend fun removeFavorites(aids: List<Long>, folderId: Long): Outcome<Set<Long>> {
        val removed = mutableSetOf<Long>()
        for (aid in aids) {
            val result = removeFavorite(aid, folderId)
            if (result is Outcome.Success && result.value) removed += aid
        }
        return Outcome.Success(removed)
    }
    suspend fun addFavorite(aid: Long, folderId: Long): Outcome<Boolean>
    suspend fun deleteHistory(aid: Long): Outcome<Boolean>
    suspend fun deleteHistory(aid: Long, business: String): Outcome<Boolean> = deleteHistory(aid)
    val historyBatchSize: Int get() = 1
    val watchLaterBatchSize: Int get() = 1
    suspend fun deleteHistoryBatch(targets: List<HistoryDeleteTarget>): Outcome<Set<HistoryDeleteTarget>> {
        val deleted = mutableSetOf<HistoryDeleteTarget>()
        for (target in targets) {
            val result = deleteHistory(target.kid, target.business)
            if (result is Outcome.Success && result.value) deleted += target
        }
        return Outcome.Success(deleted)
    }
    suspend fun deleteWatchLater(aid: Long): Outcome<Boolean>
    suspend fun deleteWatchLaterBatch(aids: List<Long>): Outcome<Set<Long>> {
        val deleted = mutableSetOf<Long>()
        for (aid in aids) {
            val result = deleteWatchLater(aid)
            if (result is Outcome.Success && result.value) deleted += aid
        }
        return Outcome.Success(deleted)
    }
}
