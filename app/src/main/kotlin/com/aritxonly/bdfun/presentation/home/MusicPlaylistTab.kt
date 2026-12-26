package com.aritxonly.bdfun.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.aritxonly.bdfun.MusicPlaylistActivity
import com.aritxonly.bdfun.account.HyperSonaAccountStore
import com.aritxonly.bdfun.account.HyperSonaAuthBackend
import com.aritxonly.bdfun.account.HyperSonaProvider
import com.aritxonly.bdfun.account.PlatformPlaylistCategory
import com.aritxonly.bdfun.account.PlatformPlaylistSummary
import com.aritxonly.bdfun.account.PlatformPlaylistsResult
import com.aritxonly.bdfun.navigateToLogin
import com.aritxonly.teakui.chrome.TeakLoadingIndicator
import com.aritxonly.teakui.chrome.TeakPageScrollState
import com.aritxonly.teakui.chrome.TrackTeakPageScroll
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.material.TeakSlotButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.LocalContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Playlist tab: all liked, user-created and collected playlists of the active account. */
@Composable
internal fun MusicPlaylistTab(
    topBarHeight: androidx.compose.ui.unit.Dp,
    platformSwitchTick: Int,
    homePageScrollState: TeakPageScrollState,
) {
    val context = LocalContext.current
    val store = remember { HyperSonaAccountStore(context.applicationContext) }
    val backend = remember { runCatching { HyperSonaAuthBackend.get(context.applicationContext) }.getOrNull() }
    val lifecycleOwner = LocalLifecycleOwner.current
    var resumeToken by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeToken++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var provider by remember { mutableStateOf(store.activeProvider()) }
    var result by remember { mutableStateOf<PlatformPlaylistsResult?>(null) }
    var loading by remember { mutableStateOf(false) }
    var refreshToken by remember { mutableIntStateOf(0) }
    LaunchedEffect(platformSwitchTick, resumeToken, refreshToken) {
        val active = store.activeProvider()
        if (active != provider) {
            provider = active
            result = null
        }
        loading = true
        val loaded = withContext(Dispatchers.IO) {
            backend?.allPlaylists(active) ?: PlatformPlaylistsResult.Failed("账号服务暂时不可用")
        }
        result = loaded
        loading = false
    }
    val gridState = rememberLazyGridState()
    TrackTeakPageScroll(gridState, homePageScrollState)
    val colors = MiuixTheme.colorScheme
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 156.dp),
        state = gridState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = statusBarTop + topBarHeight + 14.dp,
            bottom = 138.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "playlist-header", span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("全部歌单", color = colors.onBackground, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    val countText = (result as? PlatformPlaylistsResult.Available)?.playlists?.size
                    Text(
                        text = "${providerLabel(provider)} · " + (countText?.let { "共 $it 个歌单" } ?: "我喜欢 / 自建 / 收藏"),
                        color = colors.onBackgroundVariant,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }
                TeakSlotButton(
                    onClick = { refreshToken++ },
                    enabled = !loading,
                    minWidth = 1.dp,
                    minHeight = 36.dp,
                    insideMargin = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    AppGlyph(teakIcons.Refresh, tint = LocalContentColor.current, size = 16.dp)
                    Spacer(Modifier.width(5.dp))
                    Text("刷新", fontSize = 13.sp)
                }
            }
        }
        when (val loaded = result) {
            null -> item(key = "playlist-loading", span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().height(220.dp), contentAlignment = Alignment.Center) {
                    TeakLoadingIndicator(label = "正在读取歌单…")
                }
            }
            PlatformPlaylistsResult.NotConnected -> item(key = "playlist-login", span = { GridItemSpan(maxLineSpan) }) {
                PlaylistMessagePanel(
                    title = "请先登录${providerLabel(provider)}",
                    message = "登录后即可查看该账号的我喜欢、自建歌单与收藏歌单。",
                    actionLabel = "登录${providerLabel(provider)}",
                    onAction = { navigateToLogin(context, provider) },
                )
            }
            is PlatformPlaylistsResult.Failed -> item(key = "playlist-failed", span = { GridItemSpan(maxLineSpan) }) {
                PlaylistMessagePanel(
                    title = "歌单读取失败",
                    message = loaded.message,
                    actionLabel = "重新加载",
                    onAction = { refreshToken++ },
                )
            }
            is PlatformPlaylistsResult.Available -> {
                if (loaded.playlists.isEmpty()) {
                    item(key = "playlist-empty", span = { GridItemSpan(maxLineSpan) }) {
                        PlaylistMessagePanel(
                            title = "暂无歌单",
                            message = "当前账号还没有可用歌单，稍后刷新再试。",
                            actionLabel = "刷新",
                            onAction = { refreshToken++ },
                        )
                    }
                } else {
                    items(
                        items = loaded.playlists,
                        key = { "${it.id}:${it.listId.orEmpty()}:${it.collectionId.orEmpty()}" },
                    ) { playlist ->
                        MusicPlaylistCard(
                            title = playlist.title,
                            subtitle = "${playlist.trackCount} 首歌曲",
                            coverUrl = playlist.coverUrl,
                            badge = playlistCategoryLabel(playlist.category),
                            intentFactory = { current ->
                                MusicPlaylistActivity.platformIntent(current, provider, playlist)
                            },
                        )
                    }
                }
            }
        }
    }
}

