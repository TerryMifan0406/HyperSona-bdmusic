package com.aritxonly.bdfun

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.InputDevice
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.io.File

/** 同一台游客设备上走真实 Activity、底栏和设置弹层，便于对照迁移前后的材质。 */
internal class AdaptiveShellRegression(private val test: Instrumentation, private val mode: String) {
    fun run(interactions: Boolean, settingsMaterial: Boolean = false) {
        val failure = runCatching {
            require(mode in listOf("device", "hyper", "color", "origin"))
            test.runOnMainSync { AppGraph.ensure(test.targetContext.applicationContext) }
            if (!settingsMaterial) check(!AppGraph.api.isLoggedIn) { "请使用游客测试实例" }
            when {
                settingsMaterial -> verifySettingsMaterial()
                interactions -> verifyInteractions()
                else -> {
                    verifyShell()
                    if (mode == "origin") verifyOriginToolbar()
                }
            }
        }.exceptionOrNull()
        test.finish(if (failure == null) Activity.RESULT_OK else Activity.RESULT_CANCELED,
            Bundle().apply { putString("stream", failure?.stackTraceToString() ?: "OK: adaptive shell $mode") })
    }

    fun captureIcons() {
        test.runOnMainSync { AppGraph.ensure(test.targetContext.applicationContext) }
        val settings = AppGraph.settings
        val previous = settings.designStyle
        val failure = runCatching {
            try {
                for ((design, name) in listOf(1 to "hyper", 2 to "color", 3 to "origin")) {
                    test.runOnMainSync { settings.designStyle = design }
                    withActivity(SettingsActivity::class.java) {
                        awaitNode("外观与显示")
                        snapshot("icons-$name-settings")
                    }
                    withActivity(LibraryActivity::class.java) {
                        awaitMatching("收藏页") { node ->
                            node.text?.toString() in setOf("收藏", "登录后可查看收藏与历史")
                        }
                        snapshot("icons-$name-toolbar")
                    }
                }
                withActivity(SettingsActivity::class.java) { activity ->
                    test.runOnMainSync { showAdaptiveIconComparison(activity as SettingsActivity) }
                    awaitNode("OriginOS")
                    snapshot("icons-comparison")
                }
            } finally {
                test.runOnMainSync { settings.designStyle = previous }
            }
        }.exceptionOrNull()
        test.finish(if (failure == null) Activity.RESULT_OK else Activity.RESULT_CANCELED,
            Bundle().apply { putString("stream", failure?.stackTraceToString() ?: "OK: adaptive icons") })
    }

    fun verifyPhoneHomeSegment() {
        test.runOnMainSync { AppGraph.ensure(test.targetContext.applicationContext) }
        val settings = AppGraph.settings
        val originalStyle = settings.interfaceStyle
        val originalDesign = settings.designStyle
        val originalDark = settings.darkMode
        val originalChannels = settings.homeChannels
        val originalOrder = settings.homeChannelOrder
        val policy = com.aritxonly.bdfun.core.domain.HomeChannelPolicy
        val appearance = listOf(Triple(1, 1, "hyper"), Triple(2, 1, "color"),
            Triple(3, 1, "origin-light"), Triple(3, 2, "origin-dark"))
        val failure = runCatching {
            try {
                for ((design, darkMode, name) in appearance) {
                    test.runOnMainSync {
                        settings.interfaceStyle = 0
                        settings.designStyle = design
                        settings.darkMode = darkMode
                        settings.homeChannels = policy.defaults
                        settings.homeChannelOrder = policy.defaultOrder
                    }
                    withActivity(MainActivity::class.java) { activity ->
                        val window = activity.windowManager.currentWindowMetrics.bounds
                        val density = activity.resources.displayMetrics.density
                        check(window.width() / density < 600)
                        val first = homeSegmentBounds("推荐")
                        val last = homeSegmentBounds("影视")
                        check((first.left - window.left) / density in 10f..24f) { "$name 首个选项：$first" }
                        check((window.right - last.right) / density in 10f..24f) { "$name 最后一个选项：$last" }
                        snapshot("home-segment-$name")
                    }
                }
            } finally {
                test.runOnMainSync {
                    settings.interfaceStyle = originalStyle
                    settings.designStyle = originalDesign
                    settings.darkMode = originalDark
                    settings.homeChannels = originalChannels
                    settings.homeChannelOrder = originalOrder
                }
            }
        }.exceptionOrNull()
        test.finish(if (failure == null) Activity.RESULT_OK else Activity.RESULT_CANCELED,
            Bundle().apply { putString("stream", failure?.stackTraceToString() ?: "OK: full-width home segment") })
    }

