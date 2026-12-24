package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.domain.RecommendationWatchPolicy
import kotlinx.coroutines.*

/** 只学习从首页点开的播放；订阅共享会话，不创建播放器或改变播放行为。 */
fun observeRecommendationPlayback(
    optimizer: RecommendationOptimizer, playback: PlaybackSessionStateHolder,
    scope: CoroutineScope, monotonicTime: () -> Long,
): Job = scope.launch {
    var key: Pair<String, RecommendationTicket>? = null
    var watch = RecommendationWatchPolicy()
    var lastPublished = 0.0
    // 前台与后台播放器都已发布进度，空闲时不再维护进程级定时器。
    var lastPosition = Long.MIN_VALUE
    var wasPlaying = false
    playback.state.collect { state ->
        val video = if (optimizer.state.value.enabled) state.video else null
        val retained = key?.takeIf { it.first == video?.bvid && optimizer.valid(it.second) }
        val next = retained ?: video?.let { optimizer.playbackTicket(it.bvid)?.let { ticket -> it.bvid to ticket } }
        if (next != key) {
            key = next
            watch = RecommendationWatchPolicy()
            lastPublished = 0.0
            lastPosition = Long.MIN_VALUE
            wasPlaying = false
        }
        if (next == null || video == null) return@collect
        val snapshot = state.playback
        val playing = snapshot.playing && snapshot.ready && snapshot.error == null
        // 窗口、缓冲进度和封面变化不应重置观看区间的起始时间。
        if (playing == wasPlaying && (!playing || snapshot.positionMs == lastPosition)) return@collect
        wasPlaying = playing
        lastPosition = snapshot.positionMs
        watch.sample(snapshot.positionMs, monotonicTime(), playing, snapshot.speed)
        val factor = if (state.detached) 0.5 else 1.0
        val satisfaction = watch.satisfaction(snapshot.durationMs) * factor
        if (satisfaction >= lastPublished + 0.05) {
            optimizer.watch(video, next.second, satisfaction)
            lastPublished = satisfaction
        }
    }
}
