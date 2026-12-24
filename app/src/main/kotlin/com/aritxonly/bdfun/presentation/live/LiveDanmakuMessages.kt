package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.android.purebilibili.danmaku.engine.DANMAKU_LAYER_SCROLL
import com.android.purebilibili.danmaku.engine.DanmakuItem
import com.aritxonly.bdfun.core.model.live.LiveChatKind
import com.aritxonly.bdfun.core.model.live.LiveChatMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

private const val LIVE_DM_BATCH_MS = 100L
@Composable
internal fun LiveDanmakuMessages(engine: com.android.purebilibili.danmaku.engine.DanmakuEngine, messages: List<LiveChatMessage>, playing: Boolean,
    textSizePx: Float, strokeWidthPx: Float, roomEmotes: Map<String, String>, ui: LiveDanmakuUiStateHolder) {
    val context = LocalContext.current
    val settings = LocalSettingsBindings.current
    var lastSeenId by ui::lastSeenId
    val latestMessages by rememberUpdatedState(messages)
    val latestPlaying by rememberUpdatedState(playing)
    val latestTextSizePx by rememberUpdatedState(textSizePx)
    val latestStrokeWidthPx by rememberUpdatedState(strokeWidthPx)
    val latestRoomEmotes by rememberUpdatedState(roomEmotes)
    val tokenStarts by rememberUpdatedState(remember(roomEmotes) { liveEmoteStarts(roomEmotes) })
    val scope = rememberCoroutineScope()
    val emoteLoadBudget = remember { Semaphore(4) }

    LaunchedEffect(engine) {
        // 新消息才唤醒，连续消息按原来的 100ms 窗口合批。
        snapshotFlow { latestMessages }.collect { batch ->
            val cursor = lastSeenId
            val pending = batch.asSequence()
                .filter { it.id > cursor && it.kind == LiveChatKind.DANMAKU }
                .filter { item ->
                    if (item.text.isBlank()) return@filter false
                    if (settings.danmakuBlockScroll) return@filter false
                    if (settings.danmakuKeywordFilter &&
                        settings.danmakuKeywords.any { it.isNotBlank() && item.text.contains(it) }
                    ) {
                        return@filter false
                    }
                    true
                }
                .toList()
            if (pending.isNotEmpty()) {
                lastSeenId = pending.last().id
                if (latestPlaying) {
                    // 直播间表情快照在整批内保持同一引用，正则缓存才能命中。
                    val roomEmotes = latestRoomEmotes
                    pending.forEach { message ->
                        val rgb = message.nameColor?.toInt()?.and(0xFFFFFF) ?: 0xFFFFFF
                        val textColor = 0xFF000000.toInt() or rgb
                        val extraEmote = message.emoteUrl
                            ?.takeIf { it.isNotBlank() }
                            ?.let { message.text to it }
                        if (message.emotes.isNotEmpty() || extraEmote != null || message.text.any { it in tokenStarts }) {
                            scope.launch {
                                emoteLoadBudget.withPermit {
                                    val item = withContext(Dispatchers.IO) {
                                        buildLiveEmoteDanmaku(
                                            context = context,
                                            text = message.text,
                                            textColor = textColor,
                                            textSizePx = latestTextSizePx,
                                            strokeWidthPx = latestStrokeWidthPx,
                                            emotes = roomEmotes,
                                            emoteHeights = message.emoteHeights,
                                            extraEmotes = message.emotes,
                                            extraEmote = extraEmote,
                                        )
                                    }
                                    engine.addImmediate(item ?: plainLiveDanmaku(message.text, textColor))
                                }
                            }
                        } else {
                            engine.addImmediate(plainLiveDanmaku(message.text, textColor))
                        }
                    }
                }
            } else {
                // 列表被截断或重载时，避免旧 id 一直卡住
                val newest = batch.lastOrNull()?.id ?: 0L
                if (newest > lastSeenId) lastSeenId = newest
            }
            delay(LIVE_DM_BATCH_MS)
        }
    }
}

/** 普通文字不进 IO 队列。裸词和 [词] 都能命中，完整匹配仍交给原解析器。 */
internal fun liveEmoteStarts(emotes: Map<String, String>): Set<Char> = buildSet {
    for ((token, url) in emotes) {
        if (token.isNotEmpty() && url.isNotBlank()) add(token.first())
    }
    if (isNotEmpty()) add('[')
}

private fun plainLiveDanmaku(text: String, textColor: Int): DanmakuItem = DanmakuItem().apply {
    this.text = text
    layerType = DANMAKU_LAYER_SCROLL
    this.textColor = textColor
}
