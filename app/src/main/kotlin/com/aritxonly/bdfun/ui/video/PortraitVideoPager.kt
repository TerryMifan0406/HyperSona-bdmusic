package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.zIndex
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.feature.video.application.PortraitFeedStateHolder
import com.aritxonly.bdfun.feature.video.application.VideoBrowsingStateHolder
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
internal fun PortraitVideoPager(
    video: VideoItem, browsing: VideoBrowsingStateHolder, pip: Boolean, cellular: () -> Boolean,
    settings: SettingsBindings, isLoggedIn: () -> Boolean,
    directFeed: PortraitFeedStateHolder?, onExit: () -> Unit, content: @Composable () -> Unit,
) {
    // 屏蔽竖屏模式：这一整块竖屏播放器（含信息流预加载、竖屏搜索入口）都不创建，
    // 直接渲染原有横屏内容。
    if (settings.portraitModeDisabled) {
        content()
        return
    }
    val context = LocalContext.current
    val mode = remember(context) {
        PortraitMode(settings.bottomBarRaise, search = {
            context.startActivity(android.content.Intent(context, com.aritxonly.bdfun.PortraitSearchActivity::class.java))
        }, enteredFromDetail = directFeed == null).apply {
            active = directFeed != null
            if (active) directExit = onExit
        }
    }
    mode.showEntry = settings.showPortraitEntry && !settings.portraitModeDisabled
    val dependencies = LocalVideoPageState.current.dependencies
    val feed = directFeed ?: remember { PortraitFeedStateHolder(dependencies.portrait.preloader.feed) }
    val items by feed.items.collectAsState()
    var shown by remember { mutableIntStateOf(0) }
    val pager = rememberPagerState { maxOf(1, items.size + if (mode.active && !pip) 1 else 0) }
    val active = mode.active && !pip
    var retry by remember { mutableIntStateOf(0) }
    var appendFailed by remember { mutableStateOf(false) }
    LaunchedEffect(active, mode.failedVideo, shown, items.size) {
        val failed = mode.failedVideo
        if (active && failed != null && items.getOrNull(shown)?.bvid == failed && mode.consecutiveFailures < 3) {
            val next = shown + 1
            if (next < items.size) {
                mode.consecutiveFailures++
                mode.failedVideo = null
                pager.animateScrollToPage(next)
            }
        }
    }
    // 拖动时只移动已预热的纹理。松手落定后再交接详情、手势和媒体会话。
    val page = pager.settledPage
    LaunchedEffect(mode.active, video.bvid) {
        if (!mode.active && items.getOrNull(shown)?.bvid != video.bvid) {
            shown = 0
            pager.requestScrollToPage(0)
            mode.detailTab = null
            feed.start(video)
        }
    }
    val preparationScope = androidx.compose.runtime.rememberCoroutineScope()
    if (active) {
        PortraitPagination(feed, shown, page, items, settings, cellular, mode, isLoggedIn(), preparationScope, retry) { appendFailed = it }
        LaunchedEffect(page, items.size) {
            if (shown != page) {
                val target = items.getOrNull(page) ?: return@LaunchedEffect
                mode.foreground?.pause()
                mode.manualPause = false
                mode.selected = mode.prepared[target.bvid]?.takeIf { it.playable }
                browsing.replacePortrait(target)
                shown = page
            }
        }
    }
    CompositionLocalProvider(LocalPortraitMode provides mode) {
        VerticalPager(state = pager, modifier = Modifier.fillMaxSize(),
            pageNestedScrollConnection = remember { object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {} },
            userScrollEnabled = active && mode.detailTab == null &&
                (!mode.blocked || mode.failedVideo == items.getOrNull(shown)?.bvid && mode.failedVideo != null),
            beyondViewportPageCount = if (active) 1 else 0,
        ) { index ->
            if (active && kotlin.math.abs(index - shown) > 1) return@VerticalPager
            if (active && index == items.size) {
                Box(Modifier.fillMaxSize().background(Color.Black).clickable { retry++ }, contentAlignment = Alignment.Center) {
                    Text(if (appendFailed) "加载失败，点击重试" else "正在加载…", color = Color.White)
                }
            } else {
                PortraitPage(items.getOrNull(index), mode, active, index == shown, video.bvid, settings, content)
            }
        }
    }
}

