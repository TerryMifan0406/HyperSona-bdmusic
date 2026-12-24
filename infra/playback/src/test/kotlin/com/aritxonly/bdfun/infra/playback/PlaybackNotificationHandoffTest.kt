package com.aritxonly.bdfun.infra.playback

import android.app.Notification
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.session.MediaSession
import com.aritxonly.bdfun.core.application.BackgroundDiscPlayback
import com.aritxonly.bdfun.core.application.MediaControlsRegistry
import com.aritxonly.bdfun.core.application.PlaybackController
import com.aritxonly.bdfun.core.application.PlaybackPhase
import com.aritxonly.bdfun.core.application.PlaybackSessionState
import com.aritxonly.bdfun.core.application.PlaybackSnapshot
import com.aritxonly.bdfun.core.application.PlaybackSource
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBuild

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class PlaybackNotificationHandoffTest {
    @Test fun leavingVideoPageKeepsNotificationAndShareLinkWhenServiceAlreadyRuns() {
        verifyHandoff(startBeforePageRelease = true)
    }

    @Test fun leavingVideoPageKeepsNotificationWhileServiceStartIsPending() {
        verifyHandoff(startBeforePageRelease = false)
    }

    private fun verifyHandoff(startBeforePageRelease: Boolean) {
        ShadowBuild.setManufacturer("Xiaomi")
        val context = RuntimeEnvironment.getApplication()
        val notifications = shadowOf(context.getSystemService(NotificationManager::class.java))
        val page = MediaPlaybackSession(context, MediaControlsRegistry(), TestReceiver::class.java,
            TestController(), TestTitle, TestAuthor, shareUrl = TestShareUrl)
        val service = Robolectric.buildService(TestService::class.java).create()
        fun startService() = service.get().onStartCommand(Intent(PlaybackForegroundService.ACTION_START), 0, 1)
        fun awaitNotification(): Notification {
            val deadline = System.currentTimeMillis() + 2_000
            while (System.currentTimeMillis() < deadline) {
                notifications.getNotification(PlaybackNotificationArbiter.NOTIFICATION_ID)?.let { return it }
                Thread.sleep(10)
            }
            return notifications.getNotification(PlaybackNotificationArbiter.NOTIFICATION_ID)
                ?: error("通知未发布")
        }
        try {
            val before = awaitNotification()
            assertNotNull(before)
            assertShareUrl(before)
            assertTrue(PlaybackNotificationArbiter.reserveServiceStart())
            if (startBeforePageRelease) startService()

            service.get().playbackState.value = PlaybackSessionState(active = true, detached = true)
            page.release()
            if (!startBeforePageRelease) {
                assertNotNull(awaitNotification())
                startService()
            }

            val foreground = shadowOf(service.get()).lastForegroundNotification
            val published = if (startBeforePageRelease) {
                notifications.getNotification(PlaybackNotificationArbiter.NOTIFICATION_ID)
            } else {
                foreground
            }
            assertEquals(3, published.actions.size)
            assertEquals(before.channelId, published.channelId)
            val token = before.extras.getParcelable(Notification.EXTRA_MEDIA_SESSION, MediaSession.Token::class.java)
            assertNotNull(token)
            assertEquals(token,
                published.extras.getParcelable(Notification.EXTRA_MEDIA_SESSION, MediaSession.Token::class.java))
            assertShareUrl(published)
            assertNull(notifications.getNotification(4401))
        } finally {
            page.release()
            PlaybackNotificationArbiter.stopService(context)
            service.destroy()
        }
    }

    private fun assertShareUrl(notification: Notification) {
        val payload = JSONObject(notification.extras.getString("miui.focus.param.media").orEmpty())
        val share = payload.getJSONObject("param_v2").getJSONObject("param_island").getJSONObject("shareData")
        assertEquals(TestTitle, share.getString("title"))
        assertEquals(TestShareUrl, share.getString("shareContent"))
    }

    class TestReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) = Unit
    }

    class TestService : PlaybackForegroundService() {
        val playbackState = MutableStateFlow(PlaybackSessionState(active = true))
        override val playback: BackgroundDiscPlayback = object : BackgroundDiscPlayback {
            override val state = playbackState
            override val video = null
            override val playbackSnapshot get() = Playing
            override val title get() = TestTitle
            override val author get() = TestAuthor
            override val cover get() = ""
            override val shareUrl get() = TestShareUrl
            override val playing get() = Playing.playing
            override val positionMs get() = Playing.positionMs
            override val durationMs get() = Playing.durationMs
            override fun next() = Unit
            override fun previous() = Unit
            override fun togglePlayPause() = Unit
            override fun exit() = Unit
            override fun boostStart() = Unit
            override fun boostEnd() = Unit
        }
    }

    private class TestController : PlaybackController {
        override val state = MutableStateFlow(Playing)
        override fun refresh() = state.value
        override fun prepare(source: PlaybackSource) = Unit
        override fun play() = Unit
        override fun pause() = Unit
        override fun seekTo(positionMs: Long) = Unit
        override fun setSpeed(speed: Float) = Unit
        override fun acknowledgeEnd() = Unit
        override fun release() = Unit
        override fun addListener(listener: PlaybackController.Listener) = Unit
        override fun removeListener(listener: PlaybackController.Listener) = Unit
    }

    companion object {
        private const val TestTitle = "测试视频"
        private const val TestAuthor = "测试作者"
        private const val TestShareUrl = "https://www.bilibili.com/video/BV1test"
        private val Playing = PlaybackSnapshot(phase = PlaybackPhase.Ready, ready = true,
            playing = true, playWhenReady = true, durationMs = 30_000)
    }
}
