package com.aritxonly.bdfun.di

import android.content.Context
import com.aritxonly.bdfun.core.domain.VideoStreamRequest
import com.aritxonly.bdfun.core.model.video.PlayInfo
import com.aritxonly.bdfun.core.model.video.VideoDetail
import com.aritxonly.bdfun.infra.bili.BiliBackend
import com.aritxonly.bdfun.infra.playback.PortraitPrefixCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** 仅保留下两条的短期结果。正式播放一次性取走，重试仍走正常请求。 */
internal class PortraitPreloader(
    private val context: Context?, private val api: BiliBackend,
    private val automatic: com.aritxonly.bdfun.core.domain.AutomaticVideoQualitySelector,
) {
    val feed = com.aritxonly.bdfun.infra.bili.BiliPortraitFeedRepository(api)

    fun repository() = com.aritxonly.bdfun.infra.bili.BiliVideoRepository(
        { takeDetail(it) ?: api.view(it) }, api::related, api::pgcVideoDetail,
    )

    suspend fun play(request: VideoStreamRequest) = takePlay(request) ?: api.playInfo(
        request.detail, request.quality, request.cid, request.durationSec, request.codecPreference, request.cdnService,
    )

    suspend fun fallback(request: VideoStreamRequest): String? =
        api.playbackFallback(request.detail, request.cid, request.quality)

    private class Entry(val request: VideoStreamRequest, val info: PlayInfo) {
        val created = System.nanoTime()
        var detailUsed = false
    }

    private val entries = linkedMapOf<String, Entry>()
    private val gate = Mutex()
    private val mutablePreviews = kotlinx.coroutines.flow.MutableStateFlow<Map<String, VideoDetail>>(emptyMap())
    val previews: kotlinx.coroutines.flow.StateFlow<Map<String, VideoDetail>> = mutablePreviews

    @Synchronized
    private fun recent(id: String) = entries[id]?.takeIf { System.nanoTime() - it.created < 60_000_000_000L }

    @Synchronized
    fun takeDetail(id: String): VideoDetail? {
        val entry = recent(id)?.takeUnless { it.detailUsed } ?: return null
        entry.detailUsed = true
        return entry.request.detail
    }

    @Synchronized
    fun takePlay(request: VideoStreamRequest): PlayInfo? {
        val id = request.detail.bvid
        val entry = recent(id) ?: return null
        entries.remove(id)
        val saved = entry.request
        return entry.info.takeIf { saved.cid == request.cid && saved.quality == request.quality &&
            saved.codecPreference == request.codecPreference && saved.cdnService == request.cdnService }
    }

    suspend fun warm(
        id: String, quality: Int, codec: String, cdn: String, bytes: Int, waitForBuffer: suspend () -> Unit,
    ) = gate.withLock {
        if (context == null) return@withLock
        try {
            val entry = recent(id) ?: run {
                val detail = api.view(id)
                currentCoroutineContext().ensureActive()
                mutablePreviews.value = (mutablePreviews.value - id).toList().takeLast(2).toMap() + (id to detail)
                val info = api.playInfo(detail, quality, codecPreference = codec, cdnService = cdn)
                currentCoroutineContext().ensureActive()
                val result = Entry(VideoStreamRequest(detail, quality, codecPreference = codec, cdnService = cdn), info)
                synchronized(this) {
                    entries[id] = result
                    while (entries.size > 2) entries.remove(entries.keys.first())
                }
                result
            }
            warmMedia(entry.info, quality, bytes, waitForBuffer)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // 预取失败时让前台按原有策略加载。
        }
    }

    suspend fun warmMedia(info: PlayInfo, quality: Int, bytes: Int, waitForBuffer: suspend () -> Unit) {
        val app = context ?: return
        try {
            val selected = if (quality == 0) automatic.select(info.qualities) else info.qualities.firstOrNull { it.id == quality }
            val url = selected?.videoUrl
                ?: info.qualities.firstOrNull()?.videoUrl ?: info.fallbackUrl ?: return
            waitForBuffer()
            coroutineScope {
                val audio = info.audioUrl
                if (audio != null) launch { PortraitPrefixCache.warm(app, audio, minOf(bytes / 4, 96 * 1024), BiliBackend.APP_UA) }
                PortraitPrefixCache.warm(app, url, bytes, BiliBackend.APP_UA)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // 预取失败时让前台按原有策略加载。
        }
    }
}
