package com.musicfusion.ui.teak

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musicfusion.ui.components.MfIconKind
import com.musicfusion.ui.lyrics.Lyrics
import com.musicfusion.ui.lyrics.LyricsLine
import com.musicfusion.ui.lyrics.LyricsTimeline
import com.musicfusion.ui.lyrics.LyricsWord
import com.musicfusion.ui.model.PlayerUiState
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

enum class Md3LyricPosition {
    Left,
    Center,
    Right,
}

enum class Md3LyricAuxMode {
    Translation,
    Roma,
}

/**
 * Typography and motion parameters shared by the Apple Music lyric renderer
 * and the Compose fallback used on desktop.
 */
data class Md3LyricStyle(
    val fontSizeSp: Float = 26f,
    val lineSpacing: Float = 1.4f,
    val fontWeight: Int = 700,
    val inactiveScale: Float = 25f / 30f,
    val alignPosition: Float = 0.36f,
    val liftHeightDp: Float = 1.2f,
    val glowEnabled: Boolean = false,
    val glowIntensity: Float = 1f,
    val glowThresholdMs: Long = 900L,
    val blurEnabled: Boolean = true,
    val blurIntensity: Float = 1f,
    val showAuxLine: Boolean = true,
    val auxMode: Md3LyricAuxMode = Md3LyricAuxMode.Translation,
    val position: Md3LyricPosition = Md3LyricPosition.Left,
    val playedOpacity: Float = 1f,
    val unplayedOpacity: Float = 0.4f,
    /** Apple Music-style focus: non-current lines stay softly visible behind the highlighted line. */
    val inactiveOpacity: Float = 0.86f,
    /** Content-side inset; host pages with their own horizontal padding can pass 0. */
    val horizontalPaddingDp: Float = 16f,
    val dynamicColor: Boolean = false,
) {
    companion object {
        val Default = Md3LyricStyle()
    }
}

private sealed interface LyricDisplayRow {
    data class Line(val lineIndex: Int) : LyricDisplayRow

    data class Interlude(
        val startMs: Long,
        val endMs: Long,
        val afterLineIndex: Int,
    ) : LyricDisplayRow
}

private const val INTERLUDE_THRESHOLD_MS = 4_000L
private const val INTERLUDE_EARLY_END_MS = 250L

