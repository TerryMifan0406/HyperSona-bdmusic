package com.aritxonly.bdfun

import com.aritxonly.teakui.theme.TeakStyle

import com.aritxonly.bdfun.navigateToLogin
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.aritxonly.bdfun.account.HyperSonaAccountStore
import com.aritxonly.bdfun.account.HyperSonaAuthBackend
import com.aritxonly.bdfun.account.HyperSonaProvider
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.ui.HomeTopBar
import com.aritxonly.bdfun.ui.HomeTopBarContent
import com.aritxonly.bdfun.ui.HomeTopBarSearch
import com.aritxonly.bdfun.ui.HomeTopBarActions
import com.aritxonly.bdfun.ui.HomeTopBarTabs
import com.aritxonly.bdfun.ui.rememberTeakHaptics
import com.musicfusion.platform.kugou.KugouAccountState
import com.musicfusion.platform.netease.NeteaseAccountState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun MainHomeBarContent(settings: SettingsBindings, shell: MainShellState, bottomSearch: Boolean = false, tabsCollapseProgress: () -> Float = { 0f }, resultActions: (@Composable () -> Unit)? = null, onSwitchPlatform: () -> Unit = {}) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val density = LocalDensity.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val ui = shell.ui
    val accountStore = remember { HyperSonaAccountStore(context.applicationContext) }
    var platformResumeToken by remember { mutableStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) platformResumeToken++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val activePlatform = remember(platformResumeToken, ui.platformSwitchTick) { accountStore.activeProvider() }
    var platformProfile by remember(platformResumeToken, activePlatform) {
        mutableStateOf(accountStore.providerProfile(activePlatform))
    }
    // 账号服务涉及 Android Keystore 和平台网络栈，不能阻塞或击穿首页首帧。
    // 设备安全存储不可用时保留缓存头像，账号页仍可单独显示具体错误。
    val authBackend = remember {
        runCatching { HyperSonaAuthBackend.get(context.applicationContext) }.getOrNull()
    }
    LaunchedEffect(platformResumeToken, activePlatform) {
        val backend = authBackend ?: return@LaunchedEffect
        val snapshot = withContext(Dispatchers.IO) {
            runCatching {
                when (activePlatform) {
                    HyperSonaProvider.KUGOU -> backend.kugouAccount.validate()
                    HyperSonaProvider.NETEASE -> backend.neteaseAccount.validate()
                    HyperSonaProvider.QQ -> backend.qqAccount.snapshot()
                }
            }.getOrNull()
        }
        val connected = when (snapshot) {
            is com.musicfusion.platform.kugou.KugouAccountSnapshot -> snapshot.state == KugouAccountState.CONNECTED || snapshot.state == KugouAccountState.IDENTITY_VERIFIED
            is com.musicfusion.platform.netease.NeteaseAccountSnapshot -> snapshot.state == NeteaseAccountState.CONNECTED
            is com.aritxonly.bdfun.account.QqAccountSnapshot -> snapshot.connected
            else -> false
        }
        if (connected) {
            val displayName = when (snapshot) {
                is com.musicfusion.platform.kugou.KugouAccountSnapshot -> snapshot.verifiedDisplayName
                is com.musicfusion.platform.netease.NeteaseAccountSnapshot -> snapshot.verifiedDisplayName
                is com.aritxonly.bdfun.account.QqAccountSnapshot -> snapshot.displayName
                else -> null
            }
            val avatarUrl = when (snapshot) {
                is com.musicfusion.platform.kugou.KugouAccountSnapshot -> snapshot.avatarUrl
                is com.musicfusion.platform.netease.NeteaseAccountSnapshot -> snapshot.avatarUrl
                is com.aritxonly.bdfun.account.QqAccountSnapshot -> snapshot.avatarUrl
                else -> null
            }
            accountStore.saveProviderProfile(activePlatform, displayName, avatarUrl)
            platformProfile = accountStore.providerProfile(activePlatform)
        }
    }
    val platformLogoRes = when (activePlatform) {
        HyperSonaProvider.KUGOU -> R.drawable.platform_kugou
        HyperSonaProvider.NETEASE -> R.drawable.platform_netease
        HyperSonaProvider.QQ -> R.drawable.platform_qq
    }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val channels = com.aritxonly.bdfun.core.domain.HomeChannelPolicy.ordered(settings.homeChannels, settings.homeChannelOrder)
    val channelIndex = channels.indexOfFirst { it.ordinal == ui.homeSection }.coerceAtLeast(0)
    val input = shell.searchInput(bottomSearch)
    val session = shell.feeds.session
    val tabPagerState = shell.navigation.pager
    val appScope = shell.navigation.scope
    val searchChrome = shell.chrome.search
    val haptics = rememberTeakHaptics()
    val searchWindowColor = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.background.toArgb()
    val searchAnchorRadiusPx = with(density) {
        com.aritxonly.teakui.chrome.TeakChromeDefaults.currentTopBarButtonSize.toPx() / 2f
    }
    val tabs = homeBarTabs(
        settings = settings, channels = channels, channelIndex = channelIndex,
        position = ui.homeSectionPosition, bottomSearch = bottomSearch,
    ) { haptics.tap(); ui.homeSection = channels[it].ordinal }
    // 搜索框里贴视频链接时直接跳视频；普通关键词才进入搜索结果。
    val submitWord = rememberSearchLinkSubmitter(context) { word ->
        settings.addSearchHistory(word)
        input.changeSubmitted(word)
        keyboard?.hide()
    }
    HomeTopBar(
        content = HomeTopBarContent(
            profile = session,
            unreadCount = shell.feeds.unreadMessageCount,
            platformAvatarUrl = platformProfile.avatarUrl,
            platformLogoRes = platformLogoRes,
        ),
        search = HomeTopBarSearch(
            active = input.active,
            query = input.query,
            reveal = input.reveal,
            resultsVisible = input.active && input.submitted != null,
            autoFocus = !input.hadResults,
            focusRequested = if (bottomSearch) shell.bottom.searchFocusRequested else ui.searchFocusRequested,
        ),
        actions = HomeTopBarActions(
            onQueryChange = { input.changeQuery(it) },
            onSubmitSearch = {
            val word = input.query.trim()
            if (word.isNotEmpty()) submitWord(word)
        },
            onCancelSearch = { shell.searchInput(bottomSearch).goBack() },
            onClearQuery = { input.changeQuery("") },
            onSearch = {
            if (!ui.showSearch) haptics.searchTap()
            searchChrome.reset()
            ui.showSearch = true
            input.changeQuery("")
            input.changeSubmitted(null)
        },
            onOpenSearchWithAnchor = if (bottomSearch) null else { anchor ->
                haptics.searchTap()
                val intent = android.content.Intent(context, PortraitSearchActivity::class.java)
                    .putExtra(PortraitSearchActivity.EXTRA_HOME_TRANSITION, true)
                com.aritxonly.bdfun.TeakOneTake.openActivity(
                    context = context,
                    intent = intent,
                    anchor = anchor.screenRect(),
                    radiusPx = searchAnchorRadiusPx,
                    foregroundColor = searchWindowColor,
                    fallback = { context.startActivity(intent) },
                )
            },
            onFocusRequestConsumed = {
            if (bottomSearch) shell.bottom.searchFocusRequested = false else ui.searchFocusRequested = false
        },
            onOpenSearchPage = {
                haptics.searchTap()
                openSearchEditor(shell, bottomSearch, input, settings.animationsEnabled)
            },
            onOpenMessages = {},
            onSwitchPlatform = { haptics.tap(); onSwitchPlatform() },
          platformMenu = ui.platformMenu,
            onOpenProfile = {
            if (session == null && !(AppGraph.api.isLoggedIn &&
                (!AppGraph.session.resolved || AppGraph.session.refreshing))) navigateToLogin(context) else {
                ui.dynamicTabRequested = false
                shell.navigation.destinations.indexOfFirst { it.key == "mine" }
                    .takeIf { it >= 0 }
                    ?.let { ui.animateTab(appScope, tabPagerState, it) }
            }
        },
        ),
        tabs = tabs,
        resultActions = resultActions,
        tabsCollapseProgress = tabsCollapseProgress,
        singleRowSearchTabs = com.aritxonly.bdfun.ui.officialHomeBarSingleRow(settings.interfaceStyle),
        modifier = Modifier,
    )
}

