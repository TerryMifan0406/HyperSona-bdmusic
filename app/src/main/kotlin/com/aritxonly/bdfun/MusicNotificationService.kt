package com.aritxonly.bdfun

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.media.app.NotificationCompat.MediaStyle
import com.aritxonly.bdfun.account.MusicPlayback
import com.aritxonly.bdfun.account.MusicPlaybackState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext

/** MediaSession and foreground notification for the app-scoped music player. */
class MusicNotificationService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var session: MediaSessionCompat
    private var lastNotificationKey: String? = null
    private var lastMetadataKey: String? = null
    private var artwork: Bitmap? = null
    private var artworkTrackKey: String? = null
    private var artworkJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, "音乐播放", NotificationManager.IMPORTANCE_LOW),
            )
        }
        session = MediaSessionCompat(this, "bdFun-Music").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() = MusicPlayback.play()
                override fun onPause() = MusicPlayback.pause()
                override fun onSkipToNext() = MusicPlayback.next()
                override fun onSkipToPrevious() = MusicPlayback.previous()
                override fun onSeekTo(pos: Long) = MusicPlayback.seek(pos)
                override fun onStop() { MusicPlayback.pause(); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
            })
            isActive = true
        }
        startForeground(NOTIFICATION_ID, buildNotification("正在准备播放", "HyperSona", false))
        // 播放器页面销毁后不再有 syncPosition 调用；由前台服务驱动进度，保证 MediaSession
        // 的 position / speed 始终新鲜，外部歌词插件才能按时间轴滚动歌词。
        scope.launch {
            while (true) {
                delay(500)
                if (MusicPlayback.state.value.playing) MusicPlayback.syncPosition()
            }
        }
        scope.launch {
            MusicPlayback.state.collect { state ->
                val item = state.current ?: return@collect
                val track = item.track
                val trackKey = "${item.provider.name}:${track.id}"
                if (trackKey != artworkTrackKey) {
                    artworkTrackKey = trackKey
                    artwork = null
                    artworkJob?.cancel()
                    artworkJob = scope.launch {
                        val loaded = withContext(Dispatchers.IO) {
                            runCatching {
                                val url = track.coverUrl?.takeIf(String::isNotBlank) ?: return@runCatching null
                                val connection = java.net.URL(url).openConnection().apply {
                                    connectTimeout = 6_000
                                    readTimeout = 8_000
                                    setRequestProperty("User-Agent", "Mozilla/5.0")
                                }
                                connection.getInputStream().use { stream -> BitmapFactory.decodeStream(stream) }
                            }.getOrNull()
                        }
                        if (artworkTrackKey == trackKey && loaded != null) {
                            artwork = loaded
                            // 封面往往比歌词晚返回；必须使用最新状态，不能用启动下载时捕获的旧 lyricInfo。
                            val latest = MusicPlayback.state.value
                            applyMetadata(latest, force = true)
                            getSystemService(NotificationManager::class.java).notify(
                                NOTIFICATION_ID,
                                buildNotification(track.title, track.artist, latest.playing),
                            )
                        }
                    }
                }
                applyMetadata(state)
                session.setPlaybackState(PlaybackStateCompat.Builder()
                    .setActions(PlaybackStateCompat.ACTION_PLAY or PlaybackStateCompat.ACTION_PAUSE or
                        PlaybackStateCompat.ACTION_PLAY_PAUSE or PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
                        PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or PlaybackStateCompat.ACTION_SEEK_TO or
                        PlaybackStateCompat.ACTION_STOP)
                    .setState(if (state.playing) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED,
                        state.positionMs, if (state.playing) 1f else 0f)
                    .build())
                val key = listOf(trackKey, track.title, track.artist, state.playing.toString(), state.lyricInfo).joinToString("\u0000")
                if (key != lastNotificationKey) {
                    lastNotificationKey = key
                    getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID,
                        buildNotification(track.title, track.artist, state.playing))
                }
            }
        }
    }

    /** MediaMetadata 只在歌曲/歌词/封面变化时提交，避免进度刷新导致插件反复重读元数据。 */
    private fun applyMetadata(state: MusicPlaybackState, force: Boolean = false) {
        val item = state.current ?: return
        val track = item.track
        val mediaId = "${item.provider.name}:${track.id}"
        val signature = listOf(
            mediaId, track.title, track.artist, track.album, state.durationMs.toString(),
            state.lyricInfo, if (artwork != null) "artwork" else "",
        ).joinToString("\u0000")
        if (!force && signature == lastMetadataKey) return
        lastMetadataKey = signature
        val metadata = MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_MEDIA_ID, mediaId)
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, track.title)
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, track.artist)
            .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, track.album)
            .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, state.durationMs)
            .putString("lyricInfo", state.lyricInfo)
            .putString("android.media.metadata.LYRIC", state.lyricInfo)
            .apply { artwork?.let { putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, it) } }
            .build()
        session.setMetadata(metadata)
        session.setExtras(Bundle().apply { putString("lyricInfo", state.lyricInfo) })
    }

    private fun buildNotification(title: String, artist: String, playing: Boolean) =
        NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title).setContentText(artist)
            .setLargeIcon(artwork)
            .setContentIntent(packageManager.getLaunchIntentForPackage(packageName)?.let {
                PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            })
            .setOnlyAlertOnce(true).setShowWhen(false).setOngoing(playing)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(android.R.drawable.ic_media_previous, "上一首", action(ACTION_PREVIOUS, 1))
            .addAction(if (playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if (playing) "暂停" else "播放", action(ACTION_TOGGLE, 2))
            .addAction(android.R.drawable.ic_media_next, "下一首", action(ACTION_NEXT, 3))
            .setStyle(MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(0, 1, 2))
            .build()

    private fun action(name: String, id: Int) = PendingIntent.getService(this, id,
        Intent(this, javaClass).setAction(name), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE -> MusicPlayback.toggle()
            ACTION_PREVIOUS -> MusicPlayback.previous()
            ACTION_NEXT -> MusicPlayback.next()
            ACTION_STOP -> { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); return START_NOT_STICKY }
        }
        return START_STICKY
    }

    override fun onDestroy() { artworkJob?.cancel(); session.isActive = false; session.release(); scope.cancel(); super.onDestroy() }
    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL = "bdfun.music.playback"
        private const val NOTIFICATION_ID = 410
        private const val ACTION_TOGGLE = "com.aritxonly.bdfun.music.TOGGLE"
        private const val ACTION_PREVIOUS = "com.aritxonly.bdfun.music.PREVIOUS"
        private const val ACTION_NEXT = "com.aritxonly.bdfun.music.NEXT"
        private const val ACTION_STOP = "com.aritxonly.bdfun.music.STOP"
    }
}
