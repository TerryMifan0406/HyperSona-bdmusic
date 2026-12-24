package com.musicfusion.ui.teak

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.musicfusion.ui.lyrics.Lyrics
import com.musicfusion.ui.model.PlayerUiState

@Composable
internal actual fun PlatformAppleLyricsView(
    lyrics: Lyrics,
    state: PlayerUiState,
    style: Md3LyricStyle,
    onSeek: (Long) -> Boolean,
    modifier: Modifier,
) {
    TeakMd3LyricsView(
        lyrics = lyrics,
        state = state,
        onSeek = { onSeek(it) },
        style = style,
        modifier = modifier,
    )
}
