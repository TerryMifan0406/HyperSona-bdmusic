package com.aritxonly.bdfun.ui

import android.content.Context
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import com.aritxonly.bdfun.core.application.PlaybackController
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

/** 竖屏沉浸式播放器的长按加速回调；只在视频背景区域生效。 */
class StoryBoostActions(
    val onStart: () -> Unit,
    val onEnd: () -> Unit,
    val boostSwipeEnabled: () -> Boolean,
    val onSwipe: (Float) -> Unit,
)

/** 复用全屏/半屏长按加速的状态写回，竖屏模式只保留画面上的手势，不再隐藏常驻控件。 */
internal class PlayerBoostController(
    private val context: Context,
    private val playback: PlaybackController,
    private val ui: VideoPlayerUiStateHolder,
    private val page: PlayerPageHost,
    private val options: PlayerGestureOptions,
    private val hideControls: Boolean,
) {
    private var boostSpeed by ui.boostSpeed
    private var boosting by ui.boosting
    private var speed by ui.speed
    private var controlsVisible by ui.controlsVisible

    fun start() {
        if (!playback.state.value.playing) return
        boostSpeed = options.boostDefaultSpeed()
        playback.setSpeed(boostSpeed)
        boosting = true
        if (options.hapticsEnabled()) buzzDevice(context)
        if (hideControls) {
            controlsVisible = false
            page.controlsVisible = false
        }
    }

    fun end() {
        playback.setSpeed(speed)
        boosting = false
    }

    fun adjust(fraction: Float) {
        val base = options.boostDefaultSpeed()
        val next = (((base + fraction * 6f) * 10f).roundToInt() / 10f).coerceIn(1f, 5f)
        if (next != boostSpeed) {
            boostSpeed = next
            playback.setSpeed(next)
        }
    }
}

@Composable
internal fun Modifier.portraitStoryGestures(
    onTap: () -> Unit,
    boost: StoryBoostActions?,
): Modifier {
    val latestTap by rememberUpdatedState(onTap)
    val latestBoost by rememberUpdatedState(boost)
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (down.isConsumed) return@awaitEachGesture
            var moved = false
            val completed = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                        moved = true
                        break
                    }
                    if (!change.pressed) {
                        if (!change.isConsumed && !down.isConsumed) {
                            change.consume()
                            latestTap()
                        }
                        break
                    }
                }
                true
            }
            if (completed != null || moved) return@awaitEachGesture
            val actions = latestBoost ?: return@awaitEachGesture
            actions.onStart()
            try {
                val width = size.width.toFloat().coerceAtLeast(1f)
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        change.consume()
                        break
                    }
                    if (actions.boostSwipeEnabled()) actions.onSwipe((change.position.x - down.position.x) / width)
                    change.consume()
                }
            } finally {
                actions.onEnd()
            }
        }
    }
}