@Composable
fun TeakMd3LyricsView(
    lyrics: Lyrics,
    state: PlayerUiState,
    onSeek: (Long) -> Unit,
    style: Md3LyricStyle = Md3LyricStyle.Default,
    modifier: Modifier = Modifier,
) {
    val timeline = remember(lyrics) { LyricsTimeline(lyrics) }
    val displayRows = remember(lyrics) { buildDisplayRows(lyrics) }
    val smoothPosition = rememberSmoothPlaybackPosition(state.positionMs, state.isPlaying)
    val activeRowIndex by remember(lyrics, displayRows) {
        derivedStateOf {
            val position = smoothPosition.longValue
            val activeInterlude = displayRows.indexOfFirst { row ->
                row is LyricDisplayRow.Interlude &&
                    position >= row.startMs &&
                    position < row.endMs + INTERLUDE_EARLY_END_MS
            }
            if (activeInterlude >= 0) {
                activeInterlude
            } else {
                val line = timeline.currentLineIndex(position)
                displayRows.indexOfFirst { it is LyricDisplayRow.Line && it.lineIndex == line }
                    .coerceAtLeast(0)
            }
        }
    }
    val activeLineIndex by remember(displayRows) {
        derivedStateOf {
            when (val row = displayRows.getOrNull(activeRowIndex)) {
                is LyricDisplayRow.Line -> row.lineIndex
                is LyricDisplayRow.Interlude, null -> -1
            }
        }
    }
    val listState = rememberLazyListState()
    val scrollMotion = remember(lyrics, displayRows) { LyricScrollMotionState() }
    val scrollController = remember(lyrics, displayRows) { LyricScrollController() }
    val colors = LocalTeakColors.current
    val density = LocalDensity.current
    val baseLineHeightSp = baseLineHeightSp(style)
    val baseLineHeightPx = with(density) { baseLineHeightSp.sp.toPx() }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val viewportHeightPx = constraints.maxHeight.toFloat()
        val anchorY = viewportHeightPx * style.alignPosition.coerceIn(0.05f, 0.65f)
        val topPaddingPx = (anchorY - baseLineHeightPx / 2f).coerceAtLeast(0f)
        val topPadding = with(density) { topPaddingPx.toDp() }
        val bottomPadding = with(density) {
            (viewportHeightPx - anchorY).coerceAtLeast(0f).toDp()
        }

        LaunchedEffect(
            activeRowIndex,
            displayRows,
            viewportHeightPx,
            style.alignPosition,
            style.fontSizeSp,
            style.lineSpacing,
        ) {
            if (displayRows.isEmpty()) return@LaunchedEffect
            val target = activeRowIndex.coerceIn(0, displayRows.lastIndex)
            val intervalMs = (displayRows.getOrNull(target) as? LyricDisplayRow.Line)
                ?.lineIndex
                ?.takeIf { it > 0 }
                ?.let { lineIndex ->
                    val currentLine = lyrics.lines.getOrNull(lineIndex)
                    val previousLine = lyrics.lines.getOrNull(lineIndex - 1)
                    if (currentLine != null && previousLine != null) {
                        currentLine.startMs - previousLine.startMs
                    } else {
                        null
                    }
                }
            followLyricScroll(
                motionState = scrollMotion,
                controller = scrollController,
                listState = listState,
                rowCount = displayRows.size,
                target = target,
                intervalMs = intervalMs,
                endOfSong = target == displayRows.lastIndex,
                topPaddingPx = topPaddingPx,
                anchorY = anchorY,
                viewportHeightPx = viewportHeightPx,
            )
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = topPadding, bottom = bottomPadding),
        ) {
            displayRows.forEachIndexed { rowIndex, row ->
                item(key = rowKey(row)) {
                    val rowMotion = remember(scrollMotion, rowIndex) { scrollMotion.motion(rowIndex) }
                    when (row) {
                        is LyricDisplayRow.Line -> {
                            val line = lyrics.lines.getOrNull(row.lineIndex)
                                ?: return@item
                            val active = row.lineIndex == activeLineIndex
                            Md3LyricLineItem(
                                line = line,
                                lineIndex = row.lineIndex,
                                active = active,
                                isAbove = row.lineIndex < activeLineIndex,
                                distance = activeRowIndexDistance(
                                    rowIndex = rowIndex,
                                    activeRow = activeRowIndex,
                                ),
                                positionState = smoothPosition,
                                style = style,
                                motion = rowMotion,
                                onSeek = { startMs ->
                                    scrollController.markSeek()
                                    onSeek(startMs)
                                },
                            )
                        }

                        is LyricDisplayRow.Interlude -> {
                            Md3InterludeDots(
                                interlude = row,
                                positionState = smoothPosition,
                                style = style,
                                active = rowIndex == activeRowIndex,
                                motion = rowMotion,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Md3LyricLineItem(
    line: LyricsLine,
    lineIndex: Int,
    active: Boolean,
    isAbove: Boolean,
    distance: Int,
    positionState: State<Long>,
    style: Md3LyricStyle,
    motion: LyricRowSpringMotion,
    onSeek: (Long) -> Unit,
) {
    val colors = LocalTeakColors.current
    val density = LocalDensity.current
    val inactiveScale = style.inactiveScale.coerceIn(0.55f, 1f)
    // 只在绘制阶段读取动画值，避免当前行切换时整行重组。
    val scaleState = animateFloatAsState(
        targetValue = if (active) 1f else inactiveScale,
        animationSpec = spring(
            dampingRatio = 0.86f,
            stiffness = 520f,
        ),
        label = "md3_lyric_scale_$lineIndex",
    )
    // Reference animation blurs every non-current row with the same soft 2pt radius.
    val blurRadius = if (style.blurEnabled && !active) {
        (2f * style.blurIntensity.coerceIn(0f, 2f)).dp
    } else {
        0.dp
    }
    val lyricOrigin = when (style.position) {
        Md3LyricPosition.Left -> TransformOrigin(0f, 0.5f)
        Md3LyricPosition.Center -> TransformOrigin(0.5f, 0.5f)
        Md3LyricPosition.Right -> TransformOrigin(1f, 0.5f)
    }
    val textAlign = when (style.position) {
        Md3LyricPosition.Left -> TextAlign.Start
        Md3LyricPosition.Center -> TextAlign.Center
        Md3LyricPosition.Right -> TextAlign.End
    }
    val mainStyle = baseMainTextStyle(style, textAlign)
    val activeColor = if (style.dynamicColor) {
        mixLyricColor(colors.onBackground, colors.primary, 0.16f)
    } else {
        colors.onBackground
    }
    val inactiveAlpha = style.inactiveOpacity.coerceIn(0f, 1f)
    val horizontalPadding = style.horizontalPaddingDp.coerceAtLeast(0f).dp
    val auxText = when (style.auxMode) {
        Md3LyricAuxMode.Translation -> line.translation ?: line.romanization
        Md3LyricAuxMode.Roma -> line.romanization ?: line.translation
    }?.takeIf { it.isNotBlank() }
    val auxFontSize = (style.fontSizeSp * 0.7f).coerceAtLeast(12f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                val scale = scaleState.value
                scaleX = scale
                scaleY = scale
                translationY = motion.translationY.floatValue
                this.transformOrigin = lyricOrigin
            }
            .blur(blurRadius)
            .clickable { if (line.startMs >= 0L) onSeek(line.startMs) }
            .padding(horizontal = horizontalPadding, vertical = 2.dp),
    ) {
        if (active) {
            ActiveLyricText(
                line = line,
                positionState = positionState,
                style = style,
                textStyle = mainStyle,
                activeColor = activeColor,
            )
        } else {
            Text(
                text = line.text.ifBlank { " " },
                color = colors.onBackground.copy(alpha = inactiveAlpha),
                style = mainStyle,
                textAlign = textAlign,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        AnimatedVisibility(
            visible = active && style.showAuxLine && auxText != null,
            enter = fadeIn(tween(210)) + expandVertically(
                animationSpec = tween(280, easing = FastOutSlowInEasing),
                expandFrom = Alignment.Top,
            ),
            exit = fadeOut(tween(140)) + shrinkVertically(
                animationSpec = tween(190, easing = FastOutSlowInEasing),
                shrinkTowards = Alignment.Top,
            ),
        ) {
            Text(
                text = auxText.orEmpty(),
                color = colors.onBackground.copy(alpha = 0.64f),
                fontSize = auxFontSize.sp,
                lineHeight = (auxFontSize * 1.5f).sp,
                fontWeight = FontWeight(style.fontWeight.coerceIn(300, 900)),
                textAlign = textAlign,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = with(density) { (style.fontSizeSp * 0.3f).dp }),
            )
        }
    }
}

private class ActiveWordLayout(
    val startMs: Long,
    val durationMs: Long,
    val segments: List<Rect>,
    val center: Offset,
    val width: Float,
)

private class ActiveLyricLayoutCache {
    var layout: TextLayoutResult? = null
    var words: List<ActiveWordLayout> = emptyList()
}

/**
 * 当前句逐字进度改为在 draw 阶段读取位置并绘制：
 * 组合期只按整句测量一次静态布局，播放时不再每帧重建 AnnotatedString + 整行重排。
 */
@Composable
private fun ActiveLyricText(
    line: LyricsLine,
    positionState: State<Long>,
    style: Md3LyricStyle,
    textStyle: TextStyle,
    activeColor: Color,
) {
    val words = remember(line) {
        if (line.words.isNotEmpty()) {
            line.words
        } else {
            listOf(LyricsWord(line.text, line.startMs, line.endMs))
        }
    }
    val fullText = remember(words) {
        buildString { words.forEach { append(it.text) } }
    }
    val resolvedStyle = LocalTextStyle.current.merge(textStyle)
    // Reference Apple Music focus style: crisp static active line; karaoke glow is opt-in.
    if (!style.glowEnabled) {
        Text(
            text = fullText.ifBlank { " " },
            color = activeColor,
            style = resolvedStyle,
            textAlign = resolvedStyle.textAlign,
            modifier = Modifier.fillMaxWidth(),
        )
        return
    }
    val localDensity = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val layoutCache = remember { ActiveLyricLayoutCache() }
    val fontSizePx = with(localDensity) { style.fontSizeSp.sp.toPx() }
    val liftHeightPx = with(localDensity) { style.liftHeightDp.dp.toPx() }
    val glowIntensity = style.glowIntensity.coerceIn(0f, 2f)
    val playedOpacity = style.playedOpacity.coerceIn(0f, 1f)
    val unplayedOpacity = style.unplayedOpacity.coerceIn(0f, 1f)
    val glowEnabled = style.glowEnabled
    val glowThresholdMs = style.glowThresholdMs
    // 静态径向渐变；每帧只改变绘制 alpha 与缩放，避免每帧创建 Shader 或文本模糊阴影
    val glowBrush = remember(activeColor) {
        Brush.radialGradient(
            colorStops = arrayOf(
                0f to activeColor,
                0.45f to activeColor.copy(alpha = 0.55f),
                1f to activeColor.copy(alpha = 0f),
            ),
            center = Offset.Zero,
            radius = 1f,
        )
    }

    Layout(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { this[SemanticsProperties.Text] = listOf(AnnotatedString(fullText)) }
            .drawBehind {
                val layoutResult = layoutCache.layout ?: return@drawBehind
                val wordLayouts = layoutCache.words
                if (wordLayouts.isEmpty()) return@drawBehind
                val positionMs = positionState.value

                fun rawProgress(word: ActiveWordLayout): Float =
                    ((positionMs - word.startMs).toFloat() / word.durationMs.toFloat())
                        .coerceIn(0f, 1f)

                var currentWord: ActiveWordLayout? = null
                var currentRaw = 0f
                for (word in wordLayouts) {
                    val raw = rawProgress(word)
                    if (raw > 0f && raw < 1f) {
                        currentWord = word
                        currentRaw = raw
                        break
                    }
                }

                // 1) 当前词柔和辉光（静态径向渐变，仅绘制一次）
                if (glowEnabled && currentWord != null && currentWord.width > 0f &&
                    currentWord.durationMs >= glowThresholdMs
                ) {
                    val bump = sin(currentRaw * PI).toFloat().coerceAtLeast(0f)
                    if (bump > 0.01f) {
                        val eased = smoothStep(currentRaw)
                        val glowLift = liftHeightPx * eased + bump * 2.1f * density
                        val center = Offset(currentWord.center.x, currentWord.center.y - glowLift)
                        val radiusX = currentWord.width / 2f + fontSizePx * 0.28f
                        val radiusY = fontSizePx * (0.62f + 0.1f * bump)
                        val glowAlpha = (0.66f * bump * glowIntensity).coerceIn(0f, 0.9f)
                        if (glowAlpha > 0.001f) {
                            withTransform({
                                translate(center.x, center.y)
                                scale(radiusX, radiusY, pivot = Offset.Zero)
                            }) {
                                drawCircle(
                                    brush = glowBrush,
                                    radius = 1f,
                                    center = Offset.Zero,
                                    alpha = glowAlpha,
                                )
                            }
                        }
                    }
                }

                // 2) 未唱部分：整行一次绘制，减少每帧 drawText 调用次数
                if (unplayedOpacity > 0.001f) {
                    drawText(
                        textLayoutResult = layoutResult,
                        color = activeColor,
                        topLeft = Offset.Zero,
                        alpha = unplayedOpacity,
                    )
                }

                // 3) 已唱词实心高亮；当前词用横向渐变扫光（Apple Music 逐字渐变高亮）
                for (word in wordLayouts) {
                    if (word.segments.isEmpty()) continue
                    val raw = rawProgress(word)
                    if (raw <= 0f) continue
                    if (raw >= 1f) {
                        for (segment in word.segments) {
                            clipRect(segment.left, segment.top, segment.right, segment.bottom) {
                                drawText(
                                    textLayoutResult = layoutResult,
                                    color = activeColor,
                                    topLeft = Offset.Zero,
                                    alpha = playedOpacity,
                                )
                            }
                        }
                        continue
                    }
                    val width = word.width
                    if (width <= 0f) continue
                    val left = word.center.x - width / 2f
                    val right = word.center.x + width / 2f
                    val eased = smoothStep(raw)
                    val boundary = left + width * eased
                    val feather = maxOf(width * 0.35f, fontSizePx * 0.5f)
                    val fadeStart = (boundary - feather).coerceAtLeast(left)
                    val span = (right - left).coerceAtLeast(1f)
                    val endStop = ((boundary - left) / span).coerceIn(0.02f, 1f)
                    val startStop = ((fadeStart - left) / span)
                        .coerceIn(0f, (endStop - 0.01f).coerceAtLeast(0f))
                    val bright = activeColor.copy(alpha = playedOpacity)
                    val clear = activeColor.copy(alpha = 0f)
                    val stops = when {
                        startStop <= 0.001f -> arrayOf(
                            0f to bright,
                            endStop to clear,
                            1f to clear,
                        )
                        endStop >= 0.999f -> arrayOf(
                            0f to bright,
                            startStop to bright,
                            1f to clear,
                        )
                        else -> arrayOf(
                            0f to bright,
                            startStop to bright,
                            endStop to clear,
                            1f to clear,
                        )
                    }
                    val brush = Brush.linearGradient(
                        colorStops = stops,
                        start = Offset(left, 0f),
                        end = Offset(right, 0f),
                    )
                    for (segment in word.segments) {
                        clipRect(segment.left, segment.top, segment.right, segment.bottom) {
                            drawText(
                                textLayoutResult = layoutResult,
                                brush = brush,
                                topLeft = Offset.Zero,
                                alpha = 1f,
                            )
                        }
                    }
                }
            },
        content = {},
    ) { _, constraints ->
        val boundedWidth = constraints.hasBoundedWidth
        val textConstraints = if (boundedWidth) {
            Constraints(minWidth = constraints.maxWidth, maxWidth = constraints.maxWidth)
        } else {
            Constraints()
        }
        val layoutResult = measurer.measure(
            text = AnnotatedString(fullText),
            style = resolvedStyle,
            overflow = TextOverflow.Visible,
            softWrap = true,
            maxLines = Int.MAX_VALUE,
            constraints = textConstraints,
        )
        layoutCache.layout = layoutResult
        layoutCache.words = buildActiveWordLayouts(
            line = line,
            words = words,
            layout = layoutResult,
            fontSizePx = fontSizePx,
        )
        val width = if (boundedWidth) constraints.maxWidth else layoutResult.size.width
        layout(width, layoutResult.size.height) {}
    }
}

private fun buildActiveWordLayouts(
    line: LyricsLine,
    words: List<LyricsWord>,
    layout: TextLayoutResult,
    fontSizePx: Float,
): List<ActiveWordLayout> {
    val textLength = layout.layoutInput.text.length
    if (textLength == 0 || words.isEmpty()) return emptyList()
    val verticalSlack = fontSizePx * 0.12f
    val horizontalSlack = 0.35f
    val out = ArrayList<ActiveWordLayout>(words.size)
    var cursor = 0
    words.forEachIndexed { index, word ->
        val start = cursor.coerceAtMost(textLength)
        val end = (cursor + word.text.length).coerceAtMost(textLength)
        cursor += word.text.length
        val wordEnd = word.endMs
            ?.takeIf { it >= word.startMs }
            ?: words.getOrNull(index + 1)?.startMs
            ?: line.endMs
            ?: (word.startMs + 420L)
        val duration = (wordEnd - word.startMs).coerceAtLeast(1L)
        if (end <= start) {
            out += ActiveWordLayout(word.startMs, duration, emptyList(), Offset.Zero, 0f)
            return@forEachIndexed
        }
        val firstLine = layout.getLineForOffset(start)
        val lastLine = layout.getLineForOffset(end - 1)
        val segments = ArrayList<Rect>(lastLine - firstLine + 1)
        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        var lineIndex = firstLine
        while (lineIndex <= lastLine) {
            val lineStart = layout.getLineStart(lineIndex)
            val lineEnd = layout.getLineEnd(lineIndex)
            val segStart = maxOf(start, lineStart).coerceAtMost(end)
            val segEnd = minOf(end, lineEnd)
            if (segEnd > segStart) {
                val firstBox = layout.getBoundingBox(segStart)
                val lastBox = layout.getBoundingBox(segEnd - 1)
                val left = minOf(firstBox.left, lastBox.left)
                val right = maxOf(firstBox.right, lastBox.right)
                if (right > left) {
                    val top = minOf(firstBox.top, lastBox.top)
                    val bottom = maxOf(firstBox.bottom, lastBox.bottom)
                    segments += Rect(
                        left - horizontalSlack,
                        top - verticalSlack,
                        right + horizontalSlack,
                        bottom + verticalSlack,
                    )
                    if (left < minX) minX = left
                    if (right > maxX) maxX = right
                    if (top < minY) minY = top
                    if (bottom > maxY) maxY = bottom
                }
            }
            lineIndex++
        }
        val centerX = if (maxX > minX) (minX + maxX) / 2f else 0f
        val centerY = if (maxY > minY) (minY + maxY) / 2f else 0f
        out += ActiveWordLayout(
            startMs = word.startMs,
            durationMs = duration,
            segments = segments,
            center = Offset(centerX, centerY),
            width = (maxX - minX).coerceAtLeast(0f),
        )
    }
    return out
}

@Composable
private fun Md3InterludeDots(
    interlude: LyricDisplayRow.Interlude,
    positionState: State<Long>,
    style: Md3LyricStyle,
    active: Boolean,
    motion: LyricRowSpringMotion,
) {
    val colors = LocalTeakColors.current
    val height = (style.fontSizeSp * 2.4f).dp
    val motionModifier = Modifier.graphicsLayer { translationY = motion.translationY.floatValue }
    if (!active) {
        Spacer(Modifier.fillMaxWidth().height(height).then(motionModifier))
        return
    }
    Canvas(Modifier.fillMaxWidth().height(height).then(motionModifier)) {
        val positionMs = positionState.value
        val duration = (interlude.endMs - interlude.startMs).coerceAtLeast(1L)
        val elapsed = (positionMs - interlude.startMs).coerceIn(0L, duration).toFloat()
        val progress = elapsed / duration.toFloat()
        val enter = (elapsed / 380f).coerceIn(0f, 1f)
        val remain = duration - elapsed
        val exit = (remain / 750f).coerceIn(0f, 1f)
        val enterScale = easeOutBack(enter)
        val exitScale = 1f - easeInBack(1f - exit)
        val breathe = 1f + 0.06f * sin((progress * PI * 4f).toFloat())
        val scale = (enterScale * exitScale * breathe).coerceAtLeast(0f)
        if (scale <= 0.001f) return@Canvas
        val fontSizePx = style.fontSizeSp.sp.toPx()
        val radius = fontSizePx * 0.18f
        val spacing = fontSizePx * 0.9f
        val totalWidth = spacing * 2f + radius * 2f
        val centerX = when (style.position) {
            Md3LyricPosition.Left -> fontSizePx * 2.1f + totalWidth / 2f
            Md3LyricPosition.Center -> size.width / 2f
            Md3LyricPosition.Right -> size.width - fontSizePx * 2.1f - totalWidth / 2f
        }
        val centerY = size.height / 2f
        for (index in 0..2) {
            val stagger = (elapsed - index * duration / 4.2f)
                .coerceAtLeast(0f) / (duration / 3f)
            val dotAlpha = (0.24f + 0.76f * stagger.coerceIn(0f, 1f)) *
                (elapsed / 180f).coerceIn(0f, 1f) *
                (remain / 360f).coerceIn(0f, 1f)
            val dx = (index - 1) * spacing * scale
            drawCircle(
                color = colors.onBackground.copy(alpha = dotAlpha.coerceIn(0f, 1f)),
                radius = radius * scale,
                center = Offset(centerX + dx, centerY),
            )
        }
    }
}

@Composable
fun Md3LyricSettingsSheet(
    visible: Boolean,
    style: Md3LyricStyle,
    onStyleChange: (Md3LyricStyle) -> Unit,
    onDismiss: () -> Unit,
) {
    TeakBottomSheet(
        visible = visible,
        onDismiss = onDismiss,
        title = "歌词效果",
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState()).padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            SettingsGroup("歌词显示") {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "已播字上浮",
                        color = LocalTeakColors.current.onBackground,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = "逐字扫光时向上抬起，Apple Music 默认 1.7dp",
                        color = LocalTeakColors.current.onBackgroundVariant,
                        fontSize = 11.5.sp,
                    )
                }
                TeakProgressSlider(
                    progress = ((style.liftHeightDp - 0f) / 4f).coerceIn(0f, 1f),
                    onSeek = { fraction ->
                        onStyleChange(style.copy(liftHeightDp = (fraction * 4f)))
                    },
                    modifier = Modifier.width(136.dp),
                )
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "字号",
                        color = LocalTeakColors.current.onBackground,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = "${style.fontSizeSp.toInt()}sp",
                        color = LocalTeakColors.current.onBackgroundVariant,
                        fontSize = 11.5.sp,
                    )
                }
                TeakProgressSlider(
                    progress = ((style.fontSizeSp - 20f) / 20f).coerceIn(0f, 1f),
                    onSeek = { fraction ->
                        onStyleChange(style.copy(fontSizeSp = 20f + fraction * 20f))
                    },
                    modifier = Modifier.width(136.dp),
                )
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "行距",
                        color = LocalTeakColors.current.onBackground,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = "${(style.lineSpacing * 10).toInt() / 10f}×",
                        color = LocalTeakColors.current.onBackgroundVariant,
                        fontSize = 11.5.sp,
                    )
                }
                TeakProgressSlider(
                    progress = ((style.lineSpacing - 0.8f) / 1.0f).coerceIn(0f, 1f),
                    onSeek = { fraction ->
                        onStyleChange(style.copy(lineSpacing = 0.8f + fraction))
                    },
                    modifier = Modifier.width(136.dp),
                )
            }
            }
            SettingsGroup("动态效果") {
            SettingsSwitchRow(
                title = "字符辉光",
                subtitle = "长音字依次放大、上浮并出现柔和光晕",
                checked = style.glowEnabled,
                onCheckedChange = { onStyleChange(style.copy(glowEnabled = it)) },
            )
            SettingsSwitchRow(
                title = "非当前行模糊",
                subtitle = "离当前句越远，高斯模糊越明显",
                checked = style.blurEnabled,
                onCheckedChange = { onStyleChange(style.copy(blurEnabled = it)) },
            )
            }
            SettingsGroup("辅助歌词") {
            SettingsSwitchRow(
                title = "翻译 / 罗马音副行",
                subtitle = "仅当前句展开显示",
                checked = style.showAuxLine,
                onCheckedChange = { onStyleChange(style.copy(showAuxLine = it)) },
            )
            TeakPagerTabs(
                options = listOf("翻译", "罗马音"),
                selected = if (style.auxMode == Md3LyricAuxMode.Translation) 0 else 1,
                onSelect = { index ->
                    onStyleChange(
                        style.copy(
                            auxMode = if (index == 0) {
                                Md3LyricAuxMode.Translation
                            } else {
                                Md3LyricAuxMode.Roma
                            }
                        )
                    )
                },
                itemWidth = 84.dp,
            )
            }
            SettingsGroup("文字对齐") {
            TeakPagerTabs(
                options = listOf("置左", "居中", "置右"),
                selected = when (style.position) {
                    Md3LyricPosition.Left -> 0
                    Md3LyricPosition.Center -> 1
                    Md3LyricPosition.Right -> 2
                },
                onSelect = { index ->
                    onStyleChange(
                        style.copy(
                            position = when (index) {
                                0 -> Md3LyricPosition.Left
                                1 -> Md3LyricPosition.Center
                                else -> Md3LyricPosition.Right
                            }
                        )
                    )
                },
                itemWidth = 76.dp,
            )
            }
            TeakButton(
                text = "恢复 Apple Music 默认",
                onClick = { onStyleChange(Md3LyricStyle.Default) },
                style = TeakButtonStyle.Tonal,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    val colors = LocalTeakColors.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = title,
            color = colors.primary,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 4.dp),
        )
        Column(
            modifier = Modifier.fillMaxWidth()
                .clip(TeakContinuousCornerShape(22.dp))
                .background(colors.surfaceContainer)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colors = LocalTeakColors.current
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 66.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = colors.onBackground,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subtitle,
                color = colors.onBackgroundVariant,
                fontSize = 11.5.sp,
            )
        }
        TeakSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun rememberSmoothPlaybackPosition(
    authoritativeMs: Long,
    playing: Boolean,
): MutableLongState {
    val position = remember { mutableLongStateOf(authoritativeMs) }
    LaunchedEffect(authoritativeMs, playing) {
        position.longValue = authoritativeMs
        if (!playing) return@LaunchedEffect
        var lastFrame = withFrameNanos { it }
        while (isActive) {
            withFrameNanos { frame ->
                val deltaMs = ((frame - lastFrame) / 1_000_000L).coerceIn(0L, 80L)
                position.longValue += deltaMs
                lastFrame = frame
            }
        }
    }
    return position
}

