package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.common.formatDuration
import com.aritxonly.bdfun.core.application.ForegroundPlaybackAttachment
import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.application.MediaQueueEntry
import com.aritxonly.bdfun.core.domain.playbackIntentIsPlaying
import com.aritxonly.bdfun.feature.video.presentation.VideoPlaybackPlatform

@Composable
fun BindPlayerMediaBridge(
    playback: VideoPlaybackPlatform,
    media: VideoMediaInput,
    presentation: VideoPlayerPresentation,
    actions: VideoPlayerActions,
    ui: VideoPlayerUiStateHolder, background: ForegroundPlaybackAttachment, boostDefaultSpeed: () -> Float,
) {
    val context = LocalContext.current
    val title = media.title
    val author = media.author
    val cover = media.cover
    val fullscreenInfo = presentation.fullscreenInfo
    val onPageSelected = actions.transport.onPageSelected
    var mediaSession by ui.mediaSession
    val latestPages by rememberUpdatedState(fullscreenInfo.pages)
    val latestOnPageSelected by rememberUpdatedState(onPageSelected)
    val shareUrl = remember(media.bvid) {
        media.bvid.takeIf { it.isNotBlank() }?.let { "https://www.bilibili.com/video/$it" }.orEmpty()
    }
    DisposableEffect(playback, context) {
        val session = playback.createMediaSession(
            context = context,
            title = title,
            artist = author,
            artworkUrl = cover,
            shareUrl = shareUrl,
            onQueueSelected = { index ->
                latestPages.getOrNull(index)?.let(latestOnPageSelected)
            },
        )
        mediaSession = session
        onDispose {
            session.release()
            if (mediaSession === session) mediaSession = null
        }
    }

    SideEffect {
        mediaSession?.updateMedia(title, author, cover, shareUrl)
    }

    // 系统媒体控件的进度条/选集：队列和当前索引随分 P 切换更新。
    LaunchedEffect(fullscreenInfo.pages, fullscreenInfo.currentCid, mediaSession) {
        val pages = fullscreenInfo.pages
        if (pages.isEmpty()) return@LaunchedEffect
        val entries = pages.mapIndexed { index, page ->
            MediaQueueEntry(
                mediaId = page.cid.toString(),
                title = page.part.ifBlank { "第 ${index + 1} 集" },
                subtitle = formatDuration(page.duration),
            )
        }
        val index = pages.indexOfFirst { it.cid == fullscreenInfo.currentCid }
        mediaSession?.updateQueue(entries, index)
    }

    BindPlayerBackgroundBridge(playback, presentation, actions, ui, background, boostDefaultSpeed)
}

@Composable
private fun BindPlayerBackgroundBridge(
    playback: PlaybackController,
    presentation: VideoPlayerPresentation,
    actions: VideoPlayerActions,
    ui: VideoPlayerUiStateHolder, background: ForegroundPlaybackAttachment, boostDefaultSpeed: () -> Float,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val fullscreenInfo = presentation.fullscreenInfo
    val fullscreen = presentation.fullscreen
    val onPageSelected = actions.transport.onPageSelected
    val speed by ui.speed
    var boostSpeed by ui.boostSpeed
    var boosting by ui.boosting
    // 底栏唱片：把当前播放器接到进程级桥上。唱片在首页时直接调这里的动作。
    val host = remember(context) { foregroundHost(context) }
    val bgToken = remember(host) { com.aritxonly.bdfun.core.application.ForegroundPlaybackOwner(host) }
    val bgFullscreen by rememberUpdatedState(fullscreen)
    LaunchedEffect(bgToken, fullscreen) { background.updateFullscreen(bgToken, fullscreen) }
    val bgPages by rememberUpdatedState(fullscreenInfo.pages)
    val bgCurrentCid by rememberUpdatedState(fullscreenInfo.currentCid)
    val bgPageSelected by rememberUpdatedState(onPageSelected)
    val bgSpeed by rememberUpdatedState(speed)
    DisposableEffect(bgToken, playback, lifecycle) {
        val controls = object : ForegroundPlaybackAttachment.Actions {
            override fun next() {
                val pages = bgPages
                val index = pages.indexOfFirst { it.cid == bgCurrentCid }
                pages.getOrNull(index + 1)?.let(bgPageSelected)
            }

            override fun previous() {
                val pages = bgPages
                val index = pages.indexOfFirst { it.cid == bgCurrentCid }
                if (index > 0) pages.getOrNull(index - 1)?.let(bgPageSelected)
            }

            override fun togglePlayPause() {
                // 播完后 playWhenReady 仍是 true，按它判会变成“再暂停一次”，这里要能重播。
                val tick = playback.refresh()
                if (playbackIntentIsPlaying(tick.ended, tick.playWhenReady)) playback.pause() else playback.play()
            }

            override fun boostStart() {
                if (!playback.refresh().playing) return
                boostSpeed = boostDefaultSpeed()
                playback.setSpeed(boostSpeed)
                boosting = true
            }

            override fun boostEnd() {
                if (!boosting) return
                playback.setSpeed(bgSpeed)
                boosting = false
            }

            override fun seekTo(ms: Long) {
                playback.seekTo(ms)

            }

            override fun exit() {
                playback.pause()
                (host as? Activity)?.finish()
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                background.attach(bgToken, playback, controls)
                background.updateFullscreen(bgToken, bgFullscreen)
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            background.updateFullscreen(bgToken, false)
            background.detach(bgToken)
        }
    }
}

private fun foregroundHost(context: android.content.Context): android.content.Context {
    var host = context
    while (host is android.content.ContextWrapper && host !is Activity) {
        val base = host.baseContext
        if (base === host) break
        host = base
    }
    return host
}
