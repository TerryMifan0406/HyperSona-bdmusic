package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Modifier

@Composable
internal fun VideoPlayer(
    media: VideoMediaInput, presentation: VideoPlayerPresentation,
    actions: VideoPlayerActions, modifier: Modifier = Modifier,
    forceAutoPlay: Boolean = false, halfMoreOpen: MutableState<Boolean>,
) {
    VideoPlayerEntry(media, presentation, actions, modifier, rememberPlayerEntryPorts(forceAutoPlay), halfMoreOpen)
}
