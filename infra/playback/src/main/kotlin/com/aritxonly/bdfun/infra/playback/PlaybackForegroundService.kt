package com.aritxonly.bdfun.infra.playback

import com.aritxonly.bdfun.core.application.BackgroundDiscPlayback
import com.aritxonly.bdfun.core.application.PlaybackSnapshot
import com.aritxonly.bdfun.core.domain.playbackIntentIsPlaying

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.graphics.Bitmap
import android.os.IBinder
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.media.app.NotificationCompat.MediaStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 后台播放保活：只负责前台通知和进程存活，真正的 ExoPlayer 仍由 [playback] 持有。
 * 这样退出视频页后系统还能正常播一镜到底收尾动画，声音也不会断。
 */
abstract class PlaybackForegroundService : Service() {
    protected abstract val playback: BackgroundDiscPlayback

    companion object {
        const val ACTION_START = "com.aritxonly.bdfun.BG_PLAYBACK_START"
        const val ACTION_TOGGLE = "com.aritxonly.bdfun.BG_PLAYBACK_TOGGLE"
        const val ACTION_PREV = "com.aritxonly.bdfun.BG_PLAYBACK_PREV"
        const val ACTION_NEXT = "com.aritxonly.bdfun.BG_PLAYBACK_NEXT"
        const val ACTION_STOP = "com.aritxonly.bdfun.BG_PLAYBACK_STOP"
    }

    private data class NotificationContent(
        val title: String, val artist: String, val url: String, val playing: Boolean, val art: Bitmap?,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var sessionObserver: Job? = null
    private var foreground = false
    private var boundToBackground = false
    private var lastContent: NotificationContent? = null
    private var metadataDuration = 0L
    private var artUrl: String? = null
    private var artBitmap: Bitmap? = null

    private val callback = object : MediaSessionCompat.Callback() {
        override fun onPlay() {
            // 播完后 playWhenReady 仍是 true，只看它会漏掉「点播放重播」。
            val tick = playback.playbackSnapshot
            if (!playbackIntentIsPlaying(tick.ended, tick.playWhenReady)) playback.togglePlayPause()
        }

        override fun onPause() {
            // 播完时并不在播，按暂停键不该触发重播。
            val tick = playback.playbackSnapshot
            if (playbackIntentIsPlaying(tick.ended, tick.playWhenReady)) playback.togglePlayPause()
        }

        override fun onSkipToNext() {
            playback.next()
        }

        override fun onSkipToPrevious() {
            playback.previous()
        }

        override fun onStop() {
            playback.exit()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        PlaybackNotificationArbiter.attachService(this)
        when (intent?.action) {
            ACTION_TOGGLE -> playback.togglePlayPause()
            ACTION_PREV -> playback.previous()
            ACTION_NEXT -> playback.next()
            ACTION_STOP -> {
                playback.exit()
                stopPlaybackForeground()
                return START_NOT_STICKY
            }
        }
        val page = PlaybackNotificationArbiter.pageSession
        if (page == null && !playback.state.value.detached) {
            stopPlaybackForeground()
            return START_NOT_STICKY
        }
        if (!foreground) {
            PlaybackNotificationArbiter.createChannel(this)
            val notification = page?.currentNotification() ?: backgroundNotification()
            startForeground(PlaybackNotificationArbiter.NOTIFICATION_ID, notification)
            foreground = true
        } else if (page == null) {
            refreshBackgroundNotification()
        }
        if (sessionObserver == null) {
            sessionObserver = scope.launch {
                // 后台播放器已定期发布进度，通知复用快照，避免再次读取解码器和生成状态。
                playback.state.collect { session ->
                    if (session.detached) refreshBackgroundNotification(session.playback)
                }
            }
        }
        return START_NOT_STICKY
    }

    internal fun onPageReleased() {
        if (playback.state.value.detached) {
            refreshBackgroundNotification()
        } else {
            PlaybackNotificationArbiter.session(this).setCallback(null)
        }
    }

    private fun refreshBackgroundNotification(published: PlaybackSnapshot? = null) {
        if (!foreground || PlaybackNotificationArbiter.pageSession != null || !playback.state.value.detached) return
        val previous = lastContent
        val wasBackground = boundToBackground
        val snapshot = published ?: playback.playbackSnapshot
        val content = notificationContent(snapshot)
        bindBackgroundControls()
        updateNotificationSession(content, snapshot)
        if (!wasBackground || content != previous) {
            PlaybackNotificationArbiter.notificationManager(this)
                .notify(PlaybackNotificationArbiter.NOTIFICATION_ID, buildNotification(content))
        }
    }

    internal fun onPageAttached() {
        boundToBackground = false
        lastContent = null
    }

    /** 页面还在时保留它的通知，回到视频页不会经历一次撤掉再发。 */
    internal fun stopPlaybackForeground() {
        removeForeground()
        PlaybackNotificationArbiter.detachService(this)
        stopSelf()
    }

    private fun removeForeground() {
        sessionObserver?.cancel()
        sessionObserver = null
        if (!foreground) return
        foreground = false
        val page = PlaybackNotificationArbiter.pageSession
        stopForeground(if (page != null) STOP_FOREGROUND_DETACH else STOP_FOREGROUND_REMOVE)
    }

    override fun onDestroy() {
        removeForeground()
        scope.cancel()
        PlaybackNotificationArbiter.detachService(this)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /** 前后台均提交完整原图，由系统媒体面板决定显示形状。 */
    private fun ensureArtwork(url: String) {
        if (url == artUrl) return
        artUrl = url
        artBitmap = PlaybackNotificationArbiter.artworkFor(url)
        if (url.isBlank() || artBitmap != null) return
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    coil.Coil.imageLoader(this@PlaybackForegroundService).execute(
                        coil.request.ImageRequest.Builder(this@PlaybackForegroundService)
                            .data(url)
                            .size(512)
                            .allowHardware(false)
                            .build(),
                    )
                }
            }.getOrNull()
            val bitmap = ((result as? coil.request.SuccessResult)?.drawable
                as? android.graphics.drawable.BitmapDrawable)?.bitmap ?: return@launch
            if (artUrl != url) return@launch
            artBitmap = bitmap
            if (PlaybackNotificationArbiter.pageSession == null && playback.cover == url) {
                PlaybackNotificationArbiter.rememberArtwork(url, bitmap)
            }
            refreshBackgroundNotification()
        }
    }

