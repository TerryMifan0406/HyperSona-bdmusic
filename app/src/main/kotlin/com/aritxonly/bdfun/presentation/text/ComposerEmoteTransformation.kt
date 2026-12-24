package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.em
import coil.compose.AsyncImage
import com.aritxonly.bdfun.feature.comment.application.CommentDraftMention
import kotlin.math.roundToInt

private data class ComposerEmote(val start: Int, val end: Int, val display: Int, val url: String)

/** 只在显示时替换表情名，输入法和发送仍使用原始文本。 */
internal class ComposerEmoteTransformation(
    private val text: String,
    emotes: Map<String, String>,
    mentions: List<CommentDraftMention> = emptyList(),
    mentionColor: Color = Color.Unspecified,
) : VisualTransformation {
    private val matches: List<ComposerEmote>
    private val displayText: AnnotatedString
    private val displayMentions: List<DisplayMention>
    init {
        val mentionStarts = mentions.filter { text.startsWith("@${it.name}", it.start) }.associateBy { it.start }
        val found = mutableListOf<ComposerEmote>()
        val displayed = mutableListOf<DisplayMention>()
        displayText = buildAnnotatedString {
            var i = 0
            while (i < text.length) {
                val mention = mentionStarts[i]
                if (mention != null) {
                    val end = mention.endExclusive
                    val displayStart = length
                    append(text.substring(i, end))
                    addStyle(SpanStyle(color = mentionColor), displayStart, length)
                    displayed += DisplayMention(displayStart, length, mention.mid)
                    i = end
                    continue
                }
                val end = if (text[i] == '[') text.indexOf(']', i + 1) else -1
                val token = if (end >= 0) text.substring(i, end + 1) else ""
                val url = emotes[token] ?: emotes[token.removePrefix("[").removeSuffix("]")]
                if (url != null) {
                    found += ComposerEmote(i, end + 1, length, url)
                    val start = length
                    append('\u2003')
                    addStyle(SpanStyle(fontSize = EmoteDisplayScale.em), start, length)
                    i = end + 1
                } else {
                    append(text[i++])
                }
            }
        }
        matches = found
        displayMentions = displayed
    }
    private val offsets = object : OffsetMapping {
        override fun originalToTransformed(offset: Int): Int {
            var removed = 0
            for (m in matches) {
                if (offset <= m.start) break
                if (offset < m.end) return m.display
                removed += m.end - m.start - 1
            }
            return offset - removed
        }
        override fun transformedToOriginal(offset: Int): Int {
            var added = 0
            for (m in matches) {
                if (offset <= m.display) break
                added += m.end - m.start - 1
            }
            return offset + added
        }
    }
    override fun filter(text: AnnotatedString) =
        if (text.text == this.text) TransformedText(displayText, offsets)
        else VisualTransformation.None.filter(text)
    fun cursor(offset: Int) = offsets.originalToTransformed(offset)

    fun mentionAt(layout: TextLayoutResult?, position: Offset): Long? {
        if (displayMentions.isEmpty() || layout == null || layout.layoutInput.text.text != displayText.text) return null
        val textOffset = layout.getOffsetForPosition(position)
        return displayMentions.firstOrNull { mention ->
            (textOffset in mention.start until mention.end && layout.getBoundingBox(textOffset).contains(position)) ||
                (textOffset - 1 in mention.start until mention.end && layout.getBoundingBox(textOffset - 1).contains(position))
        }?.mid
    }

    @Composable fun Images(layout: TextLayoutResult?, scroll: Float) {
        if (matches.isEmpty() || layout == null || layout.layoutInput.text.text != displayText.text) return
        val density = LocalDensity.current
        val loader = emoteImageLoader()
        matches.forEach { m ->
            val rect = layout.getBoundingBox(m.display)
            val side = minOf(rect.width, rect.height)
            AsyncImage(model = m.url, imageLoader = loader, contentDescription = null,
                modifier = Modifier.offset { IntOffset(rect.left.roundToInt(), (rect.top + (rect.height - side) / 2 - scroll).roundToInt()) }
                    .size(with(density) { side.toDp() }))
        }
    }
}

private data class DisplayMention(val start: Int, val end: Int, val mid: Long)

/** 用文本排版给表情留位，图片绘制在可见输入区域内。 */
@Composable
internal fun ComposerEmoteDecoration(
    transformation: ComposerEmoteTransformation,
    layout: TextLayoutResult?, selection: Int,
    placeholder: @Composable () -> Unit, inner: @Composable () -> Unit,
    onMention: ((Long) -> Unit)? = null,
) {
    var height by remember { mutableStateOf(0) }
    var scroll by remember { mutableStateOf(0f) }
    val currentLayout = layout
    if (currentLayout != null && height > 0) {
        val cursor = transformation.cursor(selection).coerceIn(0, currentLayout.layoutInput.text.length)
        val rect = currentLayout.getCursorRect(cursor)
        val maxScroll = (currentLayout.size.height - height).coerceAtLeast(0).toFloat()
        scroll = when {
            rect.bottom - scroll > height -> rect.bottom - height
            rect.top < scroll -> rect.top
            else -> scroll
        }.coerceIn(0f, maxScroll)
    }
    val hitTest by rememberUpdatedState { point: Offset ->
        transformation.mentionAt(currentLayout, point + Offset(0f, scroll))
    }
    val openMention by rememberUpdatedState(onMention)
    val mentionClicks = if (onMention == null) Modifier else Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val mid = hitTest(down.position) ?: return@awaitEachGesture
            val up = waitForUpOrCancellation(PointerEventPass.Initial) ?: return@awaitEachGesture
            if (up.uptimeMillis - down.uptimeMillis < viewConfiguration.longPressTimeoutMillis &&
                (up.position - down.position).getDistance() < viewConfiguration.touchSlop &&
                hitTest(up.position) == mid
            ) {
                up.consume()
                openMention?.invoke(mid)
            }
        }
    }
    Box(Modifier.clipToBounds().onSizeChanged { height = it.height }.then(mentionClicks)) {
        placeholder()
        inner()
        transformation.Images(currentLayout, scroll)
    }
}