    fun verifyOriginChromePress() {
        test.runOnMainSync { AppGraph.ensure(test.targetContext.applicationContext) }
        val settings = AppGraph.settings
        val original = listOf(settings.designStyle, settings.interfaceStyle, settings.darkMode, settings.colorStyle)
        val result = runCatching {
            try {
                test.runOnMainSync {
                    settings.designStyle = 3
                    settings.interfaceStyle = 0
                    settings.darkMode = 2
                    settings.colorStyle = 0
                }
                withActivity(SettingsActivity::class.java) {
                    click("外观与显示")
                    checkToolbarRebound("搜索当前分类")
                    checkControlFeedback("搜索当前分类", "origin-toolbar-single")
                    awaitMatching("设置搜索框") { it.isEditable }
                }
                withActivity(MessageActivity::class.java) {
                    checkControlFeedback("更多消息操作", "origin-toolbar-joined")
                    awaitNode("刷新消息")
                }
                withActivity(MainActivity::class.java) {
                    val selected = Rect().also(awaitNode("推荐")::getBoundsInScreen)
                    snapshot("origin-primary-segment") { checkPrimarySegment(it, selected) }
                    checkControlFeedback("搜索视频、UP 主", "origin-home-search")
                    awaitMatching("首页搜索框") { it.isEditable }
                }
            } finally {
                test.runOnMainSync {
                    settings.designStyle = original[0]
                    settings.interfaceStyle = original[1]
                    settings.darkMode = original[2]
                    settings.colorStyle = original[3]
                }
            }
        }
        test.finish(if (result.isSuccess) Activity.RESULT_OK else Activity.RESULT_CANCELED, Bundle().apply {
            putString("stream", result.exceptionOrNull()?.stackTraceToString() ?: "OK: origin chrome press")
        })
    }

