package com.aritxonly.bdfun

import com.aritxonly.bdfun.presentation.common.PageClickSpec
import com.aritxonly.bdfun.navigateToWatchLater
import com.aritxonly.bdfun.navigateToVideo
import com.aritxonly.bdfun.navigateToSpace
import com.aritxonly.bdfun.navigateToMySent
import com.aritxonly.bdfun.navigateToLogin
import com.aritxonly.bdfun.navigateToLibrary
import com.aritxonly.bdfun.navigateToHistory
import com.aritxonly.bdfun.navigateToFeed
import com.aritxonly.bdfun.navigateToCache
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.pager.PageSize
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.Surface
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import com.aritxonly.teakui.chrome.TrackTeakPageScroll
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.icons.lucide.Heart
import com.aritxonly.teakui.icons.lucide.HeartFilled
import androidx.compose.ui.Alignment
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import com.aritxonly.bdfun.core.model.user.UserProfile
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.ui.FeedScreen
import com.aritxonly.bdfun.ui.MineScreen
import com.aritxonly.bdfun.ui.MusicAddToPlaylistSheet
import com.aritxonly.bdfun.ui.homeTopBarHeight
import com.aritxonly.bdfun.account.HyperSonaAccountStore
import com.aritxonly.bdfun.account.HyperSonaProvider
import com.aritxonly.bdfun.ui.HyperSonaAboutAccount
import com.aritxonly.bdfun.ui.HyperSonaAboutPage
import com.aritxonly.bdfun.account.DynamicPlaylistKind
import com.aritxonly.bdfun.account.DynamicPlaylistResult
import com.aritxonly.bdfun.account.HyperSonaAuthBackend
import com.aritxonly.bdfun.account.HyperSonaTrack
import com.aritxonly.bdfun.account.MusicPlayback
import com.aritxonly.bdfun.account.MusicQueueItem
import com.aritxonly.bdfun.ui.rememberOneTakeAnchor
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue
import androidx.compose.ui.util.lerp

