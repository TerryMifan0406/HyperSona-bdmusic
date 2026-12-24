package com.aritxonly.bdfun.infra.playback

import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import androidx.media3.common.MediaItem
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.aritxonly.bdfun.core.domain.LivePlayback

/**
 * 直播播放器。
 *
 * 拉流请求必须自带和网页一致的 Referer / UA / Cookie：B 站直播 CDN 会按 Referer 校验，
 * ExoPlayer 默认的 `ExoPlayerLib/…` UA 也会被部分节点拒绝，表现就是有地址但一直黑屏。
 *
 * 另外挂一个平台 MediaSession，把播放/暂停暴露给系统媒体控件（锁屏、蓝牙耳机、
 * 通知栏媒体面板）。直播没有进度可拖，所以只上报播放/暂停/停止三种动作。
 */
class Media3LivePlayback(
    context: Context,
    private val layoutId: Int,
    cookie: String = "",
) : LivePlayback {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val httpDataSource = DefaultHttpDataSource.Factory()
        .setUserAgent(LIVE_UA)
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(15_000)
        .setReadTimeoutMs(15_000)
        .setDefaultRequestProperties(
            buildMap {
                put("Referer", "https://live.bilibili.com/")
                put("Origin", "https://live.bilibili.com")
                if (cookie.isNotBlank()) put("Cookie", cookie)
            },
        )

    private val player = ExoPlayer.Builder(appContext)
        .setMediaSourceFactory(
            DefaultMediaSourceFactory(
                DefaultDataSource.Factory(appContext, httpDataSource),
            ),
        )
        .build()
        .apply { playWhenReady = true }

    private var controlsEnabled = false
    private var commandListener: ((Boolean) -> Unit)? = null

    private val mediaSession = MediaSession(appContext, "bdFunLive").apply {
        setCallback(object : MediaSession.Callback() {
            override fun onPlay() {
                player.play()
                publishState()
                notifyCommand(true)
            }

            override fun onPause() {
                player.pause()
                publishState()
                notifyCommand(false)
            }

            override fun onStop() {
                player.pause()
                publishState()
                notifyCommand(false)
            }
        })
    }

    override fun prepare(url: String) {
        player.setMediaItem(MediaItem.fromUri(url))
        player.prepare()
        player.play()
        publishState()
    }

    override fun play() {
        player.play()
        publishState()
    }

    override fun pause() {
        player.pause()
        publishState()
    }

    override fun release() {
        mediaSession.isActive = false
        mediaSession.release()
        commandListener = null
        player.release()
    }

    override fun updateMediaMetadata(title: String, artist: String, artworkUrl: String?) {
        val metadata = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
            .apply {
                if (!artworkUrl.isNullOrBlank()) {
                    putString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI, artworkUrl)
                    putString(MediaMetadata.METADATA_KEY_ART_URI, artworkUrl)
                }
            }
            .build()
        mediaSession.setMetadata(metadata)
    }

    override fun setMediaControlsEnabled(enabled: Boolean) {
        controlsEnabled = enabled
        mediaSession.isActive = enabled
        if (enabled) publishState()
    }

    override fun setPlaybackCommandListener(listener: ((Boolean) -> Unit)?) {
        commandListener = listener
    }

    /** 直播没有进度，position 只上报 0；playing 决定图标是播放还是暂停。 */
    private fun publishState() {
        if (!controlsEnabled) return
        val playing = player.playWhenReady
        val state = if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED
        mediaSession.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
                        PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP,
                )
                .setState(state, 0L, if (playing) 1f else 0f)
                .build(),
        )
    }

    /** 媒体键回调在 binder 线程，改 UI 状态必须切回主线程。 */
    private fun notifyCommand(playing: Boolean) {
        val listener = commandListener ?: return
        mainHandler.post { listener(playing) }
    }

    fun createView(context: Context): View = (LayoutInflater.from(context).inflate(layoutId, null) as PlayerView).apply {
        useController = false
        setShutterBackgroundColor(android.graphics.Color.BLACK)
        this.player = this@Media3LivePlayback.player
    }

    fun bindView(view: View) { (view as PlayerView).player = player }
    fun releaseView(view: View) { (view as PlayerView).player = null }

    private companion object {
        const val LIVE_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/140.0.0.0 Safari/537.36"
    }
}
