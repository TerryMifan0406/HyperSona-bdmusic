package com.aritxonly.bdfun.feature.video.application

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.PortraitFeedRepository
import com.aritxonly.bdfun.core.model.video.VideoItem
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class PortraitFeedStateHolder(private val repository: PortraitFeedRepository) {
    private val mutable = MutableStateFlow<List<VideoItem>>(emptyList())
    val items = mutable.asStateFlow()
    private var cursor = 0L
    private val appendMutex = kotlinx.coroutines.sync.Mutex()

    // Story 的 idx 与首页刷新页码互不相通。切换来源时分别保存进度。
    private var fallbackPage = 1
    private var storyPage = 1
    private var seedAid = 0L
    private var sessionId = java.util.UUID.randomUUID().toString()

    suspend fun append(): Boolean = appendMutex.withLock {
        val seen = mutable.value.mapTo(hashSetOf()) { it.bvid }
        fun addNew(items: List<VideoItem>): Boolean {
            val fresh = items.filter { seen.add(it.bvid) }
            if (fresh.isEmpty()) return false
            mutable.value = mutable.value + fresh
            return true
        }

        for (attempt in 1..2) {
            val batch = (repository.loadPage(cursor, storyPage, sessionId, seedAid) as? Outcome.Success)?.value ?: break
            storyPage++
            val previous = cursor
            cursor = batch.cursor
            if (addNew(batch.items)) return@withLock true
            if (previous == cursor) break
        }
        // 即使 Story 返回成功，整批重复或被过滤也需要换源。
        repeat(2) {
            val result = repository.fallback(fallbackPage) as? Outcome.Success ?: return@withLock false
            fallbackPage++
            if (addNew(result.value)) return@withLock true
        }
        false
    }

    fun start(video: VideoItem) {
        mutable.value = listOf(video)
        cursor = 0
        fallbackPage = 1
        storyPage = 1
        seedAid = video.aid
        sessionId = java.util.UUID.randomUUID().toString()
    }
}