    private fun notificationContent(snapshot: PlaybackSnapshot): NotificationContent {
        ensureArtwork(playback.cover)
        return NotificationContent(
            playback.title.ifBlank { "正在播放" },
            playback.author.ifBlank { "bdFun" },
            playback.shareUrl,
            playbackIntentIsPlaying(snapshot.ended, snapshot.playWhenReady),
            artBitmap,
        )
    }

    private fun backgroundNotification(): Notification {
        val snapshot = playback.playbackSnapshot
        val content = notificationContent(snapshot)
        bindBackgroundControls()
        updateNotificationSession(content, snapshot)
        return buildNotification(content)
    }

    private fun bindBackgroundControls() {
        if (boundToBackground) return
        val session = PlaybackNotificationArbiter.session(this)
        session.setCallback(callback)
        session.setQueue(null)
        session.setQueueTitle(null)
        boundToBackground = true
    }

    private fun buildNotification(content: NotificationContent): Notification {
        val openIntent = packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(
                this,
                0,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
        val playing = content.playing
        val action = { name: String, code: Int ->
            PendingIntent.getService(
                this,
                code,
                Intent(this, javaClass).setAction(name),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        val builder = NotificationCompat.Builder(this, PlaybackNotificationArbiter.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(content.title)
            .setContentText(content.artist)
            .setLargeIcon(content.art)
            .setContentIntent(openIntent)
            .setDeleteIntent(action(ACTION_STOP, 13))
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setOngoing(playing)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(
                android.R.drawable.ic_media_previous,
                "上一集",
                action(ACTION_PREV, 10),
            )
            .addAction(
                if (playing) {
                    android.R.drawable.ic_media_pause
                } else {
                    android.R.drawable.ic_media_play
                },
                if (playing) "暂停" else "播放",
                action(ACTION_TOGGLE, 11),
            )
            .addAction(
                android.R.drawable.ic_media_next,
                "下一集",
                action(ACTION_NEXT, 12),
            )
            .setStyle(
                MediaStyle()
                    .setMediaSession(PlaybackNotificationArbiter.session(this).sessionToken)
                    .setShowActionsInCompactView(0, 1, 2),
            )
        xiaomiMediaIslandExtras(content.title, content.artist, content.url)?.let(builder::addExtras)
        return builder.build()
    }

    private fun updateNotificationSession(content: NotificationContent, snapshot: PlaybackSnapshot) {
        val session = PlaybackNotificationArbiter.session(this)
        val previous = lastContent
        if (previous?.title != content.title || previous.artist != content.artist ||
            previous.art != content.art || metadataDuration != snapshot.durationMs
        ) {
            metadataDuration = snapshot.durationMs
            val metadata = MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, content.title)
                .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, content.artist)
                .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, snapshot.durationMs)
            content.art?.let {
                metadata.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, it)
                metadata.putBitmap(MediaMetadataCompat.METADATA_KEY_ART, it)
                metadata.putBitmap(MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON, it)
            }
            session.setMetadata(metadata.build())
        }
        lastContent = content
        session.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setActions(
                    PlaybackStateCompat.ACTION_PLAY or
                        PlaybackStateCompat.ACTION_PAUSE or
                        PlaybackStateCompat.ACTION_PLAY_PAUSE or
                        PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
                        PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
                        PlaybackStateCompat.ACTION_SEEK_TO or
                        PlaybackStateCompat.ACTION_STOP,
                )
                .setState(mediaSessionPlaybackState(snapshot), snapshot.positionMs, snapshot.speed)
                .build(),
        )
        session.isActive = true
    }
}
