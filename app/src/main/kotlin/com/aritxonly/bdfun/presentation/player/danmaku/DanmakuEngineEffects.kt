package com.aritxonly.bdfun.ui

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.android.purebilibili.danmaku.engine.DanmakuMaskFrame
import com.android.purebilibili.danmaku.engine.DanmakuRenderConfig
import com.android.purebilibili.danmaku.engine.DanmakuRenderView
import com.android.purebilibili.danmaku.engine.DanmakuWindow
import com.aritxonly.bdfun.BuildConfig
import com.aritxonly.bdfun.core.model.video.DanmakuItem as BiliDanmakuItem
import com.aritxonly.bdfun.data.LogCollector
import kotlinx.coroutines.delay
import java.util.Locale


@Composable
internal fun BindDanmakuEngineEffects(renderView: DanmakuRenderView, window: DanmakuWindow,
    masks: List<DanmakuMaskFrame>, config: DanmakuRenderConfig, playing: Boolean, positionMs: () -> Long,
    lowRefresh: Boolean, reservedTopPx: Float, selfItems: List<BiliDanmakuItem> = emptyList(),
    danmakuCid: Long = 0L,
) {
    val engine = renderView.engine
    // 自己发过的弹幕只补一次：window 每次发送都会变，若每次把 selfItems 全量 addImmediate，
    // 之前发过的条目就会被反复补进屏幕（issue #151：发 12、34 后屏幕上出现两个 12）。
    val addedSelfItems = remember(engine) { HashSet<String>() }
    // 记录窗口当前属于哪一集：换集时要连屏上条目一起换掉，不能只 replaceWindow。
    var lastCid by remember(engine) { mutableLongStateOf(0L) }
    // 降低弹幕刷新率：默认开启（60 帧），关闭后交给屏幕刷新率。
    LaunchedEffect(lowRefresh) {
        renderView.setMaxFrameRate(if (lowRefresh) 60 else 0)
    }
    if (BuildConfig.DEBUG) BindDanmakuFrameRateLog(renderView, playing)

    // 顶部让位只影响后续新弹幕，不触发重新排版，也不移动屏上已有弹幕。
    LaunchedEffect(reservedTopPx) {
        engine.setReservedTop(reservedTopPx)
    }

    LaunchedEffect(config) {
        engine.updateConfig(config)
    }

    LaunchedEffect(window, selfItems, danmakuCid) {
        // 换集先清引擎再换窗口：清在 replaceWindow 之后会把新一集的条目一起抹掉。
        if (danmakuCid != lastCid) {
            if (lastCid != 0L) engine.clear()
            addedSelfItems.clear()
            lastCid = danmakuCid
        }
        val now = positionMs().coerceAtLeast(0L)
        engine.replaceWindow(window, now)
        if (playing) engine.start(now) else engine.pause()
        // replaceWindow 会按当前进度丢弃“已经发生”的条目，自己刚发的弹幕正好在其中；
        // 这里只把本次新增的即时条目补回去，保证发送后立刻能看到并带圆角底。
        selfItems.forEach { item ->
            if (addedSelfItems.add(item.selfKey())) engine.addImmediate(engineDanmakuItem(item))
        }
    }

    LaunchedEffect(masks) {
        engine.replaceMaskFrames(masks, positionMs().coerceAtLeast(0L))
    }

    LaunchedEffect(playing) {
        if (playing) {
            engine.start(positionMs().coerceAtLeast(0L))
        } else {
            engine.pause()
        }
    }

    BindDanmakuEngineClock(engine, playing, positionMs)
}

/**
 * 调试探针：每 5 秒记录一次弹幕实际绘制帧率和窗口刷新率。
 * 限帧改的是调度节奏，只有真正 draw 的次数才能证明「稳定 60」，所以拿帧计数算，
 * 而不是拿请求次数算；只在 debug 包生效，release 不产生任何开销。
 */
@Composable
private fun BindDanmakuFrameRateLog(renderView: DanmakuRenderView, playing: Boolean) {
    if (!playing) return
    LaunchedEffect(renderView) {
        var lastFrames = renderView.renderedFrameCount
        var lastAt = SystemClock.elapsedRealtime()
        while (true) {
            delay(5_000L)
            val now = SystemClock.elapsedRealtime()
            val frames = renderView.renderedFrameCount - lastFrames
            val elapsed = (now - lastAt).coerceAtLeast(1L)
            val fps = frames * 1_000.0 / elapsed
            val hz = renderView.display?.refreshRate ?: 0f
            LogCollector.record(
                "DM_FPS",
                String.format(Locale.US, "fps=%.1f frames=%d hz=%.1f", fps, frames, hz),
            )
            lastFrames += frames
            lastAt = now
        }
    }
}

/** 服务端返回的自发弹幕 id 稳定；没有 id 的本地条目退回 时间+模式+文本。 */
private fun BiliDanmakuItem.selfKey(): String =
    if (id > 0L) "id:$id" else "t:$timeMs:$mode:$text"
