@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.aritxonly.bdfun.core.application.PlaybackVideoOutputMode
import com.aritxonly.bdfun.core.application.PlaybackVideoTarget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 视频输出绑定：只负责把当前播放器挂到输出上、切换 HDR/杜比模式。 */
interface Media3VideoHandoffOutput {
    fun show(player: Player, mode: PlaybackVideoOutputMode)
}

/**
 * 单一播放器的视频输出层。
 *
 * 原先为了「半屏 720P → 全屏升档」不出黑屏，会再起一个 ExoPlayer 做双播放器接力。
 * 半屏清晰度上限已移除，不再需要第二播放器：换档始终在同一个播放器里完成。
 */
internal class Media3VideoHandoff(
    private val primary: ExoPlayer,
) {
    private val outputTarget = MutableStateFlow<PlaybackVideoTarget?>(null)
    val target = outputTarget.asStateFlow()
    private var output: Media3VideoHandoffOutput? = null
    private var videoEnabled = true
    val videoSize get() = primary.videoSize

    fun attach(next: Media3VideoHandoffOutput) {
        output = next
        next.show(primary, target.value?.mode ?: PlaybackVideoOutputMode.Standard)
    }

    fun detach(previous: Media3VideoHandoffOutput) {
        if (output !== previous) return
        output = null
    }

    fun showPrimary(target: PlaybackVideoTarget?) {
        outputTarget.value = target
        output?.show(primary, target?.mode ?: PlaybackVideoOutputMode.Standard)
        setTrackEnabled(primary, videoEnabled)
    }

    fun setEnabled(enabled: Boolean) {
        videoEnabled = enabled
        setTrackEnabled(primary, enabled)
    }

    val primaryVideoEnabled get() = videoEnabled
}

private fun setTrackEnabled(player: ExoPlayer, enabled: Boolean) {
    player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
        .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !enabled)
        .build()
}
