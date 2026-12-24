package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay
import kotlin.math.abs


internal const val SYNC_INTERVAL_MS = 200L
internal const val SEEK_THRESHOLD_MS = 700L
@Composable
internal fun BindDanmakuEngineClock(engine: com.android.purebilibili.danmaku.engine.DanmakuEngine,
    playing: Boolean, positionMs: () -> Long) {
    // 播放器进度是唯一的时钟来源：每 200ms 对齐一次，拖动进度条时做大跳转。
    // 这样长按倍速、蓝牙延迟、暂停恢复都不用再单独处理。
    val readPosition by rememberUpdatedState(positionMs)
    LaunchedEffect(engine, playing) {
        var last = readPosition()
        if (!playing) {
            // 暂停时只观察进度跳转，恢复时由 engine.start 重新同步。
            snapshotFlow { readPosition() }.collect { current ->
                if (abs(current - last) > SEEK_THRESHOLD_MS) {
                    engine.seekTo(current.coerceAtLeast(0L))
                    last = current
                }
            }
            return@LaunchedEffect
        }
        while (true) {
            delay(SYNC_INTERVAL_MS)
            val current = readPosition()
            if (abs(current - last) > SEEK_THRESHOLD_MS) {
                engine.seekTo(current.coerceAtLeast(0L))
            } else {
                engine.synchronizeTo(current.coerceAtLeast(0L))
            }
            last = current
        }
    }
}