    private fun checkToolbarRebound(label: String) {
        val bounds = Rect().also(awaitNode(label)::getBoundsInScreen)
        var initialX = 0f
        snapshot("origin-drag-rest") { initialX = toolbarGlyphCenterX(it, bounds) }
        val startX = bounds.exactCenterX()
        val distance = 16f * test.targetContext.resources.displayMetrics.density
        val down = SystemClock.uptimeMillis()
        fun touch(action: Int, x: Float) {
            val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, bounds.exactCenterY(), 0)
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            try { check(test.uiAutomation.injectInputEvent(event, true)) } finally { event.recycle() }
        }
        touch(MotionEvent.ACTION_DOWN, startX)
        try {
            for (step in 1..8) {
                touch(MotionEvent.ACTION_MOVE, startX - distance * step / 8f)
                SystemClock.sleep(30)
            }
            snapshot("origin-drag-held") {
                check(initialX - toolbarGlyphCenterX(it, bounds) > 1f) { "拖拽过程中玻璃按钮没有跟手移动" }
            }
        } finally {
            val outside = bounds.left - distance
            touch(MotionEvent.ACTION_MOVE, outside)
            touch(MotionEvent.ACTION_UP, outside)
        }
        snapshot("origin-drag-released") {
            check(kotlin.math.abs(toolbarGlyphCenterX(it, bounds) - initialX) < 2f) { "释放后按钮没有回到初始位置" }
        }
    }

    private fun checkControlFeedback(label: String, file: String) {
        val bounds = Rect().also(awaitNode(label)::getBoundsInScreen)
        var resting = IntArray(0)
        snapshot("$file-rest") { resting = toolbarLuminance(it, bounds) }
        val down = SystemClock.uptimeMillis()
        fun touch(action: Int) {
            val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, bounds.exactCenterX(), bounds.exactCenterY(), 0)
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            try { check(test.uiAutomation.injectInputEvent(event, true)) } finally { event.recycle() }
        }
        touch(MotionEvent.ACTION_DOWN)
        try {
            snapshot("$file-pressed") {
                val pressed = toolbarLuminance(it, bounds)
                check(pressed.indices.count { i -> pressed[i] > resting[i] + 18 } >= 12) { "$label 未绘制玻璃按压高光" }
            }
        } finally {
            touch(MotionEvent.ACTION_UP)
        }
    }

    fun verifyScrollMaterial() {
        test.runOnMainSync { AppGraph.ensure(test.targetContext.applicationContext) }
        val settings = AppGraph.settings
        val previous = settings.designStyle
        val failure = runCatching {
            try {
                for ((design, name) in listOf(3 to "origin", 2 to "color")) {
                    test.runOnMainSync { settings.designStyle = design }
                    withActivity(SettingsActivity::class.java) {
                        click("外观与显示")
                        awaitNode("主题")
                        var initial = IntArray(0)
                        snapshot("$name-edge-rest") { initial = sampleSettingsBody(it) }
                        val metrics = test.targetContext.resources.displayMetrics
                        val x = metrics.widthPixels / 2
                        val bottom = metrics.heightPixels * 3 / 4
                        val top = metrics.heightPixels / 3
                        fun swipe(from: Int, to: Int) {
                            test.uiAutomation.executeShellCommand("input swipe $x $from $x $to 480").use {
                                android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes()
                            }
                        }
                        swipe(bottom, top)
                        snapshot("$name-edge-scrolled") {
                            check(settingsBodyDifference(initial, sampleSettingsBody(it)) > .06f) { "$name 设置列表没有滚动" }
                        }
                        val toTop = awaitMatching("顶栏回顶动作") {
                            it.contentDescription?.toString() == "回到顶部" && it.isClickable
                        }
                        check(toTop.performAction(AccessibilityNodeInfo.ACTION_CLICK))
                        SystemClock.sleep(1000)
                        awaitNode("主题")
                        snapshot("$name-edge-returned") {
                            // 回弹布局可能有约 1dp 的取整偏移，先对齐再比较正文。
                            val tolerance = kotlin.math.ceil(metrics.density).toInt()
                            val difference = (-tolerance..tolerance).minOf { dy ->
                                settingsBodyDifference(initial, sampleSettingsBody(it, dy))
                            }
                            check(difference < .03f) { "$name 设置列表没有回顶 ($difference)" }
                        }
                    }
                }
                test.runOnMainSync { settings.designStyle = 3 }
                withActivity(MessageActivity::class.java) {
                    awaitNode("联系人")
                    awaitNode("全部已读")
                    awaitNode("更多消息操作")
                    snapshot("origin-message-toolbar")
                    click("更多消息操作")
                    snapshot("origin-message-toolbar-menu")
                }
            } finally {
                test.runOnMainSync { settings.designStyle = previous }
            }
        }.exceptionOrNull()
        test.finish(if (failure == null) Activity.RESULT_OK else Activity.RESULT_CANCELED,
            Bundle().apply { putString("stream", failure?.stackTraceToString() ?: "OK: scroll material") })
    }

    fun verifyOriginPages() {
        // 窄屏筛选和分页在独立的非焦点 Popup，需同时检索所有可交互窗口。
        val automation = test.uiAutomation
        automation.serviceInfo = automation.serviceInfo.apply {
            flags = flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        }
        test.runOnMainSync { AppGraph.ensure(test.targetContext.applicationContext) }
        val settings = AppGraph.settings
        val original = settings.designStyle
        val result = runCatching {
            test.runOnMainSync { settings.designStyle = 3 }
            withActivity(SettingsActivity::class.java) { activity ->
                val rendered = java.util.concurrent.CountDownLatch(2)
                test.runOnMainSync { checkOriginSurfaceDispatch(activity as SettingsActivity, rendered) }
                check(rendered.await(5, java.util.concurrent.TimeUnit.SECONDS))
            }
            withActivity(MainActivity::class.java) {
                click("搜索")
                val field = awaitMatching("搜索输入框") { it.isEditable }
                snapshot("origin-search")
                val text = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "Android") }
                check(field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, text))
                val editor = awaitMatching("输入搜索词") { it.isEditable && it.text?.contains("Android") == true }
                if (!editor.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)) {
                    test.sendKeyDownUpSync(KeyEvent.KEYCODE_ENTER)
                }
                awaitNode("筛选")
                click("用户")
                awaitNode("视频")
                click("视频")
                snapshot("origin-results")
                click("筛选")
                awaitNode("排序方式")
                snapshot("origin-search-filter")
                click("新发布")
            }
            verifyVideoCommentGlass()
        }
        test.runOnMainSync { settings.designStyle = original }
        test.finish(if (result.isSuccess) Activity.RESULT_OK else Activity.RESULT_CANCELED, Bundle().apply {
            putString("stream", result.exceptionOrNull()?.stackTraceToString() ?: "OK: origin pages")
        })
    }

    private fun verifyVideoCommentGlass() {
        val settings = AppGraph.settings
        val originalStyle = settings.interfaceStyle
        val item = com.aritxonly.bdfun.core.model.video.VideoItem(
            "BV17x411w7KC", 170001, "播放器材质验证", "", "", "", 0, 0, 0, 0, 0,
        )
        val route = com.aritxonly.bdfun.core.navigation.Route.Video(item.bvid, item.aid, item)
        try {
            test.runOnMainSync { settings.interfaceStyle = 0 }
            for ((design, theme) in listOf(3 to "origin", 2 to "color", 1 to "hyper")) {
                test.runOnMainSync { settings.designStyle = design }
                val destroyed = java.util.concurrent.CountDownLatch(1)
                withActivity(VideoActivity::class.java, route) { activity ->
                    test.runOnMainSync {
                        (activity as VideoActivity).lifecycle.addObserver(object : androidx.lifecycle.DefaultLifecycleObserver {
                            override fun onDestroy(owner: androidx.lifecycle.LifecycleOwner) { destroyed.countDown() }
                        })
                    }
                    awaitNode("弹幕开关")
                    if (design == 3) {
                        snapshot("origin-player")
                        click("弹幕开关")
                        click("弹幕开关")
                    }
                    val comment = awaitMatching("评论 Tab") { it.text?.toString()?.startsWith("评论") == true }
                    click(comment.text.toString())
                    awaitNode("发一条友善的评论")
                    snapshot("$theme-video-comment")
                    click("发一条友善的评论")
                    awaitMatching("评论编辑器") { it.isEditable }
                }
                // 输入框和键盘仍可能随退出动画挂在旧页面，等销毁再切全局主题。
                check(destroyed.await(8, java.util.concurrent.TimeUnit.SECONDS)) { "$theme 视频页仍在退出" }
            }
        } finally {
            test.runOnMainSync { settings.interfaceStyle = originalStyle }
        }
    }

    fun verifyActionMenus() {
        test.runOnMainSync { AppGraph.ensure(test.targetContext.applicationContext) }
        val settings = AppGraph.settings
        val original = settings.designStyle
        val result = runCatching {
            for (design in listOf(3, 2, 1)) {
                test.runOnMainSync { settings.designStyle = design }
                withActivity(CacheActivity::class.java) {
                    click("更多")
                    awaitNode("回到顶部")
                    snapshot("cache-menu-$design")
                    click("批量管理")
                    awaitNode("取消")
                }
                withActivity(SettingsActivity::class.java) { activity ->
                    val selected = java.util.concurrent.CountDownLatch(1)
                    test.runOnMainSync { showVideoActionTest(activity as SettingsActivity) { selected.countDown() } }
                    val card = awaitMatching("视频卡片长按") { it.isLongClickable }
                    check(card.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK))
                    awaitNode("稍后再看")
                    snapshot("long-press-$design")
                    click("稍后再看")
                    check(selected.await(4, java.util.concurrent.TimeUnit.SECONDS))
                }
            }
        }
        test.runOnMainSync { settings.designStyle = original }
        test.finish(if (result.isSuccess) Activity.RESULT_OK else Activity.RESULT_CANCELED, Bundle().apply {
            putString("stream", result.exceptionOrNull()?.stackTraceToString() ?: "OK: action menus")
        })
    }

    fun verifyPhotoViewer() {
        test.runOnMainSync { AppGraph.ensure(test.targetContext.applicationContext) }
        val original = AppGraph.settings.designStyle
        val image = File(test.targetContext.cacheDir, "photo-viewer@preview.png")
        val bitmap = Bitmap.createBitmap(240, 160, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.rgb(45, 115, 185))
        image.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        val item = checkNotNull(originSheetTestRoute().snapshot).copy(images = listOf(image.toURI().toString()))
        val route = com.aritxonly.bdfun.core.navigation.Route.Feed(item.id, item)
        val result = runCatching {
            for (design in listOf(3, 1, 2)) {
                test.runOnMainSync { AppGraph.settings.designStyle = design }
                withActivity(FeedDetailActivity::class.java, route) {
                    click("查看图片 1/1")
                    click("旋转图片")
                    snapshot("photo-viewer-$design")
                    click("关闭")
                    awaitNode("查看图片 1/1")
                }
            }
            withActivity(SettingsActivity::class.java) { activity ->
                test.runOnMainSync { showPhotoTestRows(activity as SettingsActivity, image.toURI().toString()) }
                click("查看评论图片 1/1")
                click("旋转图片")
                snapshot("photo-comment")
                click("关闭")
                click("查看私信图片")
                awaitNode("私信图片，可双指缩放")
                snapshot("photo-chat")
                test.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
                awaitNode("查看私信图片")
            }
            for (fullscreen in listOf(false, true)) {
                withActivity(SettingsActivity::class.java) { activity ->
                    test.runOnMainSync { showPhotoTestRows(activity as SettingsActivity, image.toURI().toString(), fullscreen) }
                    click("查看评论图片 1/1")
                    click("旋转图片")
                    snapshot("photo-thread-$fullscreen")
                    click("关闭")
                    awaitNode("查看评论图片 1/1")
                }
            }
        }
        test.runOnMainSync { AppGraph.settings.designStyle = original }
        test.finish(if (result.isSuccess) Activity.RESULT_OK else Activity.RESULT_CANCELED, Bundle().apply {
            putString("stream", result.exceptionOrNull()?.stackTraceToString() ?: "OK: photo viewer")
        })
    }

    fun verifyLiquidChrome(dockOnly: Boolean = false) {
        test.runOnMainSync { AppGraph.ensure(test.targetContext.applicationContext) }
        val settings = AppGraph.settings
        val design = settings.designStyle
        val appearance = settings.colorStyle
        val dark = settings.darkMode
        val blur = settings.blurEnabled
        val refraction = settings.refractionEnabled
        val layout = settings.interfaceStyle
        val failure = runCatching {
            check(!AppGraph.api.isLoggedIn)
            test.runOnMainSync {
                settings.designStyle = 3
                settings.interfaceStyle = 2
                settings.darkMode = 1
                settings.blurEnabled = true
                settings.refractionEnabled = true
                settings.colorStyle = 0
            }
            withActivity(MainActivity::class.java) {
                val from = Rect().also(awaitNode("首页")::getBoundsInScreen)
                val to = Rect().also(awaitNode("我的")::getBoundsInScreen)
                if (dockOnly) {
                    verifyDockGestures(from, to)
                    return@withActivity
                }
                snapshot("pink-home")
                val down = SystemClock.uptimeMillis()
                fun touch(action: Int, x: Float) {
                    val e = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, from.exactCenterY(), 0)
                    e.source = InputDevice.SOURCE_TOUCHSCREEN
                    try { check(test.uiAutomation.injectInputEvent(e, true)) } finally { e.recycle() }
                }
                touch(MotionEvent.ACTION_DOWN, from.exactCenterX())
                for (step in 1..10) {
                    SystemClock.sleep(25)
                    touch(MotionEvent.ACTION_MOVE, from.exactCenterX() + (to.exactCenterX() - from.exactCenterX()) * step / 10)
                    if (step == 5) snapshot("drag")
                }
                touch(MotionEvent.ACTION_UP, to.exactCenterX())
                awaitNode("尚未登录")
                snapshot("pink-mine") { checkTabAccent(it, to, 0xFB7299) }
                test.runOnMainSync { settings.colorStyle = 1 }
                snapshot("blue-mine") { checkTabAccent(it, to, 0x3482FF) }
                click("首页")
                awaitNode("消息")
                test.uiAutomation.waitForIdle(350, 5_000)
                click("我的")
                awaitNode("尚未登录")
            }
            if (dockOnly) return@runCatching
            verifyOriginSettings()
            for ((designStyle, name) in listOf(1 to "hyper", 2 to "color", 3 to "origin")) {
                test.runOnMainSync { settings.designStyle = designStyle }
                withActivity(SettingsActivity::class.java) { activity ->
                    val edited = java.util.concurrent.CountDownLatch(1)
                    test.runOnMainSync {
                        showOriginControls(activity as SettingsActivity) { if (it == "海淀") edited.countDown() }
                    }
                    val field = awaitMatching("分组内的输入框") { it.isEditable }
                    val text = Bundle().apply {
                        putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "海淀")
                    }
                    check(field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, text))
                    check(edited.await(5, java.util.concurrent.TimeUnit.SECONDS)) { "$name 的分组输入框没有回传文本" }
                    if (designStyle == 3) {
                        click("5 分钟前")
                        awaitCheckState("5 分钟前", false)
                        click("5 分钟前")
                        awaitCheckState("5 分钟前", true)
                        click("闹钟提醒")
                    }
                    snapshot("$name-selection")
                }
            }
            withActivity(SpaceActivity::class.java, com.aritxonly.bdfun.core.navigation.Route.Space(2L)) {
                click("更多"); click("拉黑")
                awaitNode("取消")
                snapshot("origin-dialog")
                val confirm = clickableBounds("拉黑")
                val cancel = clickableBounds("取消")
                check(confirm.bottom <= cancel.top && confirm.width() == cancel.width()) { "确认 $confirm，取消 $cancel" }
                click("取消")
            }
            withActivity(FeedDetailActivity::class.java, originSheetTestRoute()) {
                val action = awaitMatching("转发动态") { node -> node.actionList.any { it.label == "转发" } }
                check(action.performAction(AccessibilityNodeInfo.ACTION_CLICK))
                awaitNode("说点什么"); snapshot("origin-sheet")
                click("说点什么")
                awaitMatching("转发输入框获得焦点") { it.isEditable && it.isFocused }
                snapshot("origin-sheet-focused")
                test.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
                test.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            }
            for (style in listOf(0, 1)) {
                test.runOnMainSync { settings.colorStyle = style }
                withActivity(LibraryActivity::class.java) {
                    awaitMatching("收藏页") { it.text?.toString() in setOf("收藏", "登录后可查看收藏与历史") }
                    val search = Rect().also(awaitNode("搜索")::getBoundsInScreen)
                    snapshot("toolbar-$style") { test.checkNeutralToolbar(it, search) }
                }
            }
            withActivity(MessageActivity::class.java) {
                awaitNode("全部已读")
                snapshot("separate-toolbar")
            }
        }.exceptionOrNull()
        test.runOnMainSync {
            settings.designStyle = design
            settings.colorStyle = appearance
            settings.interfaceStyle = layout
            settings.darkMode = dark
            settings.blurEnabled = blur
            settings.refractionEnabled = refraction
        }
        test.finish(if (failure == null) Activity.RESULT_OK else Activity.RESULT_CANCELED,
            Bundle().apply { putString("stream", failure?.stackTraceToString() ?: "OK: origin liquid") })
    }

    private fun verifyDockGestures(home: Rect, mine: Rect) {
        val ready = File(test.targetContext.cacheDir, "dock-motion-ready")
        ready.writeText("ready")
        try {
            SystemClock.sleep(1500)
            click("我的")
            awaitNode("尚未登录")
            click("首页")
            SystemClock.sleep(350)
            // AndroidLiquidGlass 由当前选中透镜接收拖拽，相邻标签保留自己的点击。
            awaitNode("消息")
            val density = test.targetContext.resources.displayMetrics.density
            val middle = Rect().also(awaitNode("动态")::getBoundsInScreen)
            val itemLimit = 80f * density + 1f
            check(middle.exactCenterX() - home.exactCenterX() in 1f..itemLimit)
            check(mine.exactCenterX() - middle.exactCenterX() in 1f..itemLimit) { "Origin 底栏 Tab 超出 80dp" }
            val down = SystemClock.uptimeMillis()
            val start = home.exactCenterX()
            val end = mine.exactCenterX()
            fun event(action: Int, x: Float) {
                val e = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, x, home.exactCenterY(), 0)
                e.source = InputDevice.SOURCE_TOUCHSCREEN
                try { check(test.uiAutomation.injectInputEvent(e, true)) } finally { e.recycle() }
            }
            event(MotionEvent.ACTION_DOWN, start)
            // 先长按使透镜抬高，再跨过相邻标签；前后短按另外验证选择切换。
            SystemClock.sleep(android.view.ViewConfiguration.getLongPressTimeout().toLong() + 100)
            for (n in 1..16) {
                event(MotionEvent.ACTION_MOVE, start + (end - start) * n / 16f)
                SystemClock.sleep(32)
                if (n == 8) snapshot("motion-drag-held")
            }
            event(MotionEvent.ACTION_UP, end)
            awaitNode("尚未登录")
            snapshot("motion-settled") { checkTabAccent(it, mine, 0xFB7299) }
            click("首页")
            SystemClock.sleep(90)
            click("我的")
            awaitNode("尚未登录")
            SystemClock.sleep(500)
        } finally {
            ready.delete()
        }
    }

    fun verifyOriginSwitch() {
        test.runOnMainSync { AppGraph.ensure(test.targetContext.applicationContext) }
        val settings = AppGraph.settings
        val oldDesign = settings.designStyle
        val oldBlur = settings.blurEnabled
        val result = runCatching {
            try {
                test.runOnMainSync {
                    settings.designStyle = 3
                    settings.blurEnabled = false
                }
                withActivity(SettingsActivity::class.java) {
                    click("外观与显示")
                    verifySettingsSwitchDrag()
                }
                withActivity(SettingsActivity::class.java) { activity ->
                    val changes = java.util.concurrent.LinkedBlockingQueue<Boolean>()
                    test.runOnMainSync { showOriginSwitchRtl(activity as SettingsActivity) { changes.offer(it) } }
                    val bounds = clickableBounds("独立开关")
                    swipeOriginSwitch(test, bounds.exactCenterX(), bounds.exactCenterY(), -32f)
                    check(changes.poll(5, java.util.concurrent.TimeUnit.SECONDS) == true) { "RTL 左滑没有开启独立开关" }
                    click("独立开关")
                    check(changes.poll(5, java.util.concurrent.TimeUnit.SECONDS) == false) { "点击没有关闭独立开关" }
                }
            } finally {
                test.runOnMainSync {
                    settings.designStyle = oldDesign
                    settings.blurEnabled = oldBlur
                }
            }
        }
        test.finish(if (result.isSuccess) Activity.RESULT_OK else Activity.RESULT_CANCELED, Bundle().apply {
            putString("stream", result.exceptionOrNull()?.stackTraceToString() ?: "OK: origin switch gestures")
        })
    }

    private fun verifySettingsSwitchDrag() {
        val label = "高级材质"
        val row = clickableBounds(label)
        val x = row.right - 40f * test.targetContext.resources.displayMetrics.density
        val y = row.exactCenterY()
        snapshot("origin-switch-idle-off")
        swipeOriginSwitch(test, x, y, 32f, cancelled = true)
        snapshot("origin-switch-cancelled") { check(!AppGraph.settings.blurEnabled) }
        swipeOriginSwitch(test, x, y, 32f, whileHeld = {
            snapshot("origin-switch-following") { check(!AppGraph.settings.blurEnabled) }
        })
        awaitValue(true)
        snapshot("origin-switch-committed-on")
        swipeOriginSwitch(test, x, y, -32f)
        awaitValue(false)
        click(label)
        awaitValue(true)
    }

    private fun verifyOriginSettings() {
        withActivity(SettingsActivity::class.java) {
            click("外观与显示")
            click("主题")
            awaitNode("深色")
            snapshot("origin-options")
            click("深色")
            awaitMatching("深色主题已选中") { AppGraph.settings.darkMode == 2 && it.text?.toString() == "主题" }
            click("主题")
            awaitNode("浅色")
            snapshot("origin-dark-options")
            test.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            val deadline = SystemClock.uptimeMillis() + 5_000
            while (findInWindows { it.text?.toString() == "浅色" } != null) {
                check(SystemClock.uptimeMillis() < deadline) { "返回后主题菜单仍然可见" }
                SystemClock.sleep(100)
            }
            click("主题")
            var lightOption = awaitNode("浅色")
            while (!lightOption.isClickable) lightOption = checkNotNull(lightOption.parent)
            check(lightOption.performAction(AccessibilityNodeInfo.ACTION_CLICK))
            awaitMatching("浅色主题已选中") { AppGraph.settings.darkMode == 1 && it.text?.toString() == "主题" }
            awaitNode("高级材质")
            snapshot("origin-switch-on")
            click("高级材质")
            awaitValue(false)
            snapshot("origin-switch-off")
            click("高级材质")
            awaitValue(true)
            snapshot("origin-switch-restored")
            val display = test.targetContext.resources.displayMetrics
            val x = display.widthPixels / 2
            val start = display.heightPixels * 3 / 4
            val end = display.heightPixels / 3
            test.uiAutomation.executeShellCommand("input swipe $x $start $x $end 450").use {
                android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes()
            }
            awaitNode("外观与显示")
            snapshot("origin-scroll-edge")
            val slider = awaitMatching("字号滑块") { it.rangeInfo != null }
            verifyOriginFontSlider(test, slider) { snapshot("origin-slider") }
        }
    }

    private fun verifyShell() {
        withActivity(MainActivity::class.java) {
            awaitNode("我的")
            snapshot("home")
            click("我的")
            awaitNode("尚未登录")
            snapshot("mine")
        }
        withActivity(SettingsActivity::class.java) {
            awaitNode("外观与显示")
            snapshot("settings")
            click("外观与显示")
            awaitNode("色彩风格")
            snapshot("appearance")
            click("主题")
            awaitNode("深色")
            snapshot("dropdown")
            test.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            awaitNode("色彩风格")
        }
    }

    private fun verifyOriginToolbar() {
        withActivity(LibraryActivity::class.java) {
            awaitNode("收藏")
            snapshot("joined-toolbar")
        }
        withActivity(MessageActivity::class.java) {
            awaitNode("全部已读")
            snapshot("separate-toolbar")
        }
        withActivity(SettingsActivity::class.java) { activity ->
            test.runOnMainSync { showOriginControls(activity as SettingsActivity) }
            awaitNode("删除")
            snapshot("component-states")
        }
    }

    private fun verifyInteractions() {
        withActivity(MainActivity::class.java) {
            click("搜索")
            awaitMatching("搜索输入框") { it.isEditable }
            snapshot("search")
            test.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            SystemClock.sleep(550)
            if (findInWindows { it.isEditable } != null) test.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            awaitNode("我的")
        }
        withActivity(SettingsActivity::class.java) {
            click("外观与显示")
            awaitNode("高级材质")
            val original = AppGraph.settings.blurEnabled
            try {
                if (original) click("高级材质")
                awaitValue(false)
                snapshot("material-disabled")
                if (original) click("高级材质")
                awaitValue(original)
            } finally {
                test.runOnMainSync { AppGraph.settings.blurEnabled = original }
            }
            val display = test.targetContext.resources.displayMetrics
            val x = display.widthPixels / 2
            val start = display.heightPixels * 3 / 4
            val end = display.heightPixels / 3
            test.uiAutomation.executeShellCommand("input swipe $x $start $x $end 450").use {
                android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes()
            }
            awaitNode("外观与显示")
            // 输入命令返回时，滚动和无障碍树的可见区域可能还在不同帧。
            val deadline = SystemClock.uptimeMillis() + 4_000
            while (SystemClock.uptimeMillis() < deadline && findInWindows { it.text?.toString() == "主题与风格" } != null) {
                SystemClock.sleep(100)
            }
            check(findInWindows { it.text?.toString() == "主题与风格" } == null) { "设置列表未滚动" }
            snapshot("settings-scrolled")
        }
    }

    private fun verifySettingsMaterial() {
        val settings = AppGraph.settings
        val oldDark = settings.darkMode
        val oldLayout = settings.interfaceStyle
        val oldDesign = settings.designStyle
        try {
            // 纯黑背景没有可区分的黑色投影；经典布局另外使用贴边栏。
            test.runOnMainSync {
                if (oldDark != 1) settings.darkMode = 1
                if (oldLayout == 1) settings.interfaceStyle = 2
            }
            for (design in listOf(1, 2)) {
                test.runOnMainSync {
                    if (settings.designStyle != design) settings.designStyle = design
                }
                withActivity(SettingsActivity::class.java) {
                    val search = clickableBounds("搜索设置")
                    val player = clickableBounds("播放器")
                    val video = clickableBounds("视频详情与弹幕")
                    val density = test.targetContext.resources.displayMetrics.density
                    snapshot("settings-material-$design") { image ->
                        checkSettingsSearchShadow(image, search, density)
                        if (design == 2) checkSettingsDivider(image, player, video, density)
                    }
                }
            }
        } finally {
            test.runOnMainSync {
                if (settings.designStyle != oldDesign) settings.designStyle = oldDesign
                if (oldLayout == 1) settings.interfaceStyle = oldLayout
                if (oldDark != 1) settings.darkMode = oldDark
            }
        }
    }

    private fun awaitCheckState(label: String, expected: Boolean) {
        awaitMatching(label) { node ->
            node.text?.toString() == label && generateSequence(node) { it.parent }
                .firstOrNull { it.isCheckable }?.isChecked == expected
        }
    }

    private fun homeSegmentBounds(label: String): Rect {
        val tab = awaitMatching(label) { node ->
            node.text?.toString() == label && generateSequence(node) { it.parent }
                .any { it.isSelected || it.isClickable }
        }
        val slot = generateSequence(tab) { it.parent }.first { it.isSelected || it.isClickable }
        return Rect().also(slot::getBoundsInScreen)
    }

    private fun clickableBounds(label: String): Rect {
        var node: AccessibilityNodeInfo? = awaitNode(label)
        while (node != null) {
            if (node.isClickable) return Rect().also(node::getBoundsInScreen)
            node = node.parent
        }
        error("找不到可点击的设置控件：$label")
    }

    private fun awaitValue(value: Boolean) {
        repeat(60) {
            if (AppGraph.settings.blurEnabled == value) return
            SystemClock.sleep(50)
        }
        error("高级材质没有切换为 $value")
    }

    private fun withActivity(type: Class<out Activity>, route: com.aritxonly.bdfun.core.navigation.Route? = null, block: (Activity) -> Unit) {
        val intent = (route?.let { com.aritxonly.bdfun.navigation.createRouteIntent(test.targetContext, it) } ?: Intent(test.targetContext, type)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        val activity = test.startActivitySync(intent)
        try {
            if (mode != "device") test.runOnMainSync { injectShellTestTheme(activity, mode) }
            block(activity)
        } catch (failure: Throwable) {
            snapshot("failure")
            throw failure
        } finally {
            test.runOnMainSync { activity.finish() }
        }
    }

    private fun awaitNode(label: String): AccessibilityNodeInfo = awaitMatching(label) {
        it.text?.toString() == label || it.contentDescription?.toString() == label
    }

    private fun awaitMatching(description: String, match: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo {
        val end = SystemClock.uptimeMillis() + 12_000
        while (SystemClock.uptimeMillis() < end) {
            findInWindows(match)?.let { return it }
            SystemClock.sleep(100)
        }
        error("未找到 $mode 页面的控件 $description")
    }

    private fun findInWindows(match: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        val roots = test.uiAutomation.windows.mapNotNull { it.root } + listOfNotNull(test.uiAutomation.rootInActiveWindow)
        return roots.firstNotNullOfOrNull { find(it, match) }
    }

    private fun find(node: AccessibilityNodeInfo, match: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        if (node.isVisibleToUser && match(node)) return node
        for (index in 0 until node.childCount) node.getChild(index)?.let { find(it, match) }?.let { return it }
        return null
    }

    private fun click(label: String) {
        val node = awaitNode(label)
        val bounds = Rect().also(node::getBoundsInScreen)
        check(!bounds.isEmpty) { "控件没有点击区域：$label" }
        val down = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action, bounds.exactCenterX(), bounds.exactCenterY(), 0)
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            try { check(test.uiAutomation.injectInputEvent(event, true)) } finally { event.recycle() }
        }
    }

    private fun snapshot(name: String, verify: (Bitmap) -> Unit = {}) {
        // 等待页面切换、导航指示器、Popup 弹入动画到达静止终态。
        SystemClock.sleep(950)
        val bitmap = checkNotNull(test.uiAutomation.takeScreenshot())
        try {
            File(test.targetContext.cacheDir, "adaptive-$mode-$name.png").outputStream().use {
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
            verify(bitmap)
        } finally { bitmap.recycle() }
    }
}