private fun buildDisplayRows(lyrics: Lyrics): List<LyricDisplayRow> {
    val lines = lyrics.lines
    if (lines.isEmpty()) return emptyList()
    val rows = mutableListOf<LyricDisplayRow>()
    val firstStart = lines.first().startMs
    if (firstStart >= INTERLUDE_THRESHOLD_MS) {
        rows += LyricDisplayRow.Interlude(
            startMs = 0L,
            endMs = (firstStart - INTERLUDE_EARLY_END_MS).coerceAtLeast(1L),
            afterLineIndex = -1,
        )
    }
    lines.forEachIndexed { index, line ->
        rows += LyricDisplayRow.Line(index)
        val next = lines.getOrNull(index + 1) ?: return@forEachIndexed
        val lineEnd = line.endMs
            ?.takeIf { it > line.startMs }
            ?: next.startMs
        val gap = next.startMs - lineEnd
        if (gap >= INTERLUDE_THRESHOLD_MS) {
            rows += LyricDisplayRow.Interlude(
                startMs = lineEnd,
                endMs = (next.startMs - INTERLUDE_EARLY_END_MS)
                    .coerceAtLeast(lineEnd + 1L),
                afterLineIndex = index,
            )
        }
    }
    return rows
}

private fun rowKey(row: LyricDisplayRow): String = when (row) {
    is LyricDisplayRow.Line -> "lyric-line-${row.lineIndex}"
    is LyricDisplayRow.Interlude -> "lyric-interlude-${row.afterLineIndex}-${row.startMs}"
}

