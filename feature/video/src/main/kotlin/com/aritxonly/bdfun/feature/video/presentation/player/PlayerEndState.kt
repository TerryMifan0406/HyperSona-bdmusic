package com.aritxonly.bdfun.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.aritxonly.bdfun.feature.video.presentation.VideoPlaybackPlatform

@Composable
internal fun BindRelatedWait(ui: VideoPlayerUiStateHolder, navigation: VideoNavigationActions) {
    var waiting by ui.waitingForRelated
    val rendered by ui.renderedMediaKey
    BackHandler(enabled = waiting != null) {
        waiting = null
        navigation.onBackClick()
    }
    LaunchedEffect(waiting, rendered) {
        if (waiting != null && rendered != null && rendered != ui.previousRelatedFrame.value &&
            (waiting == "" || rendered?.substringBefore(":") == waiting)) {
            waiting = null
        }
    }
}

/** 返回 true 表示结束页或换视频过渡已经接管播放器。 */
@Composable
internal fun BoxScope.PlayerEndState(
    playback: VideoPlaybackPlatform, observed: PlayerObservedStateHolder, media: VideoMediaInput,
    presentation: VideoPlayerPresentation, navigation: VideoNavigationActions,
    ui: VideoPlayerUiStateHolder, ports: PlayerRenderPorts,
): Boolean {
    if (ui.waitingForRelated.value != null) {
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            ports.feedback.buffering(Modifier)
        }
        return true
    }
    if (!observed.ended.value || presentation.pictureInPicture || ui.fsLocked.value || ui.fsAudioOnly.value) return false
    PlayerEndedOverlay(presentation, navigation, ui, ports,
        onReplay = { playback.seekTo(0); playback.play() },
        onRelated = { video ->
            if (navigation.onRelatedClick(video)) {
                ui.previousRelatedFrame.value = ui.renderedMediaKey.value
                ui.waitingForRelated.value = video.bvid
                playback.acknowledgeEnd()
            }
        },
    )
    if (ui.fsPanel.value != FullscreenPanel.None) {
        PlayerFullscreenOverlay(media, presentation, ui, ports.fullscreenActions, observed.playing.value,
            observed.positionMs.value, observed.durationMs.value, observed.bufferedMs.value, ports)
    }
    ports.inlineMore()
    return true
}
