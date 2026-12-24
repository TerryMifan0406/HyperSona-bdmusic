package com.aritxonly.bdfun

import com.aritxonly.bdfun.navigation.readRouteIntent
import com.aritxonly.bdfun.navigation.finishForMissingRoute
import com.aritxonly.bdfun.navigateToVideo
import com.aritxonly.bdfun.playback.applyVideoExitPlayback
import com.aritxonly.bdfun.playback.tryEnterBackgroundPip
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import com.aritxonly.bdfun.input.setContent
import androidx.lifecycle.lifecycleScope
import com.aritxonly.bdfun.ui.LocalVideoPageState
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/** 视频详情：独立 Activity；评论页留在本 Activity 内，避免播放器被销毁。 */
open class VideoActivity : VendorTransitionActivity() {
    override val managesOrientationOnConfigurationChange = true
    internal val browsing by viewModels<com.aritxonly.bdfun.ui.VideoBrowsingViewModel>()
    private val pageState by lazy { AppGraph.videoPageState(lifecycleScope) }
    private val VideoPageBus get() = pageState
    private val PlayerUiState get() = pageState.playerUi
    private val VideoOrientationLock get() = pageState.orientation


    // ---- 自己监听传感器决定横竖屏 ----
    private var splitSystemBars = false
    private val windowState = com.aritxonly.bdfun.ui.VideoActivityWindowStateHolder()
    private var pipMode by windowState.pipMode

    private fun syncVideoSystemBars(split: Boolean = splitSystemBars) {
        splitSystemBars = split
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
            .isAppearanceLightStatusBars = split && !usesDarkPageTheme()
    }

    private var orientationListener: android.view.OrientationEventListener? = null
    private var pendingLandscape: Boolean? = null
    private var pendingSince = 0L

    /**
     * 系统方向锁的缓存值。
     *
     * 传感器回调一秒十几次，每次都 `Settings.System.getInt` 是一次跨进程查询，
     * 这个开销**不能忽略**；所以改成 ContentObserver：值变化时才重新读，
     * 回调里只做一次布尔读取。
     */
    private var rotationLockedCached = false
    private var rotationLockObserver: android.database.ContentObserver? = null

    private fun readSystemRotationLocked(): Boolean = runCatching {
        Settings.System.getInt(
            contentResolver,
            Settings.System.ACCELEROMETER_ROTATION,
            1,
        ) == 0
    }.getOrDefault(false)

    private fun startRotationLockObserver() {
        if (rotationLockObserver != null) return
        val observer = object : android.database.ContentObserver(
            android.os.Handler(android.os.Looper.getMainLooper()),
        ) {
            override fun onChange(selfChange: Boolean) {
                rotationLockedCached = readSystemRotationLocked()
            }
        }
        rotationLockObserver = observer
        runCatching {
            contentResolver.registerContentObserver(
                Settings.System.getUriFor(Settings.System.ACCELEROMETER_ROTATION),
                false,
                observer,
            )
        }
    }

    private fun stopRotationLockObserver() {
        rotationLockObserver?.let { runCatching { contentResolver.unregisterContentObserver(it) } }
        rotationLockObserver = null
    }

    /** 系统是否锁定了方向（下拉快捷开关里的「方向锁定」/ 设置里的「自动旋转屏幕」关闭）。 */
    private fun systemRotationLocked(): Boolean = rotationLockedCached

    private fun autoRotateAllowed(): Boolean =
        AppGraph.settings.autoRotate && !systemRotationLocked()

    /** 上一次真正生效的设备姿态（0 竖屏 / 1 横屏）：只有姿态真的翻转才驱动转屏。 */
    private var lastQuadrant: Int = -1

    /** 是不是我们刚为了「转屏进全屏」写下的横屏朝向：Compose 置上 fullscreen 之前不要被 idle 锁回去。 */
    private fun autoLandscapePending(): Boolean =
        !PlayerUiState.fullscreen &&
            requestedOrientation == ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE

    private fun startOrientationTracking() {
        if (orientationListener != null) return
        startRotationLockObserver()
        lastQuadrant = if (
            resources.configuration.orientation ==
            android.content.res.Configuration.ORIENTATION_LANDSCAPE
        ) 1 else 0
        orientationListener = object : android.view.OrientationEventListener(
            this,
            android.hardware.SensorManager.SENSOR_DELAY_UI,
        ) {
            override fun onOrientationChanged(orientation: Int) {
                if (orientation == ORIENTATION_UNKNOWN) return
                // 判定：横屏要转到离水平 12° 以内（比上一版 18° 更严格）
                val landscape = orientation in 78..102 || orientation in 258..282
                val portrait =
                    orientation in 0..24 || orientation in 156..204 || orientation in 336..359
                val quadrant = when {
                    landscape -> 1
                    portrait -> 0
                    else -> return
                }
                // 姿态没变就不动：这样「竖屏时点全屏按钮」不会被传感器立刻扳回竖屏，
                // 也避免每次回调都去读设置 / 方向锁。
                if (quadrant == lastQuadrant) {
                    pendingLandscape = null
                    return
                }
                // 每次真正翻姿态都重新读设置：用户可能中途打开 / 关闭了自动旋转或方向锁定。
                val wanted = com.aritxonly.bdfun.core.domain.rotationTargetForPose(
                    landscape = quadrant == 1,
                    fullscreen = PlayerUiState.fullscreen,
                    smallestWidthDp = resources.configuration.smallestScreenWidthDp,
                    autoRotate = autoRotateAllowed(),
                    orientationLocked = VideoOrientationLock.locked,
                )
                if (wanted == null) {
                    pendingLandscape = null
                    return
                }
                val target = quadrant == 1
                if (pendingLandscape != target) {
                    pendingLandscape = target
                    pendingSince = System.currentTimeMillis()
                    return
                }
                // 姿态稳定保持 220ms 就转屏：再长会让「手机转过去 App 半天不跟」
                if (System.currentTimeMillis() - pendingSince < 220) return
                lastQuadrant = quadrant
                val requested = when (wanted) {
                    com.aritxonly.bdfun.core.domain.VideoRotationTarget.Landscape ->
                        ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                    com.aritxonly.bdfun.core.domain.VideoRotationTarget.Portrait ->
                        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                }
                if (requestedOrientation != requested) {
                    if (BuildConfig.DEBUG) {
                        android.util.Log.d(
                            "ROTDBG",
                            "apply requestedOrientation=$requested (angle=$orientation)",
                        )
                    }
                    requestedOrientation = requested
                }
            }
        }.also { it.enable() }
        if (BuildConfig.DEBUG) {
            android.util.Log.d("ROTDBG", "orientation listener enabled")
        }
    }

    private fun stopOrientationTracking() {
        orientationListener?.disable()
        orientationListener = null
        pendingLandscape = null
        stopRotationLockObserver()
    }

    override fun onResume() {
        VideoPageBus.pauseOtherPages(this)
        super.onResume()
        // 从后台/相关推荐返回：只有此前是自动暂停的才续播，用户手动暂停不会被恢复。
        VideoPageBus.resumeIfPending()
        com.aritxonly.bdfun.ui.BackgroundPlayback.stopKeepAlive()
        // Split panes use the page theme under system bars; stacked/fullscreen video uses light icons.
        runCatching {
            syncVideoSystemBars()
        }
        // 回前台重新读一次系统方向锁（用户可能刚在快捷开关里改过）；之后交给 ContentObserver。
        rotationLockedCached = readSystemRotationLocked()
        if (!PlayerUiState.fullscreen && !autoLandscapePending()) applyIdleOrientation()
        if (autoRotateAllowed()) {
            startOrientationTracking()
        } else {
            stopOrientationTracking()

        }
    }

    override fun onPause() {
        // 在窗口仍可见的 onPause 启动，避免等 onStop 后触发后台启动限制。
        val background = com.aritxonly.bdfun.ui.BackgroundPlayback
        val playback = background.state.value
        if (com.aritxonly.bdfun.core.domain.shouldKeepPlaybackAlive(
                AppGraph.settings.backgroundPlay, playback.active, playback.playback.playWhenReady)) {
            background.startKeepAlive(this)
        }
        super.onPause()
        stopOrientationTracking()
    }

    /** 退出视频：若设置选择「画中画」，先进入系统画中画；否则正常关闭并交给唱片。 */
    private fun exitVideoPage() = applyVideoExitPlayback { VideoPageBus.pauseFor(this) }