@Composable
private fun PortraitPagination(
    feed: PortraitFeedStateHolder, page: Int, settledPage: Int, items: List<VideoItem>,
    settings: SettingsBindings, cellular: () -> Boolean, mode: PortraitMode, loggedIn: Boolean, scope: kotlinx.coroutines.CoroutineScope,
    retry: Int, onFailure: (Boolean) -> Unit,
) {
    val nearEnd = items.size - page <= 3
    LaunchedEffect(nearEnd, retry, items.size, settledPage == items.size) {
        if (nearEnd && items.isNotEmpty()) {
            onFailure(false)
            onFailure(!feed.append())
        }
    }
    val dependencies = LocalVideoPageState.current.dependencies
    val preloader = dependencies.portrait.preloader
    val foreground by androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    DisposableEffect(mode) {
        onDispose {
            mode.prepared.values.forEach { if (it !== mode.selected) it.loading?.cancel() }
            mode.prepared.clear()
            mode.selected = null
        }
    }
    val window = items.slice((page - 1).coerceAtLeast(0)..minOf(page + 1, items.lastIndex))
    LaunchedEffect(window, page, foreground, loggedIn, settings.codecPreference, settings.cdnService) {
        val ids = window.map { it.bvid }
        for (id in mode.prepared.keys.toList()) {
            if (id !in ids) mode.prepared.remove(id)?.loading?.cancel()
        }
        if (foreground != androidx.lifecycle.Lifecycle.State.RESUMED) return@LaunchedEffect
        val limited = cellular()
        val quality = if (limited) settings.cellularQualityPreference else settings.wifiQualityPreference
        for (item in window) {
            if (item.bvid == items.getOrNull(page)?.bvid || mode.residents[item.bvid]?.frame != null) continue
            val existing = mode.prepared[item.bvid]
            if (existing?.playable == true || existing?.loading?.isActive == true) continue
            if (dependencies.downloads.findPlayable(item.bvid, item.cid) != null) continue
            val pending = PortraitPreparedVideo(item, dependencies.controllers)
            mode.prepared[item.bvid] = pending
            pending.loading = scope.launch {
                pending.prepare(quality, settings.codecPreference, settings.cdnService, loggedIn) {}
            }
        }
        val second = items.getOrNull(page + 2) ?: return@LaunchedEffect
        if (!limited) {
            delay(450)
            if (mode.bufferReady) preloader.warm(second.bvid, quality, settings.codecPreference, settings.cdnService, 128 * 1024) {
                snapshotFlow { mode.bufferReady }.first { it }
            }
        }
    }
}

@Composable
private fun PortraitPage(
    item: VideoItem?, mode: PortraitMode, active: Boolean, current: Boolean, bvid: String,
    settings: SettingsBindings, content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val page = LocalVideoPageState.current
    val dependencies = page.dependencies
    val slot = remember {
        PortraitPlaybackSlot(directAllowed = current && mode.enteredFromDetail) {
            dependencies.createPlayback(context, settings.decoderMode)
        }
    }
    DisposableEffect(slot) { onDispose { slot.dispose() } }
    DisposableEffect(item?.bvid, slot) {
        if (item != null) mode.residents[item.bvid] = slot
        onDispose { if (item != null) mode.residents.remove(item.bvid, slot) }
    }
    // 进入竖屏的瞬间 feed 可能还没把当前视频放进 items；当前页仍要保留详情内容，不能先黑屏。
    val ownsPage = current && (item == null || !active || item.bvid == bvid)
    DisposableEffect(ownsPage, active, slot) {
        if (ownsPage) {
            mode.foreground = slot
            if (active) slot.activate(bvid)
        }
        // 当前页从详情页直接进竖屏时保留直连输出；滑走后再换成图层输出。
        if (!active && ownsPage) slot.directAllowed = true
        if (active && !ownsPage) slot.directAllowed = false
        onDispose { if (mode.foreground === slot) mode.foreground = null }
    }
    CompositionLocalProvider(LocalPortraitSlot provides slot) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (active && item != null && !(ownsPage && slot.directAllowed)) slot.PinnedOutput()
            if (ownsPage) content()
            if (!active || item == null) return@Box
            if (!ownsPage) {
                val pending = mode.prepared[item.bvid]
                val info = pending?.detail?.state?.collectAsState()?.value?.playInfo
                if (pending != null && info != null) {
                    LaunchedEffect(slot, info) {
                        val quality = if (pending.preferredQuality == 0) page.automaticQuality.select(info.qualities)
                            else info.qualities.firstOrNull { it.id == pending.preferredQuality } ?: info.qualities.firstOrNull()
                        slot.warm(item.bvid, pending.cid, info, quality, settings.defaultPlaybackSpeed)
                    }
                }

                val previews by dependencies.portrait.preloader.previews.collectAsState()
                TeakBareTheme(settings) { _, _ ->
                    val chrome = rememberFullscreenChromeAssembly()
                    PortraitPreview(item, previews[item.bvid], chrome.appearance, chrome.slots,
                        settings.danmakuOn)
                }
            }
        }
    }
}
