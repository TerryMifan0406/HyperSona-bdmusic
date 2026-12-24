package com.aritxonly.bdfun.infra.playback

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.support.v4.media.session.MediaSessionCompat
import java.lang.ref.WeakReference

/** 主线程上管理通知所有者。页面交给保活服务时，系统继续看到同一条通知和同一个会话。 */
internal object PlaybackNotificationArbiter {
    const val CHANNEL_ID = "teak_playback"
    const val NOTIFICATION_ID = 4201

    private val pages = mutableListOf<WeakReference<MediaPlaybackSession>>()
    val pageSession: MediaPlaybackSession? get() = pages.lastOrNull()?.get()
    private var session: MediaSessionCompat? = null
    private var artwork: Pair<String, android.graphics.Bitmap>? = null
    private var startPending = false
    private var service: PlaybackForegroundService? = null

    fun session(context: Context): MediaSessionCompat =
        session ?: MediaSessionCompat(context.applicationContext, "TeakBili").also { session = it }

    fun artworkFor(url: String?) = artwork?.takeIf { it.first == url }?.second

    fun rememberArtwork(url: String, bitmap: android.graphics.Bitmap) {
        artwork = url to bitmap
    }

    fun notificationManager(context: Context): NotificationManager =
        requireNotNull(context.getSystemService(NotificationManager::class.java))

    fun createChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL_ID, "播放控制", NotificationManager.IMPORTANCE_LOW).apply {
            description = "视频播放的媒体控制"
            setShowBadge(false)
        }
        notificationManager(context).createNotificationChannel(channel)
    }

    fun attachPageSession(page: MediaPlaybackSession) {
        pages.removeAll { it.get() == null || it.get() === page }
        pages += WeakReference(page)
        service?.onPageAttached()
        page.takeControl()
    }

    fun releasePageSession(page: MediaPlaybackSession, context: Context) {
        val wasOwner = pageSession === page
        pages.removeAll { it.get() == null || it.get() === page }
        if (!wasOwner) return
        val next = pageSession
        when {
            next != null -> next.takeControl()
            service != null -> service?.onPageReleased()
            else -> {
                session?.setCallback(null)
                releaseIfUnused(context)
            }
        }
    }

    fun reserveServiceStart(): Boolean {
        if (startPending || service != null) return false
        startPending = true
        return true
    }

    fun attachService(owner: PlaybackForegroundService) {
        startPending = false
        service = owner
    }

    /** 返回 true 表示系统仍在排队启动服务，需要撤销这个请求。 */
    fun stopService(context: Context): Boolean {
        val pending = startPending
        startPending = false
        service?.stopPlaybackForeground()
        releaseIfUnused(context)
        return pending
    }

    fun detachService(owner: PlaybackForegroundService) {
        if (service !== owner) return
        service = null
        releaseIfUnused(owner)
    }

    private fun releaseIfUnused(context: Context) {
        if (pageSession != null || service != null || startPending) return
        val current = session ?: return
        session = null
        artwork = null
        current.release()
        notificationManager(context).cancel(NOTIFICATION_ID)
    }
}
