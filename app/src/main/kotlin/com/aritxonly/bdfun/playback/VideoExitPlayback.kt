package com.aritxonly.bdfun.playback

import android.app.PictureInPictureParams
import android.util.Rational
import com.aritxonly.bdfun.AppGraph
import com.aritxonly.bdfun.VideoActivity
import com.aritxonly.bdfun.core.domain.shouldContinueOnVideoExit
import com.aritxonly.bdfun.ui.BackgroundPlayback

/**
 * 退出视频页：关掉「退出视频页后继续播放」就暂停并关闭；
 * 开着则先在窗口可见时启动后台保活，再按「播放控件」进画中画或交给唱片。
 */
internal fun VideoActivity.applyVideoExitPlayback(pause: () -> Unit) {
    val settings = AppGraph.settings
    val returningToVideo = intent?.getBooleanExtra("fromVideoPage", false) == true
    if (!shouldContinueOnVideoExit(settings.continueAfterVideoExit, returningToVideo)) {
        BackgroundPlayback.cancelHandOff()
        pause()
        finish()
        return
    }
    BackgroundPlayback.startKeepAlive(this)
    if (settings.exitVideoControl == 0) {
        val ok = runCatching {
            enterPictureInPictureMode(
                PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build(),
            )
        }.getOrDefault(false)
        if (ok) return
    }
    finish()
}

/**
 * 后台播放开着、且勾了「后台播放默认开启画中画」时，用户离开 App 自动进画中画。
 *
 * 退出视频页（finish）不触发；暂停/播完也不触发，免得小窗里是个停住的画面。
 */
internal fun VideoActivity.tryEnterBackgroundPip() {
    val settings = AppGraph.settings
    if (!settings.backgroundPlay || !settings.backgroundPip) return
    if (isFinishing || isInPictureInPictureMode) return
    val session = BackgroundPlayback.state.value
    if (!BackgroundPlayback.ownsForeground(this) || !session.active ||
        !session.playback.playWhenReady || session.playback.ended) return
    runCatching {
        enterPictureInPictureMode(
            PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build(),
        )
    }
}
