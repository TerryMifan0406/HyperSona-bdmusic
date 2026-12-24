package com.aritxonly.bdfun.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.text.TextPaint
import androidx.core.graphics.drawable.toBitmap
import coil.Coil
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.android.purebilibili.danmaku.engine.DANMAKU_LAYER_SCROLL
import com.android.purebilibili.danmaku.engine.DanmakuItem

/** 直播弹幕里的一个片段：普通文字或图片表情。 */
private sealed interface LiveDmSegment {
    data class Text(val value: String) : LiveDmSegment
    data class Emote(val token: String, val url: String) : LiveDmSegment
}

/**
 * 把带表情的直播弹幕画成一张透明 Bitmap，再交给 danmaku-engine 的图片弹幕通道。
 *
 * 引擎本身只接受纯文本或位图；表情弹幕在 BiliPai 里也是先光栅化成 Bitmap，
 * 这样文字和表情能在同一条滚动弹幕里混排，轨道分配和追尾判断不受影响。
 */
internal suspend fun buildLiveEmoteDanmaku(
    context: Context,
    text: String,
    textColor: Int,
    textSizePx: Float,
    strokeWidthPx: Float,
    emotes: Map<String, String>,
    emoteHeights: Map<String, Int> = emptyMap(),
    extraEmotes: Map<String, String> = emptyMap(),
    extraEmote: Pair<String, String>? = null,
): DanmakuItem? {
    if (text.isBlank()) return null
    if (emotes.isEmpty() && extraEmotes.isEmpty() && extraEmote == null) return null
    val segments = splitLiveEmotes(text, emotes, extraEmotes, extraEmote)
    if (segments.none { it is LiveDmSegment.Emote }) return null

    val paint = TextPaint().apply {
        this.textSize = textSizePx
        this.color = textColor
        this.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        this.isAntiAlias = true
    }
    val metrics = paint.fontMetrics
    val textHeight = metrics.descent - metrics.ascent
    val defaultEmoteHeight = textSizePx * 1.3f


    var totalWidth = 0f
    val rendered = segments.map { segment ->
        when (segment) {
            is LiveDmSegment.Text -> {
                val width = paint.measureText(segment.value).coerceAtLeast(1f)
                totalWidth += width
                Rendered(segment.value, null, width, textHeight)
            }

            is LiveDmSegment.Emote -> {
                val requestedHeight = emoteHeights[segment.token]
                    ?.takeIf { it > 0 }
                    ?.let { it * context.resources.displayMetrics.density }
                    ?: defaultEmoteHeight
                val bitmap = loadLiveEmoteBitmap(context, segment.url, requestedHeight.toInt())
                if (bitmap != null && bitmap.height > 0) {
                    val ratio = (bitmap.width.toFloat() / bitmap.height)
                        .coerceIn(0.25f, 4f)
                    val height = requestedHeight.coerceIn(textSizePx * 0.8f, textSizePx * 2f)
                    val width = height * ratio
                    totalWidth += width + 4f
                    Rendered(null, bitmap, width, height)
                } else {
                    val width = paint.measureText(segment.token).coerceAtLeast(1f)
                    totalWidth += width
                    Rendered(segment.token, null, width, textHeight)
                }
            }
        }
    }
    if (totalWidth <= 0f) return null

    return rasterizeLiveEmote(rendered, paint, textHeight, defaultEmoteHeight, totalWidth, strokeWidthPx)
}

private suspend fun loadLiveEmoteBitmap(context: Context, url: String, targetHeightPx: Int): Bitmap? {
    if (url.isBlank()) return null
    val size = targetHeightPx.coerceIn(24, 256)
    val request = ImageRequest.Builder(context)
        .data(url)
        .size(size)
        .allowHardware(false)
        .crossfade(false)
        .build()
    val result = runCatching { Coil.imageLoader(context).execute(request) }.getOrNull()
    val drawable = (result as? SuccessResult)?.drawable ?: return null
    return runCatching {
        if (drawable is BitmapDrawable) drawable.bitmap else drawable.toBitmap()
    }.getOrNull()
}

/**
 * 表情弹幕的正则按「当前直播间表情快照」缓存：每条弹幕都重新排序 + 编译
 * 在刷屏直播间里是实打实的卡顿来源；快照替换（换房间/刷新表情）时自然失效。
 *
 * 消息自带的单条表情（extraEmote）不参与合并 Map，避免每条消息新建一份大 Map
 * 把缓存冲掉；只有真的带额外表情的消息才会重新编译一次。
 */