@androidx.compose.runtime.Stable
internal data class DynamicTabPagerBindings(
    val tab: String = "all",
    /** 顶部分段点击计数：点当前项也要能退出 UP 模式。 */
    val clickTick: Int = 0,
    val onTabChange: (String) -> Unit = {},
    val onPositionChange: (Float) -> Unit = {},
)

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun MainTabPager(
    pager: MainTabMotion,
    homeFeed: com.aritxonly.bdfun.feature.home.presentation.HomeFeedState,
    session: UserProfile?, settings: SettingsBindings, dynamicRefreshTick: Int,
    mineList: androidx.compose.foundation.lazy.LazyListState,
    homePageScrollState: com.aritxonly.teakui.chrome.TeakPageScrollState,
    playlistPageScrollState: com.aritxonly.teakui.chrome.TeakPageScrollState = homePageScrollState,
    localPageScrollState: com.aritxonly.teakui.chrome.TeakPageScrollState = homePageScrollState,
    homeSection: Int = 0,
    homeInteractive: Boolean = true,
    onHomeSectionChange: (Int) -> Unit = {},
    onHomeSectionPositionChange: (Float) -> Unit = {},
    dynamic: DynamicTabPagerBindings = DynamicTabPagerBindings(),
    platformSwitchTick: Int = 0,
    /** UP 页一镜到底进度：主壳顶部动态分段和页面内容共用同一条时间线。 */
    onDynamicUpProgress: (Float) -> Unit = {},
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val homeAutoPlay = remember(settings.homeLargeAutoPlay, settings.homeLargeAutoPlayMuted, settings.homeLargeAutoPlayQuality) {
        com.aritxonly.bdfun.feature.home.presentation.HomeLargeCardAutoPlay(
            enabled = settings.homeLargeAutoPlay,
            muted = settings.homeLargeAutoPlayMuted,
            quality = settings.homeLargeAutoPlayQuality,
            onToggleMuted = { settings.homeLargeAutoPlayMuted = !settings.homeLargeAutoPlayMuted },
        )
    }
    val topBarHeight = homeTopBarHeight(settings.interfaceStyle)
    var retainedPages by remember(pager) { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(pager) {
        // 先让当前页出首帧，再保留三个底栏页面，避免切换第一帧同时新建两棵页面树。
        withFrameNanos { }
        withFrameNanos { }
        retainedPages = 1
        withFrameNanos { }
        withFrameNanos { }
        retainedPages = pager.pageCount - 1
    }
    MainTabLayers(pager, retainedPages) { page ->
        when (page) {
            0 -> androidx.compose.runtime.key(settings.homeChannels, settings.homeChannelOrder) { HomeSectionPager(
                homeSection = homeSection,
                onSectionChange = onHomeSectionChange,
                onSectionPositionChange = onHomeSectionPositionChange,
                homeFeed = homeFeed,
                session = session,
                settings = settings,
                topBarHeight = topBarHeight,
                interactive = homeInteractive && pager.settledPage == 0,
                context = context,
                homeAutoPlay = homeAutoPlay,
                platformSwitchTick = platformSwitchTick,
                homePageScrollState = homePageScrollState,
                playlistPageScrollState = playlistPageScrollState,
                localPageScrollState = localPageScrollState,
            ) }

            1 -> MainMineTab(session, settings, mineList)

            else -> MainMineTab(session, settings, mineList)
        }
    }
}

/**
 * 首页五段：推荐 / 直播 / 番剧 / 热门 / 影视。
 *
 * 和底栏主 tab 一样用 HorizontalPager，但这里才是手指左右划动切换的地方；
 * 顶部胶囊点选与滑动共用同一个 pager 状态，两边的选中态不会打架。
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun HomeSectionPager(
    homeSection: Int,
    onSectionChange: (Int) -> Unit,
    onSectionPositionChange: (Float) -> Unit,
    homeFeed: com.aritxonly.bdfun.feature.home.presentation.HomeFeedState,
    session: UserProfile?,
    settings: SettingsBindings,
    topBarHeight: androidx.compose.ui.unit.Dp,
    interactive: Boolean,
    context: android.content.Context,
    homeAutoPlay: com.aritxonly.bdfun.feature.home.presentation.HomeLargeCardAutoPlay,
    platformSwitchTick: Int,
    homePageScrollState: com.aritxonly.teakui.chrome.TeakPageScrollState,
    playlistPageScrollState: com.aritxonly.teakui.chrome.TeakPageScrollState,
    localPageScrollState: com.aritxonly.teakui.chrome.TeakPageScrollState,
) {
    val channels = remember(settings.homeChannels, settings.homeChannelOrder) {
        com.aritxonly.bdfun.core.domain.HomeChannelPolicy.ordered(settings.homeChannels, settings.homeChannelOrder)
    }
    val latestSection by androidx.compose.runtime.rememberUpdatedState(homeSection)
    val latestOnSectionChange by androidx.compose.runtime.rememberUpdatedState(onSectionChange)
    val latestOnPositionChange by androidx.compose.runtime.rememberUpdatedState(onSectionPositionChange)
    val sectionPager = rememberPagerState(
        initialPage = channels.indexOfFirst { it.ordinal == homeSection }.coerceAtLeast(0),
        pageCount = { channels.size },
    )
    // 顶栏点选触发的滚动期间，不要把手滑经过的中间页当成用户选择同步回去。
    var programmatic by remember { mutableStateOf(false) }
    // 顶部胶囊点选：只改 shell 状态，这里统一负责动画过去。
    LaunchedEffect(homeSection) {
        val target = channels.indexOfFirst { it.ordinal == homeSection }.coerceAtLeast(0)
        // 手势落页回写会改变 homeSection；若此时用户已开始下一次拖动，
        // 不要因偏移非零再发一条程序动画抢占手势。
        if (sectionPager.settledPage != target ||
            (!sectionPager.isScrollInProgress && sectionPager.currentPageOffsetFraction != 0f)) {
            programmatic = true
            try {
                // 顶栏点选和横滑松手共用同一条曲线。
                sectionPager.animateScrollToPage(
                    target,
                    animationSpec = PageClickSpec,
                )
            } finally {
                programmatic = false
            }
        }
    }
    // 手指划到哪一段，就把选中态同步回 shell（顶栏胶囊、回到顶部、刷新入口都读它）。
    LaunchedEffect(sectionPager) {
        snapshotFlow { sectionPager.settledPage }.collect { page ->
            val id = channels[page].ordinal
            if (!programmatic && id != latestSection) latestOnSectionChange(id)
        }
    }
    // 顶栏指示器要跟手指走：把 pager 的连续位置每帧同步给 shell，而不是等落页才跳。
    LaunchedEffect(sectionPager) {
        snapshotFlow {
            (sectionPager.currentPage + sectionPager.currentPageOffsetFraction).coerceIn(0f, channels.lastIndex.toFloat())
        }.collect { latestOnPositionChange(it) }
    }
    WarmHomeNeighbors(sectionPager, channels, homeFeed, interactive)
    HorizontalPager(
        state = sectionPager,
        modifier = Modifier.fillMaxSize(),
        beyondViewportPageCount = 1,
        overscrollEffect = null,
    ) { page ->
        val section = channels[page].ordinal
        val active = interactive && sectionPager.settledPage == page
        HomeSectionContent(
            section, homeFeed, session, settings, topBarHeight, active, context, homeAutoPlay,
            platformSwitchTick, homePageScrollState, playlistPageScrollState, localPageScrollState,
        )
    }
}

@Composable
private fun HomeSectionContent(
    section: Int,
    homeFeed: com.aritxonly.bdfun.feature.home.presentation.HomeFeedState,
    session: UserProfile?, settings: SettingsBindings, topBarHeight: androidx.compose.ui.unit.Dp,
    interactive: Boolean, context: android.content.Context,
    homeAutoPlay: com.aritxonly.bdfun.feature.home.presentation.HomeLargeCardAutoPlay,
    platformSwitchTick: Int,
    homePageScrollState: com.aritxonly.teakui.chrome.TeakPageScrollState,
    playlistPageScrollState: com.aritxonly.teakui.chrome.TeakPageScrollState,
    localPageScrollState: com.aritxonly.teakui.chrome.TeakPageScrollState,
) {
    when (section) {
        1 -> com.aritxonly.bdfun.ui.MusicPlaylistTab(topBarHeight, platformSwitchTick, playlistPageScrollState)
        2 -> com.aritxonly.bdfun.ui.LocalMusicTab(topBarHeight, localPageScrollState)
        else -> MusicHomeCoverFlow(topBarHeight, platformSwitchTick, homePageScrollState)
    }
}

private data class HomeMusicShortcut(val title: String, val subtitle: String, val kind: DynamicPlaylistKind)

private val homeMusicShortcuts = listOf(
    HomeMusicShortcut("排行榜", "热门榜单", DynamicPlaylistKind.RANKING),
    HomeMusicShortcut("雷达推荐", "发现新音乐", DynamicPlaylistKind.RADAR_RECOMMENDATION),
    HomeMusicShortcut("每日推荐", "为你精选", DynamicPlaylistKind.DAILY_RECOMMENDATION),
    HomeMusicShortcut("我喜欢", "喜欢的歌曲", DynamicPlaylistKind.LIKED_SONGS),
    HomeMusicShortcut("红心电台", "私人电台", DynamicPlaylistKind.HEART_RADIO),
)

/** Cover Flow transform adapted from Ali0092/ComposeCarouselSlider (Apache-2.0). */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun MusicHomeCoverFlow(
    topBarHeight: androidx.compose.ui.unit.Dp,
    platformSwitchTick: Int,
    homePageScrollState: com.aritxonly.teakui.chrome.TeakPageScrollState,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val coverFlowCameraDistance = 14f * density.density
    val colors = MiuixTheme.colorScheme
    val store = remember { HyperSonaAccountStore(context.applicationContext) }
    val backend = remember { runCatching { HyperSonaAuthBackend.get(context.applicationContext) }.getOrNull() }
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    TrackTeakPageScroll(scrollState, homePageScrollState)
    var provider by remember(platformSwitchTick) { mutableStateOf(store.activeProvider()) }
    val accountProfile = store.providerProfile(provider)
    val accountKey = "${accountProfile.displayName.orEmpty()}|${accountProfile.avatarUrl.orEmpty()}"
    val cacheKey = remember(provider, accountKey) { MusicHomeSessionCache.key(provider, accountKey) }
    val cachedSnapshot = remember(cacheKey) { MusicHomeSessionCache.get(cacheKey) }
    var playlists by remember(cacheKey) { mutableStateOf(cachedSnapshot?.playlists.orEmpty()) }
    var likedTrackIds by remember(cacheKey) { mutableStateOf(cachedSnapshot?.likedTrackIds.orEmpty()) }
    var homeRefreshing by remember(cacheKey) { mutableStateOf(false) }
    var addToPlaylistTrack by remember(provider) { mutableStateOf<HyperSonaTrack?>(null) }
    var pendingFavoriteIds by remember(provider) { mutableStateOf<Set<String>>(emptySet()) }

    fun likedIdsOf(loaded: Map<DynamicPlaylistKind, DynamicPlaylistResult>): Set<String> =
        (loaded[DynamicPlaylistKind.LIKED_SONGS] as? DynamicPlaylistResult.Available)
            ?.playlist?.tracks?.mapTo(mutableSetOf()) { track ->
                if (provider == HyperSonaProvider.KUGOU) track.playbackId?.takeIf(String::isNotBlank) ?: track.id
                else track.id
            }.orEmpty()

    suspend fun fetchHome(): Map<DynamicPlaylistKind, DynamicPlaylistResult> = withContext(Dispatchers.IO) {
        if (com.aritxonly.bdfun.BuildConfig.DEBUG) {
            com.aritxonly.bdfun.data.LogCollector.record("MUSIC_HOME", "load provider=${provider.name}")
        }
        homeMusicShortcuts.associate { shortcut ->
            shortcut.kind to (backend?.homePlaylist(provider, shortcut.kind)
                ?: DynamicPlaylistResult.Failed("账号服务暂时不可用"))
        }
    }

    // 只在本次打开后第一次进入或平台/账号变化时自动加载；切回首页不重复请求。
    LaunchedEffect(provider, cacheKey) {
        val cached = MusicHomeSessionCache.get(cacheKey)
        if (cached != null) {
            playlists = cached.playlists
            likedTrackIds = cached.likedTrackIds
            return@LaunchedEffect
        }
        val loaded = fetchHome()
        val snapshot = MusicHomeSnapshot(loaded, likedIdsOf(loaded))
        MusicHomeSessionCache.put(cacheKey, snapshot)
        playlists = snapshot.playlists
        likedTrackIds = snapshot.likedTrackIds
    }

    fun refreshHome() {
        if (homeRefreshing) return
        homeRefreshing = true
        scope.launch {
            val loaded = fetchHome()
            val snapshot = MusicHomeSnapshot(loaded, likedIdsOf(loaded))
            MusicHomeSessionCache.put(cacheKey, snapshot)
            playlists = snapshot.playlists
            likedTrackIds = snapshot.likedTrackIds
            homeRefreshing = false
        }
    }
    val pager = rememberPagerState(
        initialPage = homeMusicShortcuts.indexOfFirst { it.kind == DynamicPlaylistKind.DAILY_RECOMMENDATION }
            .coerceAtLeast(0),
        pageCount = { homeMusicShortcuts.size },
    )
    Box(Modifier.fillMaxSize()) {
    com.aritxonly.bdfun.feature.home.presentation.AppPullToRefresh(
        isRefreshing = homeRefreshing,
        onRefresh = { refreshHome() },
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(top = topBarHeight),
    ) {
    Column(Modifier.fillMaxSize().verticalScroll(scrollState).padding(top = topBarHeight + 14.dp, bottom = 18.dp)) {
      BoxWithConstraints(Modifier.fillMaxWidth().height(248.dp)) {
        val cardWidth = minOf(maxWidth * 0.68f, 248.dp)
        // 宽屏下按两侧旋转卡片的实际投影宽度重新排版，使中心卡与相邻卡、
        // 相邻卡与外卡之间的视觉间距一致；手机保持原 coverflow 参数。
        val balancedWide = maxWidth >= 600.dp
        val cardInset = 6.dp
        val layerWidthDp = (cardWidth - cardInset * 2).coerceAtLeast(0.dp)
        val projectedWidthDp = layerWidthDp * 0.525f
        val uniformGapDp = ((maxWidth * 0.94f - (layerWidthDp + projectedWidthDp * 4f)) / 4f)
            .coerceIn(6.dp, 24.dp)
        HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxWidth().height(230.dp).graphicsLayer { translationY = 23.dp.toPx() },
            pageSize = PageSize.Fixed(cardWidth),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = (maxWidth - cardWidth) / 2),
            pageSpacing = 0.dp,
            beyondViewportPageCount = 2,
            key = { homeMusicShortcuts[it].title },
        ) { page ->
            val rawOffset = (page - pager.currentPage) - pager.currentPageOffsetFraction
            val offset = rawOffset.coerceIn(-2f, 2f)
            val distance = offset.absoluteValue
            val item = homeMusicShortcuts[page]
            val playlistResult = playlists[item.kind]
            val firstCover = (playlistResult as? DynamicPlaylistResult.Available)?.playlist?.tracks?.firstOrNull()?.coverUrl
            val oneTake = rememberOneTakeAnchor()
            Surface(
                modifier = Modifier
                    .width(cardWidth)
                    .height(190.dp)
                    .padding(horizontal = 6.dp, vertical = 8.dp)
                    .zIndex(1f - distance)
                    .graphicsLayer {
                        rotationY = -offset.coerceIn(-1f, 1f) * 55f
                        cameraDistance = coverFlowCameraDistance
                        val scale = lerp(0.78f, 1f, 1f - distance.coerceIn(0f, 1f))
                        scaleX = scale
                        scaleY = scale
                        translationX = if (balancedWide) {
                            val gapPx = uniformGapDp.toPx()
                            val insetPx = cardInset.toPx()
                            val projectedWidthPx = size.width * 0.525f
                            // 相邻卡（d=1）移出中心卡边缘 gap；外卡（d=2）再按投影宽度
                            // 和 gap 回拉，避免原线性公式让外卡重叠相邻卡。
                            val neighborShift = gapPx - 2f * insetPx
                            val outerShift = 2f * gapPx + projectedWidthPx - size.width - 4f * insetPx
                            // 用原始页偏移：第 3 张及更外侧同屏卡片继续按等步长排布，
                            // 否则偏移被夹到 2 后会在首/末页留下明显偏大的空隙。
                            val d = rawOffset.absoluteValue
                            val shift = if (d <= 1f) {
                                d * neighborShift
                            } else {
                                neighborShift + (d - 1f) * (outerShift - neighborShift)
                            }
                            val direction = if (rawOffset < 0f) -1f else 1f
                            direction * shift
                        } else {
                            -offset * size.width * 0.35f
                        }
                        transformOrigin = TransformOrigin(if (offset < 0f) 1f else 0f, 0.5f)
                    }
                    .clip(RoundedCornerShape(26.dp))
                    .then(oneTake.modifier)
                    .clickable {
                        val intent = android.content.Intent(context, MusicPlaylistActivity::class.java)
                            .putExtra(MusicPlaylistActivity.EXTRA_PROVIDER, provider.name)
                            .putExtra(MusicPlaylistActivity.EXTRA_KIND, item.kind.name)
                        oneTake.openActivity(context, intent, with(density) { 26.dp.toPx() }, colors.background.toArgb()) {
                            context.startActivity(intent)
                        }
                    },
                shape = RoundedCornerShape(26.dp),
                color = MiuixTheme.colorScheme.surfaceContainer,
                tonalElevation = 3.dp,
            ) {
                Box(Modifier.fillMaxSize()) {
                    if (!firstCover.isNullOrBlank()) {
                        AsyncImage(firstCover, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.16f), Color.Black.copy(alpha = 0.72f)))))
                    Column(
                        Modifier.fillMaxSize().padding(20.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(item.subtitle, color = Color.White.copy(alpha = 0.82f), fontSize = 13.sp)
                        Column(horizontalAlignment = Alignment.Start, modifier = Modifier.fillMaxWidth()) {
                            Text(item.title, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
                            val status = when (playlistResult) {
                                is DynamicPlaylistResult.Available -> playlistResult.playlist.tracks.firstOrNull()?.let { "${it.title} · ${it.artist}" } ?: "歌单暂无歌曲"
                                DynamicPlaylistResult.NotConnected -> "登录当前平台后显示歌单"
                                DynamicPlaylistResult.NotImplemented -> "当前平台暂未开放此歌单接口"
                                is DynamicPlaylistResult.Failed -> playlistResult.message
                                null -> "正在读取当前平台歌单…"
                            }
                            Text(status, color = Color.White.copy(alpha = 0.78f), fontSize = 12.sp, maxLines = 1, modifier = Modifier.padding(top = 7.dp))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                            repeat(homeMusicShortcuts.size) { index ->
                                Box(Modifier.padding(horizontal = 3.dp).size(if (page == index) 14.dp else 5.dp, 5.dp)
                                    .clip(RoundedCornerShape(99.dp)).background(if (page == index) Color.White else Color.White.copy(alpha = 0.48f)))
                            }
                        }
                    }
                }
            }
        }
      }
        val dailyTracks = (playlists[DynamicPlaylistKind.DAILY_RECOMMENDATION] as? DynamicPlaylistResult.Available)
            ?.playlist?.tracks.orEmpty()
        val rankingTracks = (playlists[DynamicPlaylistKind.RANKING] as? DynamicPlaylistResult.Available)
            ?.playlist?.tracks.orEmpty()
        val favoriteKey: (HyperSonaTrack) -> String = { track ->
            if (provider == HyperSonaProvider.KUGOU) track.playbackId?.takeIf(String::isNotBlank) ?: track.id
            else track.id
        }
        val playTracks: (List<HyperSonaTrack>, Int) -> Unit = { tracks, index ->
            if (index in tracks.indices) {
                val queue = tracks.map { track -> MusicQueueItem(provider, track, url = "") }
                runCatching { MusicPlayback.playQueue(context, queue, index) }
                    .onFailure { android.widget.Toast.makeText(context, "歌曲播放失败", android.widget.Toast.LENGTH_SHORT).show() }
            }
        }
        val toggleLike: (HyperSonaTrack, Boolean) -> Unit = toggle@{ track, liked ->
            val key = favoriteKey(track)
            if (key in pendingFavoriteIds) return@toggle
            scope.launch {
                pendingFavoriteIds = pendingFavoriteIds + key
                try {
                    val saved = runCatching { backend?.setTrackLiked(provider, track, liked) == true }.getOrDefault(false)
                    if (saved) {
                        val next = if (liked) likedTrackIds + key else likedTrackIds - key
                        likedTrackIds = next
                        MusicHomeSessionCache.updateLiked(cacheKey, next)
                    }
                    else android.widget.Toast.makeText(context, "收藏同步失败，请检查账号或网络", android.widget.Toast.LENGTH_SHORT).show()
                } finally {
                    pendingFavoriteIds = pendingFavoriteIds - key
                }
            }
        }
        HomeMusicTrackList(
            "每日推荐", dailyTracks, likedTrackIds, pendingFavoriteIds,
            onTrackClick = { index -> playTracks(dailyTracks, index) },
            onToggleLike = toggleLike, favoriteKey = favoriteKey,
            onTrackLongPress = { track ->
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                addToPlaylistTrack = track
            },
        )
        HomeMusicTrackList(
            "排行榜", rankingTracks, likedTrackIds, pendingFavoriteIds,
            onTrackClick = { index -> playTracks(rankingTracks, index) },
            onToggleLike = toggleLike, favoriteKey = favoriteKey,
            onTrackLongPress = { track ->
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                addToPlaylistTrack = track
            },
        )
    }
    }
        MusicAddToPlaylistSheet(
            visible = addToPlaylistTrack != null,
            provider = provider,
            track = addToPlaylistTrack,
            onDismiss = { addToPlaylistTrack = null },
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun HomeMusicTrackList(
    title: String,
    tracks: List<HyperSonaTrack>,
    likedTrackIds: Set<String>,
    pendingFavoriteIds: Set<String>,
    onTrackClick: (Int) -> Unit,
    onToggleLike: (HyperSonaTrack, Boolean) -> Unit,
    favoriteKey: (HyperSonaTrack) -> String,
    onTrackLongPress: (HyperSonaTrack) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 8.dp)) {
        Text(title, color = MiuixTheme.colorScheme.onBackground, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
        if (tracks.isEmpty()) {
            Text("登录当前平台后显示歌曲", color = MiuixTheme.colorScheme.onBackgroundVariant, fontSize = 13.sp,
                modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
        } else {
            tracks.take(8).forEachIndexed { index, track ->
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .combinedClickable(
                            onClick = { onTrackClick(index) },
                            onLongClick = { onTrackLongPress(track) },
                        )
                        .padding(vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (!track.coverUrl.isNullOrBlank()) {
                        AsyncImage(track.coverUrl, null, Modifier.size(48.dp).clip(RoundedCornerShape(9.dp)), contentScale = ContentScale.Crop)
                    } else {
                        Box(Modifier.size(48.dp).clip(RoundedCornerShape(9.dp)).background(MiuixTheme.colorScheme.surfaceContainerHigh))
                    }
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(track.title, color = MiuixTheme.colorScheme.onBackground, fontSize = 14.sp, maxLines = 1)
                        Text(track.artist.ifBlank { track.album.ifBlank { "未知歌手" } },
                            color = MiuixTheme.colorScheme.onBackgroundVariant, fontSize = 12.sp, maxLines = 1,
                            modifier = Modifier.padding(top = 3.dp))
                    }
                    androidx.compose.foundation.layout.Box(
                        Modifier.size(40.dp).clickable(enabled = favoriteKey(track) !in pendingFavoriteIds) {
                            onToggleLike(track, favoriteKey(track) !in likedTrackIds)
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        AppGlyph(if (favoriteKey(track) in likedTrackIds) teakIcons.HeartFilled else teakIcons.Heart,
                            tint = if (favoriteKey(track) in likedTrackIds) Color(0xFFE53955)
                            else MiuixTheme.colorScheme.onBackgroundVariant, size = 19.dp)
                    }
                }
                if (index < minOf(tracks.size, 8) - 1) {
                    Box(Modifier.fillMaxWidth().padding(start = 60.dp).height(0.5.dp).background(MiuixTheme.colorScheme.onBackground.copy(alpha = 0.08f)))
                }
            }
        }
    }
}

@Composable
private fun MusicChannelPage(title: String, message: String, topBarHeight: androidx.compose.ui.unit.Dp) {
    androidx.compose.foundation.layout.Column(
        modifier = androidx.compose.ui.Modifier
            .fillMaxSize()
            .padding(top = topBarHeight + 24.dp, start = 20.dp, end = 20.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Top,
        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
    ) {
        androidx.compose.material3.Text(title, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        androidx.compose.material3.Text(
            message,
            modifier = androidx.compose.ui.Modifier.padding(top = 12.dp),
            color = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.onBackgroundVariant,
            fontSize = 13.sp,
        )
    }
}

@Composable
private fun MainMineTab(session: UserProfile?, settings: SettingsBindings, mineList: androidx.compose.foundation.lazy.LazyListState) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val accountStore = remember { HyperSonaAccountStore(context.applicationContext) }
    var resumeToken by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) resumeToken++ }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val active = remember(resumeToken) { accountStore.activeProvider() }
    val accounts = remember(resumeToken, active) {
        HyperSonaProvider.values().map { provider ->
            val profile = accountStore.providerProfile(provider)
            HyperSonaAboutAccount(
                provider = provider,
                displayName = profile.displayName,
                summary = if (profile.displayName.isNullOrBlank()) "未登录" else "已登录",
                connected = !profile.displayName.isNullOrBlank() || !profile.avatarUrl.isNullOrBlank(),
                active = provider == active,
                onOpen = { navigateToLogin(context, provider) },
            )
        }
    }
    HyperSonaAboutPage(
        accounts = accounts,
        onOpenDeveloper = { url -> runCatching { openInAppWebPage(context, url) } },
        onOpenUserNotice = { navigateToUserNotice(context) },
        onOpenCredits = { navigateToCredits(context) },
        onOpenProject = { runCatching { openInAppWebPage(context, "https://github.com/TerryMifan0406/HyperSona-bdmusic") } },
    )
}
