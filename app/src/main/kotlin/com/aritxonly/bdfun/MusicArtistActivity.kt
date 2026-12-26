package com.aritxonly.bdfun

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aritxonly.bdfun.account.HyperSonaArtistPage
import com.aritxonly.bdfun.account.HyperSonaAuthBackend
import com.aritxonly.bdfun.account.HyperSonaArtistResult
import com.aritxonly.bdfun.account.HyperSonaProvider
import com.aritxonly.bdfun.account.MusicPlayback
import com.aritxonly.bdfun.account.MusicQueueItem
import com.aritxonly.bdfun.presentation.common.pullrefresh.HomePullRefreshBox
import com.aritxonly.bdfun.setSessionContent as setContent
import com.aritxonly.bdfun.ui.ArtistBioCard
import com.aritxonly.bdfun.ui.ArtistHero
import com.aritxonly.bdfun.ui.ArtistSongRow
import com.aritxonly.bdfun.ui.TeakBareTheme
import com.aritxonly.teakui.chrome.TeakLargeTitle
import com.aritxonly.teakui.chrome.TeakLoadingIndicator
import com.aritxonly.teakui.chrome.TeakTopGlassButton
import com.aritxonly.teakui.chrome.teakGlassGlyphColor
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.material.LocalTeakBackdrop
import com.aritxonly.teakui.material.TeakSlotButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.LocalContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme

class MusicArtistActivity : VendorTransitionActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppGraph.ensure(applicationContext)
        val provider = runCatching {
            HyperSonaProvider.valueOf(
                intent.getStringExtra(EXTRA_PROVIDER).orEmpty(),
            )
        }.getOrDefault(HyperSonaProvider.KUGOU)
        val artistId = intent.getStringExtra(EXTRA_ARTIST_ID).orEmpty()
        val artistName = intent.getStringExtra(EXTRA_ARTIST_NAME).orEmpty()
        setContent {
            TeakBareTheme(AppGraph.settings) { _, _ ->
                MusicArtistContent(
                    provider = provider,
                    artistId = artistId,
                    artistName = artistName,
                    onBack = ::finish,
                )
            }
        }
    }

    companion object {
        private const val EXTRA_PROVIDER = "music_artist_provider"
        private const val EXTRA_ARTIST_ID = "music_artist_id"
        private const val EXTRA_ARTIST_NAME = "music_artist_name"

        fun artistIntent(
            context: Context,
            provider: HyperSonaProvider,
            artistId: String?,
            artistName: String,
        ): Intent = Intent(context, MusicArtistActivity::class.java).apply {
            putExtra(EXTRA_PROVIDER, provider.name)
            putExtra(EXTRA_ARTIST_ID, artistId.orEmpty())
            putExtra(EXTRA_ARTIST_NAME, artistName)
        }
    }
}

private sealed interface ArtistUiState {
    data object Loading : ArtistUiState
    data class Loaded(val page: HyperSonaArtistPage) : ArtistUiState
    data class Error(val message: String) : ArtistUiState
}

