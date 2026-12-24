package com.aritxonly.bdfun.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.model.video.VideoChapter
import kotlin.math.pow
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronForward

internal fun List<VideoChapter>.chapterAt(positionMs: Long): VideoChapter? =
    lastOrNull { positionMs >= it.startMs && positionMs < it.endMs }
        ?: lastOrNull()?.takeIf { positionMs == it.endMs }

@Composable
internal fun ChapterTitleAction(title: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.padding(start = 8.dp).clickable(onClick = onClick).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, modifier = Modifier.weight(1f, fill = false), color = Color.White,
            fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Icon(MiuixIcons.Regular.ChevronForward, contentDescription = "章节", tint = Color.White,
            modifier = Modifier.size(14.dp))
    }
}

private data class ChapterInterval(val start: Float, val end: Float, val chapter: VideoChapter?)

private fun chapterIntervals(chapters: List<VideoChapter>, durationMs: Long): List<ChapterInterval> {
    if (durationMs <= 0L) return emptyList()
    return buildList {
        var edge = 0f
        for (chapter in chapters) {
            val start = (chapter.startMs.toFloat() / durationMs).coerceIn(edge, 1f)
            val end = (chapter.endMs.toFloat() / durationMs).coerceIn(start, 1f)
            if (end <= start) continue
            if (start > edge) add(ChapterInterval(edge, start, null))
            add(ChapterInterval(start, end, chapter))
            edge = end
        }
        if (edge < 1f) add(ChapterInterval(edge, 1f, null))
    }
}

@Composable
internal fun ChapterProgressTrack(
    chapters: List<VideoChapter>, durationMs: Long, position: Float, buffered: Float,
    accent: Color, modifier: Modifier = Modifier,
) {
    val intervals = remember(chapters, durationMs) { chapterIntervals(chapters, durationMs) }
    Canvas(modifier) {
        val corner = CornerRadius(size.height / 2f)
        val halfGap = 1.5.dp.toPx()
        for (interval in intervals) {
            val inset = minOf(halfGap, size.width * (interval.end - interval.start) * 0.22f)
            val left = size.width * interval.start + if (interval.start > 0f) inset else 0f
            val right = size.width * interval.end - if (interval.end < 1f) inset else 0f
            val start = Offset(left, 0f)
            val extent = Size((right - left).coerceAtLeast(0f), size.height)
            drawRoundRect(Color.White.copy(alpha = 0.30f), start, extent, corner)
            clipRect(right = size.width * buffered.coerceIn(0f, 1f)) {
                drawRoundRect(Color.White.copy(alpha = 0.52f), start, extent, corner)
            }
            clipRect(right = size.width * position.coerceIn(0f, 1f)) {
                drawRoundRect(accent, start, extent, corner)
            }
        }
    }
}

@Composable
internal fun ChapterProgressLabels(
    chapters: List<VideoChapter>, durationMs: Long, positionMs: Long, modifier: Modifier = Modifier,
) {
    val intervals = remember(chapters, durationMs) { chapterIntervals(chapters, durationMs) }
    val active = chapters.chapterAt(positionMs)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        intervals.forEach { interval ->
            Text(interval.chapter?.title.orEmpty(), modifier = Modifier.weight(interval.end - interval.start),
                color = Color.White.copy(alpha = if (interval.chapter == active) 1f else 0.65f), fontSize = 10.sp,
                lineHeight = 11.sp, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * 章节条自带的遮罩：顶部只高出文字一点，向下均匀压暗。
 *
 * 只用「透明 → 黑 0.82」两档时，alpha 在 sRGB 里是线性的，但合成也发生在 sRGB，
 * 线性光下的剩余亮度是 (1-a)^2.2，看着会前浅后深。这里按 gamma 反推每档 alpha，
 * 让压暗在观感上也接近直线，而不是只保证参数线性。
 */
private val ChapterProgressShade: Brush = run {
    val endAlpha = 0.82f
    val gamma = 2.2f
    val endRemain = (1f - endAlpha).pow(gamma)
    val steps = 8
    val stops = (0..steps).map { index ->
        val t = index / steps.toFloat()
        val remain = (1f - t * (1f - endRemain)).pow(1f / gamma)
        t to Color.Black.copy(alpha = 1f - remain)
    }
    Brush.verticalGradient(*stops.toTypedArray())
}

@Composable
internal fun AlwaysVisibleChapterProgress(
    chapters: List<VideoChapter>, positionMs: Long, durationMs: Long, modifier: Modifier,
    onSelect: (Long) -> Unit,
) {
    if (durationMs <= 0L) return
    val intervals = remember(chapters, durationMs) { chapterIntervals(chapters, durationMs) }
    Box(modifier.fillMaxWidth().background(ChapterProgressShade)) {
        Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp)) {
            ChapterProgressLabels(chapters, durationMs, positionMs, Modifier.fillMaxWidth())
            // 常显分段进度条固定用白色；播放器底部拖动进度条仍由主题色驱动。
            ChapterProgressTrack(chapters, durationMs, positionMs.toFloat() / durationMs, 0f, Color.White,
                Modifier.fillMaxWidth().height(2.5.dp))
        }
        Row(Modifier.matchParentSize().padding(horizontal = 14.dp)) {
            for ((start, end, chapter) in intervals) {
                val target = Modifier.weight(end - start).fillMaxHeight()
                Box(if (chapter == null) target else target
                    .semantics { contentDescription = "跳转到${chapter.title}" }
                    .clickable(interactionSource = null, indication = null, onClick = { onSelect(chapter.startMs) }))
            }
        }
    }
}
