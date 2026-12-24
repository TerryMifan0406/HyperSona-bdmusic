package com.aritxonly.bdfun

import android.content.Intent
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner

internal const val HomePortraitDelay = 2_000L

internal fun homeTabHit(x: Float, width: Float, accessory: Float, count: Int, rtl: Boolean): Boolean {
    val fromStart = if (rtl) width - x else x
    return count > 0 && fromStart >= 0f && fromStart < (width - accessory) / count
}

internal fun stillHoldingHome(start: Offset, current: Offset, slop: Float, fingers: Int) =
    fingers == 1 && (current - start).getDistance() <= slop

/** 在底栏自身手势之前观察，直到长按成立都不消费，保留普通点按和拖动选页。 */
@Composable
internal fun Modifier.homePortraitHold(count: Int, accessory: Dp = 0.dp, enabled: Boolean = true): Modifier {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // 屏蔽竖屏模式时连手势都不挂：长按首页不会有任何反应，也不创建竖屏页。
    if (!enabled || AppGraph.settings.portraitModeDisabled) return this
    return pointerInput(count, accessory, rtl, lifecycle) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (down.isConsumed || !homeTabHit(down.position.x, size.width.toFloat(), accessory.toPx(), count, rtl)) {
                return@awaitEachGesture
            }
            val cancelled = withTimeoutOrNull(HomePortraitDelay) {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.singleOrNull() ?: break
                    if (!change.pressed || change.id != down.id || change.isConsumed ||
                        !stillHoldingHome(down.position, change.position, viewConfiguration.touchSlop, event.changes.size)
                    ) break
                }
                true
            }
            if (cancelled == true || lifecycle.currentState != Lifecycle.State.RESUMED) return@awaitEachGesture
            context.startActivity(Intent(context, PortraitFeedActivity::class.java))
            // 成功后拦截抬手，避免回到首页时再触发一次刷新。
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
        }
    }
}