private class CompiledLiveEmotes(
    val source: Map<String, String>,
    val extraSource: Map<String, String>,
    val extraToken: Pair<String, String>?,
    val urls: Map<String, String>,
    val keys: Set<String>,
    val pattern: Regex,
)
private var compiledLiveEmotes: CompiledLiveEmotes? = null

@Synchronized
private fun liveEmoteMatcher(
    emotes: Map<String, String>,
    extraEmotes: Map<String, String>,
    extraEmote: Pair<String, String>?,
): CompiledLiveEmotes {
    compiledLiveEmotes?.let {
        if (it.source === emotes && it.extraSource === extraEmotes &&
            it.extraToken == extraEmote
        ) return it
    }
    val urls = if (extraEmotes.isEmpty() && extraEmote == null) {
        emotes
    } else {
        buildMap {
            putAll(emotes)
            putAll(extraEmotes)
            extraEmote?.let { put(it.first, it.second) }
        }
    }
    val keys = urls.filter { it.key.isNotEmpty() && it.value.isNotBlank() }.keys
    val pattern = Regex(
        (keys.sortedByDescending { it.length }.map { Regex.escape(it) } + "\\[(.*?)\\]")
            .joinToString("|"),
    )
    return CompiledLiveEmotes(emotes, extraEmotes, extraEmote, urls, keys, pattern)
        .also { compiledLiveEmotes = it }
}

private fun splitLiveEmotes(
    text: String,
    emotes: Map<String, String>,
    extraEmotes: Map<String, String>,
    extraEmote: Pair<String, String>?,
): List<LiveDmSegment> {
    // 整条弹幕就是一个表情时，直接按覆盖优先级取 URL，不创建合并表和正则。
    val exactUrl = extraEmote?.takeIf { it.first == text }?.second ?: extraEmotes[text] ?: emotes[text]
    if (!exactUrl.isNullOrBlank()) return listOf(LiveDmSegment.Emote(text, exactUrl))
    val compiled = liveEmoteMatcher(emotes, extraEmotes, extraEmote)
    val keys = compiled.keys
    val urls = compiled.urls
    if (keys.isEmpty()) return listOf(LiveDmSegment.Text(text))
    if (text in keys) return listOf(LiveDmSegment.Emote(text, urls.getValue(text)))
    val result = mutableListOf<LiveDmSegment>()
    var offset = 0
    compiled.pattern.findAll(text).forEach { match ->
        if (match.range.first > offset) {
            result += LiveDmSegment.Text(text.substring(offset, match.range.first))
        }
        val token = match.value
        val bare = token.removePrefix("[").removeSuffix("]")
        val key = when {
            token in keys -> token
            bare in keys -> bare
            else -> null
        }
        if (key != null) {
            result += LiveDmSegment.Emote(key, urls.getValue(key))
        } else {
            result += LiveDmSegment.Text(token)
        }
        offset = match.range.last + 1
    }
    if (offset < text.length) {
        result += LiveDmSegment.Text(text.substring(offset))
    }
    return result
}

private data class Rendered(
        val text: String?,
        val bitmap: Bitmap?,
        val width: Float,
        val height: Float,
    )


private fun rasterizeLiveEmote(rendered: List<Rendered>, paint: TextPaint, textHeight: Float,
    defaultEmoteHeight: Float, totalWidth: Float, strokeWidthPx: Float): DanmakuItem {
    val width = totalWidth.toInt().coerceIn(1, 2048)
    val height = (maxOf(textHeight, defaultEmoteHeight) * 1.25f)
        .toInt()
        .coerceIn(1, 256)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val baseline = (height - paint.fontMetrics.descent - paint.fontMetrics.ascent) / 2f
    var x = 0f
    rendered.forEach { part ->
        if (part.bitmap != null) {
            val top = (height - part.height) / 2f
            canvas.drawBitmap(
                part.bitmap,
                null,
                RectF(x, top, x + part.width, top + part.height),
                null,
            )
            x += part.width + 4f
        } else {
            val textColor = paint.color
            if (strokeWidthPx > 0f) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = strokeWidthPx
                paint.color = 0xE6000000.toInt()
                canvas.drawText(part.text.orEmpty(), x, baseline, paint)
                paint.style = Paint.Style.FILL
                paint.color = textColor
            }
            canvas.drawText(part.text.orEmpty(), x, baseline, paint)
            x += part.width
        }
    }

    return DanmakuItem().apply {
        layerType = DANMAKU_LAYER_SCROLL
        this.bitmap = bitmap
        bitmapWidth = width.toFloat()
        bitmapHeight = height.toFloat()
        isSelf = false
    }
}
