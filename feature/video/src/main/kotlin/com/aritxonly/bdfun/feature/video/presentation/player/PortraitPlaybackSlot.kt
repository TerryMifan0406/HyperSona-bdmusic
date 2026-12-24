package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.application.PlaybackSource
import com.aritxonly.bdfun.core.application.buildPlaybackDashSource
import com.aritxonly.bdfun.core.domain.resolvePlaybackSourceUrls
import com.aritxonly.bdfun.core.model.video.PlayInfo
import com.aritxonly.bdfun.core.model.video.Quality
import com.aritxonly.bdfun.feature.video.presentation.VideoPlaybackPlatform

val LocalPortraitSlot = staticCompositionLocalOf<PortraitPlaybackSlot?> { null }

/** 每个分页独占播放器和原生输出。只有当前页挂载媒体会话、进度上报和手势。 */
class PortraitPlaybackSlot(
    directAllowed: Boolean = true,
    create: () -> VideoPlaybackPlatform,
) {
    private val engine = lazy(create)
    internal val player get() = engine.value
    private var source: PlaybackSource? = null
    private var handedOff = false
    private var attached = false
    private var disposed = false
    var frame by mutableStateOf<String?>(null)
        private set
    /**
     * 从详情页点「竖屏」进入时，当前页先继续用原来的直连输出，避免换输出表面时黑一帧；
     * 页面被滑走、不再显示当前画面后，再切到 PinnedOutput 的图层输出。
     */
    var directAllowed by mutableStateOf(directAllowed)
    private val listener = object : PlaybackController.Listener {
        override fun onRenderedFirstFrame() { frame = source?.mediaKey }
    }

    private var output by mutableStateOf<com.aritxonly.bdfun.feature.video.presentation.VideoOutput?>(null)
    private var layer by mutableStateOf<androidx.compose.ui.graphics.layer.GraphicsLayer?>(null)

    // 原生纹理始终固定在本页同一个位置，切换播放权时不重新挂载 AndroidView。
    @Composable
    fun PinnedOutput() {
        val video = rememberGraphicsLayer()
        DisposableEffect(video) {
            layer = video
            onDispose { layer = null }
        }
        AndroidView(
            factory = { PlayerOutputHost(it) },
            modifier = Modifier.fillMaxSize().drawWithContent {
                video.record { this@drawWithContent.drawContent() }
                drawLayer(video)
            },
            update = { host ->
                host.bind { player.createOutput(host.context) }
                output = host.currentOutput
            },
            onRelease = { it.dispose(); output = null },
        )
    }

    /** 当前页在控件下方合成同一个视频图层，抽屉挤压时等比缩放，不抓图、不另开解码器。 */
    @Composable
    internal fun DrawOutput(ui: VideoPlayerUiStateHolder) {
        val view = output
        SideEffect { ui.playerViewRef.value = view }
        Box(Modifier.fillMaxSize().drawBehind {
            val video = layer ?: return@drawBehind
            val extent = video.size
            if (extent.width <= 0 || extent.height <= 0) return@drawBehind
            val factor = minOf(size.width / extent.width, size.height / extent.height)
            val left = (size.width - extent.width * factor) / 2f
            val top = (size.height - extent.height * factor) / 2f
            translate(left, top) {
                scale(factor, Offset.Zero) { drawLayer(video) }
            }
        })
    }

    fun warm(bvid: String, cid: Long, info: PlayInfo, quality: Quality?, speed: Float) {
        if (attached || disposed || source != null || cid <= 0) return
        val urls = resolvePlaybackSourceUrls(quality, info, false, false) ?: return
        prepare(PlaybackSource(
            videoUrl = urls.videoUrl, audioUrl = urls.audioUrl, mediaKey = "$bvid:$cid",
            headers = mapOf("Referer" to "https://www.bilibili.com/video/$bvid/"),
            userAgent = player.userAgent, autoPlay = false, speed = speed,
            castUrl = info.fallbackUrl, dash = buildPlaybackDashSource(info, quality?.id ?: 0),
            videoTarget = quality?.videoTarget(),
        ))
    }

    internal fun prepare(next: PlaybackSource) {
        if (disposed) return
        val previous = source
        if (previous == null) player.addListener(listener)
        if (previous != null && previous.mediaKey == next.mediaKey && previous.videoUrl == next.videoUrl &&
            previous.audioUrl == next.audioUrl && player.refresh().error == null) {
            player.setSpeed(next.speed)
            if (next.autoPlay) player.play()
            return
        }
        frame = null
        source = next
        player.prepare(next)
    }

    fun activate(bvid: String) {
        if (source?.mediaKey?.substringBefore(":") == bvid && !disposed && !handedOff) player.play()
    }

    fun pause() {
        if (engine.isInitialized() && !disposed && !handedOff) player.pause()
    }

    internal fun attach() { attached = true }

    internal fun detach(transfer: Boolean) {
        attached = false
        handedOff = transfer
        if (transfer) player.removeListener(listener)
        else if (disposed) player.release()
        else pause()
    }

    fun dispose() {
        disposed = true
        if (engine.isInitialized() && !attached && !handedOff) player.release()
    }
}
