package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.feature.video.application.PlaybackTrackingStateHolder
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first

@Composable
fun BindPlayerProgressTracking(
    playback: PlaybackController,
    bvid: String,
    ui: VideoPlayerUiStateHolder,
    trackingController: PlaybackTrackingStateHolder, page: PlayerPageHost,
    progress: com.aritxonly.bdfun.core.domain.PlaybackProgressRepository, resumePlayback: () -> Boolean,
    epId: Long = 0L, seasonId: Long = 0L,
) {
    val state = playback.state.collectAsState()
    val playing by remember(playback) { derivedStateOf { state.value.playing } }
    val ready by remember(playback) { derivedStateOf { state.value.ready } }
    var lastProgressSaveAt by ui.lastProgressSaveAt
    val mediaSession by ui.mediaSession
    val historyScope = rememberCoroutineScope()
    // 详情可能晚于首次 effect 到达；每轮上报读最新归属，不能捕获首帧的 0。
    val currentEpId by androidx.compose.runtime.rememberUpdatedState(epId)
    val currentSeasonId by androidx.compose.runtime.rememberUpdatedState(seasonId)
    LaunchedEffect(playback, playing, ready, bvid, mediaSession) {
        while (ready && playback.state.value.ready) {
            val tick = playback.refresh()
            val positionMs = tick.positionMs
            val durationMs = tick.durationMs
            page.danmakuProgressMs = positionMs
            if (!tick.playing) ui.frameMs.longValue = positionMs
            // 常显进度条：每秒采一次，画的时候才读，播放器本体不跟着重组。
            ui.progressPositionMs.longValue = positionMs
            ui.progressDurationMs.longValue = durationMs
            // 上报官方历史记录：首次 3 秒后，之后每 15 秒一次；播放结束时补一次
            val now = System.currentTimeMillis()
            if (resumePlayback() && now - lastProgressSaveAt >= 10_000L) {
                lastProgressSaveAt = now
                ui.preparedMediaKey.value?.split(":")?.let { key ->
                    progress.save(key[0], key.getOrNull(1)?.toLongOrNull() ?: 0L, positionMs, durationMs)
                }
            }
            // 历史记录上报的节流与 busy 由状态容器处理。
            historyScope.launch {
                trackingController.reportIfDue(
                    page.aid, page.cid, tick, now, bvid, currentEpId, currentSeasonId,
                )
            }
            mediaSession?.onPlayerState(tick)
            // 进度与通知每秒一次即可：播放/暂停/缓冲这些离散状态由播放器回调即时发布。
            if (playing || tick.playWhenReady && !tick.ended) {
                delay(1_000L)
            } else {
                // 暂停后 seek、时长更新和恢复播放均由播放器主动发布。
                playback.state.first {
                    it.positionMs != positionMs || it.durationMs != durationMs ||
                        it.playing != tick.playing || it.playWhenReady != tick.playWhenReady ||
                        it.ended != tick.ended || !it.ready
                }
            }
        }
    }

}