    /** 后台播放开启「默认画中画」时，用户离开 App 自动进画中画；退出视频页不触发。 */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        tryEnterBackgroundPip()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pipMode = isInPictureInPictureMode
        val pages = AppGraph.pictureInPicturePages
        if (isInPictureInPictureMode) {
            pages.enter(this) { closePictureInPicturePage(removeTask = false) }
            return
        }
        pages.exit(this)
        // 离开画中画时页面已 stop：用户点了小窗的关闭（展开回全屏时页面仍是 STARTED）。
        // 关闭小窗应当停止播放并移除小窗所在的独立任务，而不是让它在后台继续响。
        if (lifecycle.currentState == androidx.lifecycle.Lifecycle.State.CREATED) {
            closePictureInPicturePage(removeTask = true)
        }
    }

    /**
     * 关闭画中画页面：先取消离开时登记的唱片交接并暂停，再结束页面。
     * 不取消交接的话，页面销毁时播放器会被交给唱片，声音继续（关闭小窗后仍在播 / 与新视频叠在一起）。
     * 被新视频页替换时只 finish：新页面可能与它同任务，不能连任务一起移除。
     */
    private fun closePictureInPicturePage(removeTask: Boolean) {
        if (isFinishing || isDestroyed) return
        com.aritxonly.bdfun.ui.BackgroundPlayback.cancelHandOff()
        VideoPageBus.pauseFor(this)
        if (removeTask) finishAndRemoveTask() else finish()
    }

    override fun onStop() {
        // 不可见不等于退出视频页；Home、锁屏与隐藏画中画由后台播放设置控制。
        if (com.aritxonly.bdfun.core.domain.shouldPauseForVideoPageExit(
                !AppGraph.settings.continueAfterVideoExit,
                isFinishing, isChangingConfigurations)) {
            com.aritxonly.bdfun.ui.BackgroundPlayback.cancelHandOff()
            VideoPageBus.pauseFor(this)
        }
        super.onStop()
    }

    override fun onDestroy() {
        if (isFinishing) discardTransitionParents()
        AppGraph.pictureInPicturePages.exit(this)
        // 会话内切片保留视频缓存，退出页面时关闭当前缓存句柄。
        pageState.readCache.close(if (isFinishing) VideoPageBus.currentBvid else null)
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            // 从评论/空间等页面返回或转场结束时，补一次图标明暗同步。
            runCatching {
                syncVideoSystemBars()
            }
        }
    }

    override fun onFoldPostureChanged() {
        if (!PlayerUiState.fullscreen && !autoLandscapePending()) applyIdleOrientation()
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        // 刚为「转屏进全屏」请求的横屏：Compose 侧会在这一帧把 fullscreen 置上，
        // 不能在这里又用 idle 竖屏把它锁回去（否则转过去立刻弹回，看起来就是"转不动"）。
        if (!PlayerUiState.fullscreen && !autoLandscapePending()) applyIdleOrientation(newConfig)
        if (BuildConfig.DEBUG) {
            android.util.Log.d(
                "ROTDBG",
                "onConfigChanged orientation=${newConfig.orientation} rotation=${display?.rotation} " +
                    "size=${resources.displayMetrics.widthPixels}x${resources.displayMetrics.heightPixels} " +
                    "reqOri=$requestedOrientation",
            )
        }
    }

    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        VideoBrowsingHandoff.consume(intent)?.let {
            browsing.stateHolder.restore(it.snapshot)
            browsing.transitionParent = it.transitionParent
            browsing.transitionChildKey = it.snapshot.current?.key
        }
        // 任何方式新开视频页，都先停掉后台播放器，避免两路声音。
        com.aritxonly.bdfun.ui.BackgroundPlayback.stopDetached()
        // 同理：旧视频页若还在画中画小窗里，新视频页打开时把它关掉。
        AppGraph.pictureInPicturePages.closeOthers(this)
        applyVideoEdgeToEdge()
        if (android.os.Build.VERSION.SDK_INT >= 33 && !AppGraph.settings.notifAsked) {
            val granted = checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
            if (!granted) {
                AppGraph.settings.notifAsked = true
                runCatching {
                    requestPermissions(
                        arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
                        1001,
                    )
                }
            }
        }
        val isLoggedIn = AppGraph.loginStatus::isLoggedIn
        val settings = AppGraph.settings
        val route = readRouteIntent(intent) as? com.aritxonly.bdfun.core.navigation.Route.Video
        val requestedBvid = route?.bvid?.takeIf { it.isNotBlank() } ?: intent?.getStringExtra("bvid")
        val requestedAid = route?.aid ?: intent?.getLongExtra("aid", 0L) ?: 0L
        if (this !is PortraitFeedActivity && route?.snapshot == null && requestedBvid.isNullOrBlank() && requestedAid <= 0L) {
            finishForMissingRoute("视频标识")
            return
        }
        setContent {
            com.aritxonly.bdfun.ui.PhotoViewerRoot(animationsEnabled = settings.animationsEnabled) {
            val morphMenu = androidx.compose.runtime.remember {
                com.aritxonly.teakui.navigation.TeakMorphMenuController()
            }
            // 相关推荐复用搜索结果的视频行，也走同一套省略号/长按形变菜单。
            // 处理器必须在 LocalTeakMorphMenu 提供之后创建，否则读不到宿主、省略号不会出现。
            androidx.compose.runtime.CompositionLocalProvider(LocalVideoPageState provides pageState,
                com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings provides settings,
                com.aritxonly.teakui.navigation.LocalTeakMorphMenu provides morphMenu,
                com.aritxonly.bdfun.ui.LocalRichTextDependencies provides AppGraph.richTextDependencies) {
            val videoMorph = com.aritxonly.bdfun.ui.rememberVideoCardMorphMenuHandler(
                com.aritxonly.bdfun.ui.rememberRelatedVideoMorphItems(),
            )
            androidx.compose.runtime.CompositionLocalProvider(
                com.aritxonly.bdfun.ui.LocalVideoCardMorphMenu provides videoMorph,
            ) {
            androidx.compose.foundation.layout.Box {
            // 视频内容已按当前产品范围移除。保留 VideoActivity、PhotoViewerRoot、
            // handoff/返回栈和系统窗口转场，让原有打开/关闭动画继续生效；内容区域留白。
            androidx.compose.foundation.layout.Box(Modifier.fillMaxSize())
            }
            }
            }
            }
        }
    }
}
