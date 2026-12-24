package com.aritxonly.bdfun

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.aritxonly.bdfun.core.application.SessionIdentity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/** 每个会话持有独立基线；轮询不推进基线，进入动态时才重新建立。 */
@Composable
internal fun rememberDynamicBadge(identity: SessionIdentity, selected: Boolean): Int {
    val context = LocalContext.current
    val store = remember(context) { MainDynamicBadgeSource(context) }
    val mid = identity.mid
    var count by remember(identity) { mutableIntStateOf(0) }
    var baseline by remember(identity) { mutableStateOf(mid?.let(store::read)) }
    var lastBaseline by remember(identity) { androidx.compose.runtime.mutableLongStateOf(-60_000L) }
    val lifecycle = LocalLifecycleOwner.current
    LaunchedEffect(identity, selected, lifecycle) {
        if (mid == null) return@LaunchedEffect
        lifecycle.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            if (selected) {
                count = 0
                baseline = ""
                store.write(mid, "")
                try {
                    val next = store.baseline()
                    if (next.isNotBlank()) {
                        baseline = next
                        store.write(mid, next)
                        lastBaseline = android.os.SystemClock.elapsedRealtime()
                    }
                } catch (e: CancellationException) { throw e } catch (_: Exception) { }
            } else {
                // 刚确认过已读基线时无需在离开动态的过渡帧再次访问网络。
                val elapsed = android.os.SystemClock.elapsedRealtime() - lastBaseline
                if (elapsed < 60_000L) delay(60_000L - elapsed)
                while (true) {
                    try {
                        val value = when (val current = baseline) {
                            null -> try { store.redCount() }
                                catch (e: CancellationException) { throw e }
                                catch (_: Exception) {
                                    val next = store.baseline()
                                    if (next.isNotBlank()) { baseline = next; store.write(mid, next) }
                                    0
                                }
                            "" -> {
                                val next = store.baseline()
                                if (next.isNotBlank()) { baseline = next; store.write(mid, next) }
                                0
                            }
                            else -> store.updateCount(current)
                        }
                        // 请求短暂失败或返回 0 时保留已有角标，进入动态时再清空。
                        if (value > 0) count = value
                    } catch (e: CancellationException) { throw e } catch (_: Exception) { }
                    delay(60_000)
                }
            }
        }
    }
    return if (selected) 0 else count
}