private fun activeRowIndexDistance(rowIndex: Int, activeRow: Int): Int =
    abs(rowIndex - activeRow)

private fun baseLineHeightSp(style: Md3LyricStyle): Float {
    val fontSize = style.fontSizeSp.coerceIn(12f, 50f)
    return fontSize * ((fontSize / 15f) * style.lineSpacing.coerceIn(0.5f, 2f))
}

private fun baseMainTextStyle(style: Md3LyricStyle, textAlign: TextAlign): TextStyle {
    val fontSize = style.fontSizeSp.coerceIn(12f, 50f)
    return TextStyle(
        fontSize = fontSize.sp,
        lineHeight = baseLineHeightSp(style).sp,
        fontWeight = FontWeight(style.fontWeight.coerceIn(300, 900)),
        textAlign = textAlign,
        letterSpacing = 0.sp,
    )
}

private fun smoothStep(value: Float): Float {
    val p = value.coerceIn(0f, 1f)
    return p * p * (3f - 2f * p)
}

private fun mixLyricColor(base: Color, accent: Color, ratio: Float): Color {
    val amount = ratio.coerceIn(0f, 1f)
    return Color(
        red = base.red + (accent.red - base.red) * amount,
        green = base.green + (accent.green - base.green) * amount,
        blue = base.blue + (accent.blue - base.blue) * amount,
        alpha = 1f,
    )
}

private fun easeOutBack(x: Float): Float {
    if (x <= 0f) return 0f
    if (x >= 1f) return 1f
    val c1 = 1.70158f
    val c3 = c1 + 1f
    val t = x - 1f
    return 1f + c3 * t * t * t + c1 * t * t
}

private fun easeInBack(x: Float): Float {
    if (x <= 0f) return 0f
    if (x >= 1f) return 1f
    val c1 = 1.70158f
    val c3 = c1 + 1f
    return c3 * x * x * x - c1 * x * x
}
