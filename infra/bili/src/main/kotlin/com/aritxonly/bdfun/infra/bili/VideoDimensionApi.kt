package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.model.feed.FeedItem
import com.aritxonly.bdfun.core.model.library.HistoryItem
import com.aritxonly.bdfun.core.model.video.VideoDimension
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.infra.bili.mapper.readVideoDimension
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withPermit
import org.json.JSONObject

/**
 * 轻量接口 `/x/player/pagelist` 只返回分P列表与 `dimension`，
 * 比等详情/播放源回包快，列表加载后可先批量预取，进详情页首帧就能判断横竖屏。
 * 与 BiliPai 的 `isVerticalVideo` / `prefetchVerticalFlags` 思路一致。
 */
internal fun mapPageListDimension(root: JSONObject): VideoDimension? {
    if (root.optInt("code", 0) != 0) return null
    val first = root.optJSONArray("data")?.optJSONObject(0) ?: return null
    val dto = readVideoDimension(first.optJSONObject("dimension"))
    if (dto.width <= 0 || dto.height <= 0) return null
    return VideoDimension(dto.width, dto.height)
}

internal suspend fun BiliApiContext.fetchVideoDimension(bvid: String): VideoDimension? {
    val key = bvid.trim()
    if (!key.startsWith("BV")) return null
    cachedVideoDimension(key)?.let { return it }
    return try {
        val dimension = videoDimensionLimiter.withPermit {
            mapPageListDimension(rawRequest("/x/player/pagelist", mapOf("bvid" to key)))
        }
        if (dimension != null) putVideoDimension(key, dimension) else markVideoDimensionFailed(key)
        dimension
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (_: Exception) {
        markVideoDimensionFailed(key)
        null
    }
}

private fun BiliApiContext.markVideoDimensionFailed(bvid: String) {
    synchronized(videoDimensionCache) {
        videoDimensionFailedAt[bvid.trim()] = System.currentTimeMillis()
    }
}

private fun BiliApiContext.isVideoDimensionCoolingDown(bvid: String): Boolean {
    synchronized(videoDimensionCache) {
        val failedAt = videoDimensionFailedAt[bvid] ?: return false
        if (System.currentTimeMillis() - failedAt < VERTICAL_PREFETCH_FAILURE_COOLDOWN_MS) return true
        videoDimensionFailedAt.remove(bvid)
        return false
    }
}

internal fun BiliApiContext.prefetchVideoDimensions(items: Iterable<VideoItem>) {
    prefetchVideoDimensionsByBvids(
        items.asSequence()
            .filter { it.videoWidth <= 0 || it.videoHeight <= 0 }
            .map { it.bvid }
            .toList(),
    )
}

internal fun BiliApiContext.prefetchHistoryDimensions(items: Iterable<HistoryItem>) =
    prefetchVideoDimensionsByBvids(items.map { it.bvid })

internal fun BiliApiContext.prefetchFeedDimensions(items: Iterable<FeedItem>) =
    prefetchVideoDimensionsByBvids(items.mapNotNull { it.video?.bvid })

internal fun BiliApiContext.prefetchVideoDimensionsByBvids(bvids: Iterable<String>) {
    val targets = bvids.asSequence()
        .map { it.trim() }
        .filter { it.startsWith("BV") }
        .filter { cachedVideoDimension(it) == null }
        .filter { !isVideoDimensionCoolingDown(it) }
        .distinct()
        .take(VERTICAL_PREFETCH_LIMIT)
        .toList()
    if (targets.isEmpty()) return
    val queued = synchronized(videoDimensionCache) {
        targets.filter { videoDimensionPending.add(it) }
    }
    if (queued.isEmpty()) return
    backgroundScope.launch {
        queued.chunked(VERTICAL_PREFETCH_CONCURRENCY).forEach { chunk ->
            chunk.map { bvid ->
                async {
                    try {
                        fetchVideoDimension(bvid)
                    } finally {
                        synchronized(videoDimensionCache) { videoDimensionPending.remove(bvid) }
                    }
                }
            }.awaitAll()
        }
    }
}

internal const val VERTICAL_PREFETCH_LIMIT = 60
internal const val VERTICAL_PREFETCH_CONCURRENCY = 5
internal const val VERTICAL_PREFETCH_FAILURE_COOLDOWN_MS = 5 * 60 * 1000L
