package com.musicfusion.ui.teak

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.musicfusion.ui.lyrics.Lyrics
import com.musicfusion.ui.lyrics.LyricsWord
import com.musicfusion.ui.model.PlayerUiState
import com.tcrrry.lyrics.lyrickt.LyricLine
import com.tcrrry.lyrics.lyrickt.LyricSong
import com.tcrrry.lyrics.lyrickt.LyricToken
import com.tcrrry.lyrics.lyrickt.LyricTypography
import com.tcrrry.lyrics.lyrickt.LyricVoice
import com.tcrrry.lyrics.lyrickt.NativeLyricsView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private class AppleLyricsInstallState {
    var prepared: NativeLyricsView.PreparedSong? = null
}

@Composable
internal actual fun PlatformAppleLyricsView(
    lyrics: Lyrics,
    state: PlayerUiState,
    style: Md3LyricStyle,
    onSeek: (Long) -> Boolean,
    modifier: Modifier,
) {
    val prepared by produceState<NativeLyricsView.PreparedSong?>(
        initialValue = null,
        key1 = lyrics,
    ) {
        value = withContext(Dispatchers.Default) {
            runCatching {
                NativeLyricsView.prepareSong(lyrics.toAppleLyricSong())
            }.getOrNull()
        }
    }
    val install = remember { AppleLyricsInstallState() }
    val showTranslation =
        style.showAuxLine && style.auxMode == Md3LyricAuxMode.Translation
    val showPronunciation =
        style.showAuxLine && style.auxMode == Md3LyricAuxMode.Roma
    val mainSp = style.fontSizeSp.coerceIn(20f, 46f)
    val typography = remember(mainSp, style.lineSpacing, style.position) {
        val sideInset = when (style.position) {
            Md3LyricPosition.Left -> 24f
            Md3LyricPosition.Center -> 34f
            Md3LyricPosition.Right -> 44f
        }
        LyricTypography(
            mainTextSizeSp = mainSp,
            translationTextSizeSp = (mainSp * 0.62f).coerceAtLeast(15f),
            pronunciationTextSizeSp = (mainSp * 0.56f).coerceAtLeast(14f),
            lineSpacingDp = (style.lineSpacing.coerceIn(0.8f, 1.8f) * 15f),
            leftContentInsetDp = sideInset,
            rightContentInsetDp = (sideInset + 8f).coerceAtMost(52f),
            textScale = 1f,
        )
    }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            install.prepared = null
            NativeLyricsView(context).apply {
                setLightweightMode(false)
            }
        },
        update = { view ->
            view.onSeek = { targetMs ->
                val accepted = onSeek(targetMs)
                val actualPositionMs = if (accepted) targetMs else state.positionMs
                view.confirmSeek(
                    positionMs = actualPositionMs,
                    playing = state.isPlaying,
                    requestedPositionMs = targetMs,
                )
            }
            view.setFontWeight(style.fontWeight.coerceIn(300, 900))
            view.setDistanceBlur(style.blurEnabled, 0)
            view.setTypography(typography)
            view.showAnnotations(
                translation = showTranslation,
                pronunciation = showPronunciation,
            )
            val song = prepared
            if (song != null) {
                if (install.prepared !== song) {
                    view.setPreparedSong(
                        value = song,
                        positionMs = state.positionMs,
                        playing = state.isPlaying,
                        allowBackwardCorrection = true,
                    )
                    install.prepared = song
                } else {
                    view.syncPlayback(
                        positionMs = state.positionMs,
                        playing = state.isPlaying,
                    )
                }
            }
        },
    )
}

private fun Lyrics.toAppleLyricSong(): LyricSong {
    val appleLines = lines.mapIndexed { index, line ->
        val nextStart = lines.getOrNull(index + 1)?.startMs
        val lineEnd = line.endMs
            ?.takeIf { it > line.startMs }
            ?: nextStart?.takeIf { it > line.startMs }
            ?: (line.startMs + 4_000L)
        val tokens = if (line.words.isNotEmpty()) {
            line.words.mapIndexed { wordIndex, word ->
                word.toAppleToken(
                    fallbackEnd = line.words.getOrNull(wordIndex + 1)?.startMs ?: lineEnd,
                )
            }
        } else {
            val text = line.text.trim()
            if (text.isEmpty()) {
                emptyList()
            } else {
                listOf(
                    LyricToken(
                        begin = line.startMs,
                        end = lineEnd.coerceAtLeast(line.startMs + 1L),
                        text = text,
                    )
                )
            }
        }
        LyricLine(
            begin = line.startMs,
            end = lineEnd.coerceAtLeast(line.startMs + 1L),
            main = LyricVoice(
                text = line.text,
                tokens = tokens,
                translation = line.translation.orEmpty(),
                pronunciation = line.romanization.orEmpty(),
            ),
        )
    }
    return LyricSong(
        timing = "Word",
        duration = appleLines.maxOfOrNull { it.end } ?: 0L,
        lines = appleLines,
    )
}

private fun LyricsWord.toAppleToken(fallbackEnd: Long): LyricToken {
    val raw = text
    val trimmed = raw.trimEnd()
    val end = endMs
        ?.takeIf { it > startMs }
        ?: fallbackEnd.coerceAtLeast(startMs + 1L)
    return if (trimmed.isEmpty()) {
        LyricToken(
            begin = startMs,
            end = end,
            text = " ",
        )
    } else {
        LyricToken(
            begin = startMs,
            end = end,
            text = trimmed,
            spaceAfter = raw.length > trimmed.length,
        )
    }
}
