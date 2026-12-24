package com.aritxonly.bdfun.infra.playback

import com.aritxonly.bdfun.core.application.ForegroundMediaSession
import com.aritxonly.bdfun.core.application.MediaControlsRegistry
import com.aritxonly.bdfun.core.application.MediaQueueEntry

import android.app.Notification
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.media.app.NotificationCompat.MediaStyle
import android.support.v4.media.MediaDescriptionCompat
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.application.PlaybackPhase
import com.aritxonly.bdfun.core.application.PlaybackSnapshot
import com.aritxonly.bdfun.core.domain.playbackIntentIsPlaying
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancel
import kotlinx.coroutines.withContext

/**
 * 系统媒体控件：锁屏 / 通知栏 / 蓝牙耳机都能控制播放。
 * 用平台自带的 MediaSessionCompat + MediaStyle 通知，不额外起 Service（播放仍在前台 Activity）。
 */
class MediaPlaybackSession(
    context: Context,
    private val registry: MediaControlsRegistry,
    private val actionReceiver: Class<out BroadcastReceiver>,
    private val playback: PlaybackController,
    title: String,
    artist: String,
    artworkUrl: String? = null,
    shareUrl: String = "",
    private val onQueueSelected: (Int) -> Unit = {},
) : ForegroundMediaSession {
    companion object {
        const val ACTION_TOGGLE = "com.aritxonly.bdfun.MEDIA_TOGGLE"
        const val ACTION_REWIND = "com.aritxonly.bdfun.MEDIA_REWIND"
        const val ACTION_FORWARD = "com.aritxonly.bdfun.MEDIA_FORWARD"
        const val ACTION_PREV = "com.aritxonly.bdfun.MEDIA_PREV"
        const val ACTION_NEXT = "com.aritxonly.bdfun.MEDIA_NEXT"
    }

    private val appContext = context.applicationContext
    private val manager = PlaybackNotificationArbiter.notificationManager(appContext)
    private var title = title
    private var artist = artist
    private var artworkUrl = artworkUrl
    private var shareUrl = shareUrl
    private var islandExtras = xiaomiMediaIslandExtras(title, artist, shareUrl)
    private var lastPlaying: Boolean? = null
    private var released = false
    private var artworkJob: Job? = null
    private var artwork = PlaybackNotificationArbiter.artworkFor(artworkUrl)
    private var lastDuration = 0L
    private var queue: List<MediaQueueEntry> = emptyList()
    private var queueIndex = -1
    /** 通知的 binder 调用偶尔会阻塞近 1 秒，不能压在 compose 的主线程上。 */
    private val notificationExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val scope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.Dispatchers.Main.immediate + kotlinx.coroutines.SupervisorJob(),
    )

    private val session = PlaybackNotificationArbiter.session(appContext)
    private val ownsSession get() = !released && PlaybackNotificationArbiter.pageSession === this
    private val callback = object : MediaSessionCompat.Callback() {
        override fun onPlay() {
            playback.play()
        }

        override fun onPause() {
            playback.pause()
        }

        override fun onSeekTo(pos: Long) {
            playback.seekTo(pos.coerceAtLeast(0L))
        }

        override fun onFastForward() {
            seekBy(10_000)
        }

        override fun onRewind() {
            seekBy(-10_000)
        }

        override fun onSkipToNext() {
            if (queueIndex + 1 in queue.indices) {
                onQueueSelected(queueIndex + 1)
            }
        }

        override fun onSkipToPrevious() {
            if (queueIndex - 1 in queue.indices) {
                onQueueSelected(queueIndex - 1)
            }
        }

        override fun onSkipToQueueItem(id: Long) {
            if (id.toInt() in queue.indices) {
                onQueueSelected(id.toInt())
            }
        }

        override fun onStop() {
            playback.pause()
        }
    }

    init {
        PlaybackNotificationArbiter.createChannel(appContext)
        PlaybackNotificationArbiter.attachPageSession(this)
        if (artwork == null) loadArtwork(artworkUrl)
    }

    internal fun takeControl() {
        registry.attach(this)
        session.setCallback(callback)
        val art = artwork
        val cover = artworkUrl
        if (cover != null && art != null) PlaybackNotificationArbiter.rememberArtwork(cover, art)
        updateMetadata()
        publishQueue()
        lastPlaying = null
        val snapshot = playback.state.value
        if (snapshot.phase != PlaybackPhase.Idle) onPlayerState(snapshot)
    }

    override fun updateMedia(title: String, artist: String, artworkUrl: String?, shareUrl: String) {
        if (released || (this.title == title && this.artist == artist &&
                this.artworkUrl == artworkUrl && this.shareUrl == shareUrl)) return
        val coverChanged = this.artworkUrl != artworkUrl
        this.title = title
        this.artist = artist
        this.shareUrl = shareUrl
        islandExtras = xiaomiMediaIslandExtras(title, artist, shareUrl)
        if (coverChanged) {
            this.artworkUrl = artworkUrl
            artworkJob?.cancel()
            artwork = PlaybackNotificationArbiter.artworkFor(artworkUrl)
            if (artwork == null) loadArtwork(artworkUrl)
        }
        if (!ownsSession) return
        updateMetadata()
        lastPlaying?.let(::notifyState)
    }

    override fun updateQueue(entries: List<MediaQueueEntry>, currentIndex: Int) {
        if (released) return
        queue = entries
        queueIndex = currentIndex
        if (ownsSession) publishQueue()
    }

    private fun publishQueue() {
        val items = queue.mapIndexed { index, entry ->
            MediaSessionCompat.QueueItem(
                MediaDescriptionCompat.Builder()
                    .setMediaId(entry.mediaId)
                    .setTitle(entry.title)
                    .setSubtitle(entry.subtitle)
                    .build(),
                index.toLong(),
            )
        }
        session.setQueue(items)
        session.setQueueTitle("选集")
    }

    /** 异步拉取视频封面，塞进媒体控件与通知。 */
    private fun loadArtwork(url: String?) {
        if (url.isNullOrBlank()) return
        artworkJob = scope.launch {
            val result = runCatching {
                withContext(kotlinx.coroutines.Dispatchers.IO) {
                    coil.Coil.imageLoader(appContext).execute(
                        coil.request.ImageRequest.Builder(appContext)
                            .data(url)
                            .size(512)
                            .allowHardware(false)
                            .build(),
                    )
                }
            }.getOrNull()
            val bitmap = (result as? coil.request.SuccessResult)
                ?.drawable
                ?.let { (it as? android.graphics.drawable.BitmapDrawable)?.bitmap }
            if (bitmap != null && !released && artworkUrl == url) {
                artwork = bitmap
                if (ownsSession) {
                    PlaybackNotificationArbiter.rememberArtwork(url, bitmap)
                    updateMetadata()
                    lastPlaying?.let(::notifyState)
                }
            }
        }
    }

    private fun updateMetadata() {
        val builder = MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, title)
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, artist)
            .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, lastDuration)
        artwork?.let {
            builder.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, it)
            builder.putBitmap(MediaMetadataCompat.METADATA_KEY_ART, it)
            builder.putBitmap(MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON, it)
        }
        session.setMetadata(builder.build())
    }

    override fun toggle() {
        // 播完后 playWhenReady 仍是 true，按它判会变成“再暂停一次”，这里要能重播。
        val tick = playback.refresh()
        if (playbackIntentIsPlaying(tick.ended, tick.playWhenReady)) playback.pause() else playback.play()
    }

    override fun seekBy(deltaMs: Long) {
        val duration = playback.refresh().durationMs.coerceAtLeast(0L)
        val target = (playback.refresh().positionMs + deltaMs).coerceIn(0L, duration)
        playback.seekTo(target)
    }

    override fun next() {
        if (queueIndex + 1 in queue.indices) onQueueSelected(queueIndex + 1)
    }

    override fun previous() {
        if (queueIndex - 1 in queue.indices) onQueueSelected(queueIndex - 1)
    }

    override fun onPlayerState(snapshot: PlaybackSnapshot) {
        if (!ownsSession) return
        val playing = playbackIntentIsPlaying(snapshot.ended, snapshot.playWhenReady)
        if (snapshot.durationMs > 0L && snapshot.durationMs != lastDuration) {
            lastDuration = snapshot.durationMs
            updateMetadata()
        }
        session.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setActions(
                    PlaybackStateCompat.ACTION_PLAY or
                        PlaybackStateCompat.ACTION_PAUSE or
                        PlaybackStateCompat.ACTION_PLAY_PAUSE or
                        PlaybackStateCompat.ACTION_SEEK_TO or
                        PlaybackStateCompat.ACTION_FAST_FORWARD or
                        PlaybackStateCompat.ACTION_REWIND or
                        PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
                        PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
                        PlaybackStateCompat.ACTION_SKIP_TO_QUEUE_ITEM,
                )
                .setState(mediaSessionPlaybackState(snapshot), snapshot.positionMs, snapshot.speed)
                .build(),
        )
        session.isActive = true
        if (lastPlaying != playing) {
            lastPlaying = playing
            notifyState(playing)
        }
    }

    private fun actionIntent(action: String, requestCode: Int): PendingIntent =
        PendingIntent.getBroadcast(
            appContext,
            requestCode,
            Intent(appContext, actionReceiver).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun notifyState(playing: Boolean) {
        if (released) return
        val notification = runCatching { buildStateNotification(playing) }.getOrNull() ?: return
        runCatching {
            notificationExecutor.execute {
                if (released) return@execute
                runCatching { manager.notify(PlaybackNotificationArbiter.NOTIFICATION_ID, notification) }
            }
        }
    }

    /** 保活服务使用页面当前的通知样式和同一个媒体会话。 */
    internal fun currentNotification(): Notification {
        val snapshot = playback.state.value
        return buildStateNotification(playbackIntentIsPlaying(snapshot.ended, snapshot.playWhenReady))
    }

    private fun buildStateNotification(playing: Boolean): Notification {
        val contentIntent = appContext.packageManager
            .getLaunchIntentForPackage(appContext.packageName)
            ?.let {
                PendingIntent.getActivity(
                    appContext,
                    0,
                    it,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            }
        val builder = NotificationCompat.Builder(appContext, PlaybackNotificationArbiter.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText(artist)
            .setContentIntent(contentIntent)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setOngoing(playing)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setLargeIcon(artwork)
            .addAction(
                android.R.drawable.ic_media_previous,
                "上一集",
                actionIntent(ACTION_PREV, 10),
            )
            .addAction(
                android.R.drawable.ic_media_rew,
                "后退 10 秒",
                actionIntent(ACTION_REWIND, 11),
            )
            .addAction(
                if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if (playing) "暂停" else "播放",
                actionIntent(ACTION_TOGGLE, 12),
            )
            .addAction(
                android.R.drawable.ic_media_ff,
                "前进 10 秒",
                actionIntent(ACTION_FORWARD, 13),
            )
            .addAction(
                android.R.drawable.ic_media_next,
                "下一集",
                actionIntent(ACTION_NEXT, 14),
            )
            .setStyle(
                MediaStyle()
                    .setMediaSession(session.sessionToken)
                    .setShowActionsInCompactView(1, 2, 3),
            )
        islandExtras?.let(builder::addExtras)
        return builder.build()
    }

    override fun release() {
        if (released) return
        released = true
        notificationExecutor.shutdownNow()
        scope.cancel()
        registry.detach(this)
        PlaybackNotificationArbiter.releasePageSession(this, appContext)
    }
}