private fun playlistCategoryLabel(category: PlatformPlaylistCategory): String = when (category) {
    PlatformPlaylistCategory.LIKED -> "我喜欢"
    PlatformPlaylistCategory.CREATED -> "自建歌单"
    PlatformPlaylistCategory.COLLECTED -> "收藏歌单"
    PlatformPlaylistCategory.OTHER -> "歌单"
}

private fun providerLabel(provider: HyperSonaProvider): String = when (provider) {
    HyperSonaProvider.KUGOU -> "酷狗音乐"
    HyperSonaProvider.NETEASE -> "网易云音乐"
    HyperSonaProvider.QQ -> "QQ 音乐"
}

@Composable
internal fun PlaylistMessagePanel(
    title: String,
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val colors = MiuixTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(colors.surfaceContainer.copy(alpha = 0.92f))
            .padding(horizontal = 24.dp, vertical = 30.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppGlyph(teakIcons.Playlist, tint = colors.onBackgroundVariant, size = 42.dp)
        Spacer(Modifier.height(12.dp))
        Text(title, color = colors.onBackground, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(
            text = message,
            color = colors.onBackgroundVariant,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(18.dp))
            TeakSlotButton(onClick = onAction) {
                AppGlyph(teakIcons.ArrowRight, tint = LocalContentColor.current, size = 18.dp)
                Spacer(Modifier.width(6.dp))
                Text(actionLabel, fontSize = 14.sp)
            }
        }
    }
}

/**
 * Flow-mix style playlist card. Open uses the same PixelCopy one-take anchor as the home
 * CoverFlow cards so both remote playlists and local playlists share the native open motion.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun MusicPlaylistCard(
    title: String,
    subtitle: String,
    coverUrl: String?,
    badge: String?,
    intentFactory: (Context) -> Intent,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val colors = MiuixTheme.colorScheme
    val oneTake = rememberOneTakeAnchor()
    val shape = RoundedCornerShape(26.dp)
    Surface(
        modifier = modifier.fillMaxWidth().height(188.dp)
            .clip(shape)
            .then(oneTake.modifier)
            .combinedClickable(
                onClick = {
                    val intent = intentFactory(context)
                    oneTake.openActivity(
                        context = context,
                        intent = intent,
                        radiusPx = with(density) { 26.dp.toPx() },
                        backgroundColor = colors.background.toArgb(),
                    ) { context.startActivity(intent) }
                },
                onLongClick = onLongClick,
            ),
        shape = shape,
        color = colors.surfaceContainer,
        tonalElevation = 3.dp,
    ) {
        Box(Modifier.fillMaxSize()) {
            if (!coverUrl.isNullOrBlank()) {
                AsyncImage(
                    model = coverUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize().background(
                        Brush.linearGradient(listOf(Color(0xFF4F6EF7), Color(0xFF8A63E8), Color(0xFFE35C9A))),
                    ),
                    contentAlignment = Alignment.Center,
                ) {
                    AppGlyph(teakIcons.Playlist, tint = Color.White.copy(alpha = 0.92f), size = 44.dp)
                }
            }
            Box(
                modifier = Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.08f),
                            Color.Black.copy(alpha = 0.18f),
                            Color.Black.copy(alpha = 0.82f),
                        ),
                    ),
                ),
            )
            Column(
                modifier = Modifier.fillMaxSize().padding(14.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                if (badge != null) {
                    Box(
                        modifier = Modifier.clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.32f))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = badge,
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                } else {
                    Spacer(Modifier.height(1.dp))
                }
                Column(Modifier.fillMaxWidth()) {
                    Text(
                        text = title,
                        color = Color.White,
                        fontSize = 17.sp,
                        lineHeight = 21.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = subtitle,
                        color = Color.White.copy(alpha = 0.82f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