@Composable
private fun MusicArtistContent(
    provider: HyperSonaProvider,
    artistId: String,
    artistName: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var result by remember(provider, artistId, artistName) { mutableStateOf<HyperSonaArtistResult?>(null) }
    var loading by remember(provider, artistId, artistName) { mutableStateOf(true) }
    var reload by remember(provider, artistId, artistName) { mutableIntStateOf(0) }
    LaunchedEffect(provider, artistId, artistName, reload) {
        loading = true
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                HyperSonaAuthBackend.get(context.applicationContext)
                    .artistPage(provider, artistId, artistName)
            }.getOrElse { HyperSonaArtistResult.Failed("读取歌手主页失败，请稍后重试") }
        }
        result = loaded
        loading = false
    }
    val uiState: ArtistUiState = when (val current = result) {
        null -> ArtistUiState.Loading
        is HyperSonaArtistResult.Failed -> ArtistUiState.Error(current.message)
        is HyperSonaArtistResult.Success -> ArtistUiState.Loaded(current.page)
    }
    val listState = rememberLazyListState()
    val colors = MiuixTheme.colorScheme
    val backgroundColor = colors.background
    val backdrop = rememberLayerBackdrop {
        drawRect(backgroundColor)
        drawContent()
    }
    val avatarUrl = (uiState as? ArtistUiState.Loaded)?.page?.artist?.avatarUrl

    fun play(index: Int) {
        val page = (uiState as? ArtistUiState.Loaded)?.page ?: return
        if (page.songs.isEmpty()) return
        val queue = page.songs.map { track -> MusicQueueItem(provider, track, url = "") }
        val target = index.coerceIn(0, queue.lastIndex)
        MusicPlayback.playQueue(context, queue, target)
        context.startActivity(Intent(context, MusicPlayerActivity::class.java))
    }

    CompositionLocalProvider(LocalTeakBackdrop provides backdrop) {
        Box(Modifier.fillMaxSize().background(backgroundColor)) {
            // 背景模糊保持在录制层外，避免 MediaTek 驱动上的 RenderEffect 嵌套问题。
            if (!avatarUrl.isNullOrBlank()) {
                AsyncImage(
                    model = avatarUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize()
                        .graphicsLayer {
                            scaleX = 1.08f
                            scaleY = 1.08f
                        }
                        .blur(46.dp),
                    contentScale = ContentScale.Crop,
                )
                Box(
                    Modifier.fillMaxSize().background(backgroundColor.copy(alpha = 0.80f)),
                )
            }
            CompositionLocalProvider(LocalTeakBackdrop provides null) {
                Box(Modifier.fillMaxSize().layerBackdrop(backdrop)) {
                    Column(Modifier.fillMaxSize().statusBarsPadding()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(
                                start = 12.dp,
                                end = 12.dp,
                                top = 8.dp,
                                bottom = 8.dp,
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TeakTopGlassButton(
                                onClick = onBack,
                                modifier = Modifier.semantics { contentDescription = "返回" },
                            ) {
                                AppGlyph(
                                    teakIcons.ChevronBackward,
                                    teakGlassGlyphColor(),
                                    size = 20.dp,
                                )
                            }
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                TeakLargeTitle("歌手主页")
                                Text(
                                    text = "${providerLabel(provider)} · 歌手详情",
                                    color = colors.onBackgroundVariant,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        HomePullRefreshBox(
                            refreshing = loading && result != null,
                            topPadding = 8.dp,
                            scrollToTop = {
                                if (uiState is ArtistUiState.Loaded) listState.animateScrollToItem(0)
                            },
                            onRefresh = {
                                if (result is HyperSonaArtistResult.Failed) result = null
                                reload++
                            },
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            AnimatedContent(
                                targetState = uiState,
                                transitionSpec = {
                                    (fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 14 }) togetherWith
                                        (fadeOut(tween(150)) + slideOutVertically(tween(150)) { -it / 18 })
                                },
                                label = "artist-page-content",
                            ) { state ->
                                when (state) {
                                    ArtistUiState.Loading -> ArtistLoadingState()
                                    is ArtistUiState.Error -> ArtistErrorState(
                                        message = state.message,
                                        onRetry = {
                                            result = null
                                            reload++
                                        },
                                    )
                                    is ArtistUiState.Loaded -> ArtistPageList(
                                        page = state.page,
                                        provider = provider,
                                        listState = listState,
                                        onPlay = ::play,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistPageList(
    page: HyperSonaArtistPage,
    provider: HyperSonaProvider,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onPlay: (Int) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxHeight().widthIn(max = 760.dp).fillMaxWidth(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 4.dp,
                bottom = bottomInset + 28.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
        item(key = "artist-hero") {
            ArtistHero(
                artist = page.artist,
                songTotal = page.totalSongs,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (!page.artist.description.isNullOrBlank()) {
            item(key = "artist-bio") {
                ArtistBioCard(
                    description = page.artist.description,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        item(key = "artist-play-all") {
            TeakSlotButton(
                onClick = { if (page.songs.isNotEmpty()) onPlay(0) },
                enabled = page.songs.isNotEmpty(),
                colors = ButtonDefaults.buttonColorsPrimary(),
                minHeight = 48.dp,
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                AppGlyph(teakIcons.Play, tint = LocalContentColor.current, size = 18.dp)
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (page.songs.isEmpty()) "暂无可播放歌曲" else "播放全部 · ${page.songs.size} 首",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        item(key = "artist-songs-header") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 6.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "热门歌曲",
                    color = colors.onBackground,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = if (page.totalSongs > page.songs.size) {
                        "已展示 ${page.songs.size} / 共 ${page.totalSongs} 首"
                    } else {
                        "共 ${page.songs.size} 首"
                    },
                    color = colors.onBackgroundVariant,
                    fontSize = 12.sp,
                )
            }
        }
        if (page.songs.isEmpty()) {
            item(key = "artist-songs-empty") {
                ArtistEmptyState("暂无可展示的歌手歌曲")
            }
        } else {
            itemsIndexed(
                items = page.songs,
                key = { index, track -> "${track.id}:$index" },
            ) { index, track ->
                ArtistSongRow(
                    track = track,
                    onClick = { onPlay(index) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        }
    }
}

@Composable
private fun ArtistLoadingState() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        TeakLoadingIndicator(label = "正在读取歌手主页…")
    }
}

@Composable
private fun ArtistErrorState(message: String, onRetry: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    Box(Modifier.fillMaxSize().padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(colors.surfaceContainer.copy(alpha = 0.94f))
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AppGlyph(teakIcons.ContactsCircle, tint = colors.onBackgroundVariant, size = 40.dp)
            Spacer(Modifier.height(12.dp))
            Text(
                text = "歌手主页加载失败",
                color = colors.onBackground,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = message,
                color = colors.onBackgroundVariant,
                fontSize = 13.sp,
                lineHeight = 19.sp,
            )
            Spacer(Modifier.height(16.dp))
            TeakSlotButton(onClick = onRetry) {
                AppGlyph(teakIcons.Refresh, tint = LocalContentColor.current, size = 17.dp)
                Spacer(Modifier.width(6.dp))
                Text("重新加载", fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun ArtistEmptyState(message: String) {
    val colors = MiuixTheme.colorScheme
    Box(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.surfaceContainer.copy(alpha = 0.82f))
            .padding(vertical = 26.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(message, color = colors.onBackgroundVariant, fontSize = 13.sp)
    }
}

private fun providerLabel(provider: HyperSonaProvider): String = when (provider) {
    HyperSonaProvider.KUGOU -> "酷狗音乐"
    HyperSonaProvider.NETEASE -> "网易云音乐"
    HyperSonaProvider.QQ -> "QQ 音乐"
}
