package com.aritxonly.bdfun

import com.aritxonly.bdfun.navigation.createRouteIntent
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.aritxonly.bdfun.input.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.aritxonly.bdfun.core.domain.update.UpdateRelease
import com.aritxonly.bdfun.presentation.update.StartupUpdateDialog
import kotlinx.coroutines.flow.MutableStateFlow
import com.aritxonly.bdfun.data.SettingsStore
import kotlinx.coroutines.launch

class MainActivity : BdFunActivity() {
    private lateinit var settings: SettingsStore
    private val startupUpdate = MutableStateFlow<UpdateRelease?>(null)

    private lateinit var incomingLinks: com.aritxonly.bdfun.core.application.IncomingVideoLinkStateHolder

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // 只是退到后台不清图片缓存：否则回到前台整屏图片都要重新解码、先白一屏。
        // 真正内存紧张时才收缩列表缩略图；只有系统明确要回收时才清 Coil 内存缓存。
        val critical = level >= android.content.ComponentCallbacks2.TRIM_MEMORY_COMPLETE ||
            level == android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        if (critical) {
            coil.Coil.imageLoader(this).memoryCache?.clear()
            com.aritxonly.bdfun.ui.PhotoThumbCache.trim((16 * 1024 * 1024) / 3)
        } else if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            com.aritxonly.bdfun.ui.PhotoThumbCache.trim(8 * 1024 * 1024)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.aritxonly.bdfun.data.LogCollector.init(applicationContext)
        enableEdgeToEdge()
        // 首页再按返回不再 finish：finish 会结束 MainActivity 并连带清掉后台播放/下载和
        // 全部页面状态（看起来就是“直接杀掉后台”）。这里把整个任务收到后台，行为和按 Home
        // 一致，进程与后台继续保留。注册得比 Compose 里所有 BackHandler 都早，所以搜索页、
        // 弹层这些更靠内的返回逻辑仍然优先消费；只有没人处理时才落到这里。
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                moveTaskToBack(true)
            }
        })
        AppGraph.ensure(applicationContext)
        incomingLinks = AppGraph.incomingVideoLinks()
        settings = AppGraph.settings
        // App 内深浅色不一定跟随系统：首帧窗口背景按用户设置先铺好，避免深色模式闪白。
        runCatching {
            val dark = when (settings.darkMode) {
                1 -> false
                2 -> true
                else -> resources.configuration.uiMode and
                    android.content.res.Configuration.UI_MODE_NIGHT_MASK ==
                    android.content.res.Configuration.UI_MODE_NIGHT_YES
            }
            window.setBackgroundDrawable(
                android.graphics.drawable.ColorDrawable(
                    if (dark) android.graphics.Color.BLACK else 0xFFF3F3F3.toInt(),
                ),
            )
        }
        // 信息流固定请求 120Hz（「信息流帧率」设置项已移除）；静止降帧由「智能刷新率」
        // 在 Android 15+ 上单独处理，60Hz 设备由系统自行降级。
        window.attributes = window.attributes.apply {
            preferredRefreshRate = com.aritxonly.bdfun.core.domain.DEFAULT_FEED_REFRESH_RATE.toFloat()
        }
        // 自动 CDN 测速只在用户打开 CDN 选择框时进行（与 PiliPlus 一致），
        // 冷启动不再静默下载十几个节点的测速样本。
        if (savedInstanceState == null) checkUpdateOnStartup { startupUpdate.value = it }
        handleIntent(intent)
        maybeEnterPortraitOnColdStart(savedInstanceState, intent)
        setContent {
            val splashDark = when (settings.darkMode) {
                1 -> false
                2 -> true
                else -> androidx.compose.foundation.isSystemInDarkTheme()
            }
            val morphMenu = androidx.compose.runtime.remember {
                com.aritxonly.teakui.navigation.TeakMorphMenuController()
            }
            androidx.compose.runtime.CompositionLocalProvider(
                com.aritxonly.teakui.navigation.LocalTeakMorphMenu provides morphMenu,
            ) {
                // 必须在菜单控制器的 CompositionLocal 内创建处理器。
                val videoMorph = com.aritxonly.bdfun.ui.rememberVideoCardMorphMenuHandler(
                    com.aritxonly.bdfun.ui.rememberVideoShareMorphItems(),
                )
                androidx.compose.runtime.CompositionLocalProvider(
                    com.aritxonly.bdfun.ui.LocalVideoCardMorphMenu provides videoMorph,
                ) {
            // 图片查看器挂在窗口最外层，才能盖住底栏、顶栏和状态栏（和 Telegram 一致）。
            com.aritxonly.bdfun.ui.PhotoViewerRoot(animationsEnabled = settings.animationsEnabled) {
                androidx.compose.foundation.layout.Box {
                    BdFunApp(settings = settings) {
                        com.aritxonly.teakui.navigation.TeakMorphMenuOverlay(morphMenu)
                        val release by startupUpdate.collectAsState()
                        StartupUpdateDialog(
                            release = release,
                            onDismiss = { startupUpdate.value = null },
                            onOpenUpdate = { startActivity(Intent(this@MainActivity, UpdateActivity::class.java)) },
                        )
                    }
                    com.aritxonly.bdfun.ui.SplashWallpaper(settings.splashWallpaper, dark = splashDark)
                }
            }
            }
            }
        }
        installScrollToTopDispatcher()
    }

    /**
     * 垫一个透明全屏 ViewGroup 承接 MIUI 的系统回顶：状态栏点击本身进不了应用，
     * 但 MIUI 会在窗口里找满足条件的可滚动 ViewGroup 调 scroll 方法。
     */
    private fun installScrollToTopDispatcher() {
        val content = findViewById<android.view.ViewGroup>(android.R.id.content) ?: return
        if (content.findViewWithTag<android.view.View>("scroll-top-dispatcher") != null) return
        val dispatcher = ScrollToTopDispatcherGroup(this).apply { tag = "scroll-top-dispatcher" }
        content.addView(
            dispatcher,
            0,
            android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        AppGraph.refreshRemoteSettings()
        // 只在这次进程的第一次前台读取剪贴板：旋转重建、从视频页返回都不再重复弹跳转。
        if (!clipboardChecked) {
            clipboardChecked = true
            handleClipboard()
        }
    }

    /**
     * 「首次启动自动进入竖屏模式」：冷启动直接把竖屏信息流盖在首页之上。
     * 首页仍在栈底，退出竖屏就回到首页；只在这个进程第一次创建时触发一次，
     * 旋转重建、从竖屏返回、带外部链接启动都不会再自动进入。
     */
    private fun maybeEnterPortraitOnColdStart(savedInstanceState: Bundle?, intent: Intent?) {
        if (savedInstanceState != null || portraitLaunched || !settings.launchPortraitFeed) return
        // 竖屏模式被屏蔽时，冷启动也不再进入（连带不创建竖屏信息流）。
        if (settings.portraitModeDisabled) return
        val external = intent?.data != null || intent?.getStringExtra(Intent.EXTRA_TEXT) != null
        if (external) return
        portraitLaunched = true
        startActivity(Intent(this, PortraitFeedActivity::class.java))
    }

    private fun handleIntent(intent: Intent?) {        val raw = intent?.data?.toString()
            ?: intent?.getStringExtra(Intent.EXTRA_TEXT)
            ?: return
        openLink(raw)
    }

    private fun handleClipboard() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val text = cm.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
        incomingLinks.clipboard(text)?.let(::openLink)
    }

    private fun openLink(text: String) {
        incomingLinks.begin(text)?.let(::openLink)
    }

    private fun openLink(request: com.aritxonly.bdfun.core.application.PendingVideoLink) {
        lifecycleScope.launch {
            val route = incomingLinks.resolve(request) ?: return@launch
            startActivity(createRouteIntent(this@MainActivity, route))
        }
    }

    override fun onDestroy() {
        if (::incomingLinks.isInitialized) incomingLinks.close()
        super.onDestroy()
    }

    private companion object {
        /** 进程级：Activity 旋转重建不重复读剪贴板；进程重启后重新检查一次。 */
        var clipboardChecked = false
        /** 进程级：自动进入竖屏只做一次，退出竖屏回首页后不再弹回来。 */
        var portraitLaunched = false
    }
}
