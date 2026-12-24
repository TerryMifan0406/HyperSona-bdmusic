package com.aritxonly.bdfun.ui

import android.os.Build
import android.os.SystemClock
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.aritxonly.bdfun.core.domain.INTERACTION_LINGER_MS
import com.aritxonly.bdfun.core.domain.playerWindowRefreshRateHz
import com.aritxonly.bdfun.feature.video.presentation.VideoPlaybackPlatform
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * 播放器窗口刷新率：全屏播放 60、全屏操作 120、暂停交还系统；半屏一律不碰。
 *
 * 为什么半屏不锁：详情页下半屏是评论列表，整页压到 60 会让滚动明显变钝；
 * 弹幕自己有 60 帧限帧，不依赖窗口帧率。全屏只有画面和控制条，锁 60 既够看又省电，
 * 拖进度条/划面板时升到 120 保证跟手；松手后再保持一小段，避免刚停手就切换、
 * 动画正好顿在切换那一拍。
 */
@Composable
internal fun BindPlayerWindowRefreshRate(
    playback: VideoPlaybackPlatform,
    ui: VideoPlayerUiStateHolder,
    fullscreen: Boolean,
) {
    val activity = LocalContext.current.findHostActivity() ?: return
    val controller = remember(activity) { PlayerWindowRefreshRateController(activity.window) }
    DisposableEffect(controller) { onDispose(controller::restore) }
    LaunchedEffect(controller, playback, ui, fullscreen) {
        if (!fullscreen) {
            controller.restore()
            return@LaunchedEffect
        }
        var lastTick = ui.interactionTick.intValue
        var until = 0L
        val controls = snapshotFlow { ui.interactionTick.intValue to playerControlsOpen(ui) }
        val playing = playback.state.map { it.playing }.distinctUntilChanged()
        controls.combine(playing) { input, active -> Triple(input.first, input.second, active) }
            .collectLatest { (tick, open, active) ->
                val now = SystemClock.uptimeMillis()
                if (tick != lastTick) {
                    lastTick = tick
                    until = now + INTERACTION_LINGER_MS
                }
                controller.apply(playerWindowRefreshRateHz(active, open || now < until, true))
                if (!open && now < until) {
                    delay(until - now)
                    controller.apply(playerWindowRefreshRateHz(active, false, true))
                }
            }
    }
}

/** 控件、面板、拖动任一可见都算「正在操作」，这时候要 120 的跟手。 */
private fun playerControlsOpen(ui: VideoPlayerUiStateHolder): Boolean =
    ui.controlsVisible.value || ui.speedMenu.value || ui.qualityMenu.value ||
        ui.halfMoreOpen.value || ui.fsInputOpen.value || ui.fsScrubbing.value ||
        ui.fsPanel.value != FullscreenPanel.None

/**
 * 只在值变化时下发，避免重复修改窗口属性触发重新布局。
 * API 35+ 才能动态改帧率；低版本只能给窗口一个首选刷新率，切不切得动由系统决定。
 */
private class PlayerWindowRefreshRateController(private val window: Window) {
    private var applied = Float.NaN

    fun apply(hz: Float) {
        if (hz == applied) return
        applied = hz
        runCatching {
            if (Build.VERSION.SDK_INT >= 35) window.decorView.setRequestedFrameRate(hz)
            window.attributes = window.attributes.apply { preferredRefreshRate = hz }
        }
    }

    fun restore() = apply(0f)
}