/**
 * HyperOS 4：分段替换搜索框；哔哩哔哩（官方）与经典：搜索框保留，分段放在它下面一行。
 * 只做数据拼装，放在主函数外面，避免主函数体过长。
 */
private fun homeBarTabs(
    settings: SettingsBindings,
    channels: List<com.aritxonly.bdfun.core.model.home.HomeChannel>,
    channelIndex: Int,
    position: androidx.compose.runtime.State<Float>,
    bottomSearch: Boolean,
    onSelect: (Int) -> Unit,
): HomeTopBarTabs? = when {
    bottomSearch -> null
    TeakStyle.fromStoredValue(settings.interfaceStyle).layout.hasBottomSearch -> HomeTopBarTabs(
        options = channels.map { it.title }, selected = channelIndex, position = position, onSelect = onSelect,
    )
    // 哔哩哔哩（官方）布局：顶部分段不再直接绑 pager 连续位置，
    // 交给控件用和底栏同款的弹簧追选中项，切换时才有弹性。
    settings.interfaceStyle == 0 -> HomeTopBarTabs(
        options = channels.map { it.title }, selected = channelIndex,
        belowSearch = true, fillWidthOnPhone = true, onSelect = onSelect,
    )
    // 经典布局保持原来的连续位置跟随（下划线指示器）。
    settings.interfaceStyle == 1 -> HomeTopBarTabs(
        options = channels.map { it.title }, selected = channelIndex, position = position,
        belowSearch = true, onSelect = onSelect,
    )
    else -> null
}
