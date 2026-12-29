package com.aritxonly.bdfun

import android.os.Bundle
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aritxonly.bdfun.account.HyperSonaAuthBackend
import com.aritxonly.bdfun.account.HyperSonaComment
import com.aritxonly.bdfun.account.HyperSonaLyrics
import com.aritxonly.bdfun.account.HyperSonaProvider
import com.aritxonly.bdfun.account.HyperSonaTrack
import com.aritxonly.bdfun.account.LxSourceManager
import com.aritxonly.bdfun.account.LyricsStyleStore
import com.aritxonly.bdfun.account.MusicPlayback
import com.aritxonly.bdfun.account.MusicQuality
import com.aritxonly.bdfun.account.MusicQualityOption
import com.aritxonly.bdfun.account.MusicQualitySettings
import com.aritxonly.bdfun.account.MusicLyricLine
import com.aritxonly.bdfun.account.MusicLyricsParser
import com.musicfusion.ui.lyrics.LyricsParser
import com.musicfusion.ui.model.PlayerUiState
import com.musicfusion.ui.teak.LocalTeakColors
import com.musicfusion.ui.teak.TeakDarkColors
import com.musicfusion.ui.teak.TeakLightColors
import com.musicfusion.ui.teak.TeakMd3LyricsView
import com.musicfusion.ui.teak.Md3LyricStyle
import com.aritxonly.bdfun.setSessionContent as setContent
import com.aritxonly.bdfun.ui.MusicAddToPlaylistSheet
import com.aritxonly.bdfun.ui.TeakBareTheme
import com.aritxonly.bdfun.ui.rememberOneTakeAnchor
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.icons.lucide.Shuffle
import com.aritxonly.teakui.icons.lucide.Repeat
import com.aritxonly.teakui.icons.lucide.Repeat1
import com.aritxonly.teakui.icons.lucide.Heart
import com.aritxonly.teakui.icons.lucide.HeartFilled
import com.aritxonly.teakui.icons.lucide.ChevronDown
import com.aritxonly.teakui.TeakMenuItem
import com.aritxonly.teakui.modal.TeakActionSheet
import com.aritxonly.teakui.material.LocalTeakBackdrop
import com.aritxonly.teakui.material.TeakGlassButton
import com.aritxonly.teakui.material.TeakGlassSurface
import com.aritxonly.teakui.chrome.TeakRootLayerPage
import com.aritxonly.teakui.chrome.teakPageCapture
import com.aritxonly.teakui.navigation.TeakFloatingTabBarDefaults
import com.aritxonly.teakui.navigation.TeakMorphMenuAnchor
import com.aritxonly.teakui.navigation.TeakMorphMenuHost
import com.aritxonly.teakui.navigation.TeakMorphMenuState
import com.aritxonly.teakui.icons.lucide.CirclePause
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

class MusicPlayerActivity : VendorTransitionActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TeakBareTheme(AppGraph.settings) { _, _ -> MusicPlayerContent(onBack = ::finish) }
        }
    }
}

@Composable
private fun MusicPlayerContent(onBack: () -> Unit) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    // 平板/展开折叠屏横屏：左 1/3 播放控制 + 右 2/3 歌词，不再需要单独的歌词页入口。
    val widePlayer = configuration.smallestScreenWidthDp >= 600 &&
        configuration.screenWidthDp > configuration.screenHeightDp
    val scope = rememberCoroutineScope()
    val playback by MusicPlayback.state.collectAsState()
    val lxSourceEnabled by LxSourceManager.enabled.collectAsState()
    LaunchedEffect(Unit) { LxSourceManager.ensureLoaded(context) }
    val current = playback.current
    val isLocal = current?.isLocal == true
    val onArtistClick: (() -> Unit)? = if (current != null && !isLocal && current.track.artist.isNotBlank()) {
        {
            context.startActivity(
                MusicArtistActivity.artistIntent(
                    context,
                    current.provider,
                    current.track.artistId,
                    current.track.artist,
                ),
            )
        }
    } else null
    var currentTrackLiked by remember(current?.provider, current?.track?.id) { mutableStateOf(false) }
    var favoriteBusy by remember(current?.provider, current?.track?.id) { mutableStateOf(false) }
    var activePanel by remember { mutableStateOf("player") }
    val openLyricsSettings: () -> Unit = {
        context.startActivity(Intent(context, LyricsSettingsActivity::class.java))
    }
    var addToPlaylistTarget by remember { mutableStateOf<Pair<HyperSonaProvider, HyperSonaTrack>?>(null) }
    var showSleepTimerSheet by remember { mutableStateOf(false) }
    var noticeText by remember { mutableStateOf("") }
    var noticeVisible by remember { mutableStateOf(false) }
    val cycleRepeatWithHint: () -> Unit = {
        MusicPlayback.cycleRepeat()
        val hint = when (MusicPlayback.state.value.repeatMode) {
            1 -> "列表循环"
            2 -> "单曲循环"
            else -> "顺序播放"
        }
        android.widget.Toast.makeText(context, hint, android.widget.Toast.LENGTH_SHORT).show()
    }
    val toggleLxSource: () -> Unit = {
        val next = !LxSourceManager.enabled.value
        LxSourceManager.setEnabled(context.applicationContext, next)
        MusicPlayback.onSourceRoutingChanged(context.applicationContext)
        android.widget.Toast.makeText(
            context,
            if (next) "自定义音源接入已开启" else "自定义音源接入已关闭",
            android.widget.Toast.LENGTH_SHORT,
        ).show()
    }
    val qualityMenu = remember { TeakMorphMenuState() }
    LaunchedEffect(widePlayer) {
        if (widePlayer && activePanel == "lyrics") activePanel = "player"
    }

    LaunchedEffect(current?.provider, current?.track?.id) {
        currentTrackLiked = false
        if (current != null && !current.isLocal) {
            val backend = HyperSonaAuthBackend.get(context.applicationContext)
            val liked = runCatching {
                backend.homePlaylist(current.provider, com.aritxonly.bdfun.account.DynamicPlaylistKind.LIKED_SONGS)
            }.getOrNull() as? com.aritxonly.bdfun.account.DynamicPlaylistResult.Available
            currentTrackLiked = liked?.playlist?.tracks.orEmpty().any { track ->
                track.id == current.track.id ||
                    (!track.playbackId.isNullOrBlank() && track.playbackId == current.track.playbackId)
            }
            MusicPlayback.refreshQualityOptions(current.provider, current.track)
        }
    }
    val qualityErrorText = playback.qualityErrorText
    LaunchedEffect(playback.qualityErrorTick) {
        if (playback.qualityErrorTick > 0 && !qualityErrorText.isNullOrBlank()) {
            android.widget.Toast.makeText(context, qualityErrorText, android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    val playbackErrorText = playback.playbackErrorText
    LaunchedEffect(playback.playbackErrorTick) {
        if (playback.playbackErrorTick > 0 && !playbackErrorText.isNullOrBlank()) {
            android.widget.Toast.makeText(context, playbackErrorText, android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    val playbackNoticeText = playback.playbackNoticeText
    LaunchedEffect(playback.playbackNoticeTick) {
        if (playback.playbackNoticeTick <= 0 || playbackNoticeText.isNullOrBlank()) {
            noticeVisible = false
            return@LaunchedEffect
        }
        noticeText = playbackNoticeText
        noticeVisible = true
        delay(2_800)
        noticeVisible = false
    }
    LaunchedEffect(Unit) {
        while (true) {
            MusicPlayback.syncPosition()
            delay(250)
        }
    }
    BackHandler {
        if (activePanel != "player") activePanel = "player" else onBack()
    }

    val qualityUi = current?.takeIf { it.isLocal != true }?.let { item ->
        MusicQualityUiState(
            provider = item.provider,
            quality = playback.quality,
            actualQuality = playback.actualQuality,
            codec = playback.qualityCodec,
            bitrate = playback.qualityBitrate,
            options = playback.qualityOptions,
            loading = playback.qualityOptionsLoading,
            failed = playback.qualityOptionsFailed,
            menu = qualityMenu,
            onSelect = { quality -> MusicPlayback.selectQuality(context, quality) },
            onRefresh = {
                MusicPlayback.refreshQualityOptions(item.provider, item.track, force = true)
            },
        )
    }
    val onFavoriteClick: () -> Unit = {
        val item = current
        if (item != null && !item.isLocal && !favoriteBusy) {
            favoriteBusy = true
            val liked = !currentTrackLiked
            scope.launch {
                val ok = runCatching {
                    HyperSonaAuthBackend.get(context.applicationContext)
                        .setTrackLiked(item.provider, item.track, liked)
                }.getOrDefault(false)
                favoriteBusy = false
                if (ok) currentTrackLiked = liked
                else android.widget.Toast.makeText(context, "收藏未成功，请检查当前平台登录状态", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
    val colors = MiuixTheme.colorScheme
    val lyricsScrim by animateFloatAsState(
        targetValue = if (activePanel == "lyrics" || (widePlayer && activePanel == "player")) 1f else 0f,
        animationSpec = tween(durationMillis = 300),
        label = "lyrics_backdrop",
    )
    val chromeColor = lerp(colors.onBackground, Color.White, lyricsScrim)
    val chromeSecondary = lerp(colors.onBackgroundVariant, Color.White.copy(alpha = 0.85f), lyricsScrim)
    val backgroundColor = colors.background
    val backdrop = rememberLayerBackdrop {
        drawRect(backgroundColor)
        drawContent()
    }
    CompositionLocalProvider(LocalTeakBackdrop provides backdrop) {
            Box(Modifier.fillMaxSize().background(backgroundColor)) {
        current?.track?.coverUrl?.let { cover ->
            AsyncImage(
                model = cover,
                contentDescription = null,
                modifier = Modifier.fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.08f
                        scaleY = 1.08f
                    }
                    .blur(48.dp),
                contentScale = ContentScale.Crop,
            )
        }
        Box(
            Modifier.fillMaxSize().graphicsLayer { alpha = 1f - lyricsScrim }.background(
                Brush.verticalGradient(listOf(
                    colors.background.copy(alpha = 0.38f),
                    colors.background.copy(alpha = 0.78f),
                    colors.background,
                )),
            ),
        )
        if (lyricsScrim > 0.001f) {
            // 歌词页保留封面高斯模糊背景，仅叠一层深色渐变保证白字可读。
            Box(
                Modifier.fillMaxSize().graphicsLayer { alpha = lyricsScrim }.background(
                    Brush.verticalGradient(listOf(
                        Color.Black.copy(alpha = 0.16f),
                        Color.Black.copy(alpha = 0.30f),
                        Color.Black.copy(alpha = 0.46f),
                    )),
                ),
            )
        }
                CompositionLocalProvider(LocalTeakBackdrop provides null) {
                Box(Modifier.fillMaxSize().layerBackdrop(backdrop)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = if (widePlayer) 24.dp else 20.dp)) {
            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                PlayerIcon(teakIcons.ChevronBackward, "返回", {
                    if (activePanel != "player") activePanel = "player" else onBack()
                }, tint = chromeColor)
                Spacer(Modifier.weight(1f))
                Text(when (activePanel) { "lyrics" -> "歌词"; "queue" -> "播放队列"; "comments" -> "歌曲评论"; else -> "正在播放" }, color = chromeSecondary, fontSize = 13.sp)
                Spacer(Modifier.weight(1f))
                if (!widePlayer) {
                    LyricsPlayerIcon("歌词", { activePanel = if (activePanel == "lyrics") "player" else "lyrics" }, tint = chromeColor)
                }
                if (!isLocal) {
                    PlayerIcon(teakIcons.Messages, "歌曲评论", { activePanel = if (activePanel == "comments") "player" else "comments" }, tint = chromeColor)
                }
                PlayerIcon(teakIcons.Playlist, "播放队列", { activePanel = if (activePanel == "queue") "player" else "queue" }, tint = chromeColor)
                if (!isLocal && current != null) {
                    PlayerIcon(
                        teakIcons.More,
                        "更多",
                        { addToPlaylistTarget = current.provider to current.track },
                        tint = chromeColor,
                    )
                }
            }
            AnimatedContent(
                targetState = activePanel,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    (fadeIn() + slideInHorizontally { if (targetState != "player") it / 5 else -it / 5 }) togetherWith
                        (fadeOut() + slideOutHorizontally { if (targetState != "player") -it / 5 else it / 5 })
                },
                label = "music-player-content",
            ) { panel ->
                when (panel) {
                    "lyrics" -> LyricsContent(
                        payload = playback.lyrics,
                        loading = playback.lyricsLoading,
                        positionMs = playback.positionMs,
                        playing = playback.playing,
                        track = current?.track,
                        onOpenSettings = openLyricsSettings,
                        onArtistClick = onArtistClick,
                    )
                    "comments" -> MusicCommentsContent(current?.provider, current?.track, local = isLocal)
                    "queue" -> MusicQueueContent(playback.queue, playback.index) { index ->
                        MusicPlayback.playIndex(index)
                        activePanel = "player"
                    }
                    else -> if (widePlayer) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(top = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(24.dp),
                        ) {
                            PlayerMainContent(
                                title = current?.track?.title ?: "还没有播放中的歌曲",
                                artist = current?.track?.artist.orEmpty(),
                                cover = current?.track?.coverUrl,
                                position = playback.positionMs,
                                duration = playback.durationMs,
                                playing = playback.playing,
                                hasQueue = playback.queue.isNotEmpty(),
                                shuffle = playback.shuffle,
                                repeatMode = playback.repeatMode,
                                isFavorite = currentTrackLiked,
                                favoriteBusy = favoriteBusy,
                                qualityUi = qualityUi,
                                onFavorite = onFavoriteClick,
                                onSeek = MusicPlayback::seek,
                                onShuffle = MusicPlayback::toggleShuffle,
                                onRepeat = cycleRepeatWithHint,
                                lxSourceEnabled = lxSourceEnabled,
                                onToggleLxSource = toggleLxSource,
                                sleepTimerRemainingMs = playback.sleepTimerRemainingMs,
                                onSleepTimer = { showSleepTimerSheet = true },
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                widePane = true,
                                showFavorite = !isLocal,
                                onArtistClick = onArtistClick,
                            )
                            LyricsContent(
                                payload = playback.lyrics,
                                loading = playback.lyricsLoading,
                                positionMs = playback.positionMs,
                                playing = playback.playing,
                                track = current?.track,
                                onOpenSettings = openLyricsSettings,
                                showHeader = false,
                                modifier = Modifier.weight(2f).fillMaxHeight().padding(start = 8.dp),
                                onArtistClick = onArtistClick,
                            )
                        }
                    } else {
                        PlayerMainContent(
                            title = current?.track?.title ?: "还没有播放中的歌曲",
                            artist = current?.track?.artist.orEmpty(),
                            cover = current?.track?.coverUrl,
                            position = playback.positionMs,
                            duration = playback.durationMs,
                            playing = playback.playing,
                            hasQueue = playback.queue.isNotEmpty(),
                            shuffle = playback.shuffle,
                            repeatMode = playback.repeatMode,
                            isFavorite = currentTrackLiked,
                            favoriteBusy = favoriteBusy,
                            qualityUi = qualityUi,
                            onFavorite = onFavoriteClick,
                            onSeek = MusicPlayback::seek,
                            onShuffle = MusicPlayback::toggleShuffle,
                            onRepeat = cycleRepeatWithHint,
                            lxSourceEnabled = lxSourceEnabled,
                            onToggleLxSource = toggleLxSource,
                            sleepTimerRemainingMs = playback.sleepTimerRemainingMs,
                            onSleepTimer = { showSleepTimerSheet = true },
                            showFavorite = !isLocal,
                            onArtistClick = onArtistClick,
                        )
                    }
                }
            }
        }
                }
                }
        if (qualityUi != null) MusicQualityMenuHost(qualityUi)
        MusicAddToPlaylistSheet(
            visible = addToPlaylistTarget != null,
            provider = addToPlaylistTarget?.first,
            track = addToPlaylistTarget?.second,
            onDismiss = { addToPlaylistTarget = null },
        )
        SleepTimerSheet(
            visible = showSleepTimerSheet,
            remainingMs = playback.sleepTimerRemainingMs,
            onDismiss = { showSleepTimerSheet = false },
        )
        AnimatedVisibility(
            visible = noticeVisible,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 28.dp, vertical = 22.dp),
        ) {
            Text(
                text = noticeText,
                color = colors.onBackground,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(colors.surfaceContainerHigh.copy(alpha = 0.96f))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }
            }
        }
    }

@Composable
private fun MusicCommentsContent(
    provider: com.aritxonly.bdfun.account.HyperSonaProvider?,
    track: com.aritxonly.bdfun.account.HyperSonaTrack?,
    local: Boolean = false,
) {
    val context = LocalContext.current
    val colors = MiuixTheme.colorScheme
    var comments by remember(provider, track?.id, local) { mutableStateOf<List<HyperSonaComment>?>(null) }
    var loading by remember(provider, track?.id, local) { mutableStateOf(!local && provider != null && track != null) }

    LaunchedEffect(provider, track?.id, local) {
        comments = null
        loading = !local && provider != null && track != null
        if (!local && provider != null && track != null) {
            comments = runCatching {
                HyperSonaAuthBackend.get(context.applicationContext).comments(provider, track)?.comments
            }.getOrNull()
            loading = false
        }
    }

    when {
        track == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("还没有播放中的歌曲", color = colors.onBackgroundVariant)
        }
        local -> Box(Modifier.fillMaxSize().padding(horizontal = 28.dp), contentAlignment = Alignment.Center) {
            Text("本地歌曲暂无评论", color = colors.onBackgroundVariant)
        }
        loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("正在读取歌曲评论…", color = colors.onBackgroundVariant)
        }
        comments == null -> Box(Modifier.fillMaxSize().padding(horizontal = 28.dp), contentAlignment = Alignment.Center) {
            Text(
                if (provider == com.aritxonly.bdfun.account.HyperSonaProvider.QQ) "QQ 音乐暂未提供评论接口"
                else "暂时无法读取歌曲评论",
                color = colors.onBackgroundVariant,
                textAlign = TextAlign.Center,
            )
        }
        comments.isNullOrEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("还没有评论", color = colors.onBackgroundVariant)
        }
        else -> LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 10.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Text("${comments.orEmpty().size} 条评论", color = colors.onBackgroundVariant,
                    fontSize = 12.sp, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
            }
            itemsIndexed(comments.orEmpty(), key = { _, item -> item.id }) { _, comment ->
                MusicCommentRow(comment)
            }
        }
    }
}

@Composable
private fun MusicCommentRow(comment: HyperSonaComment) {
    val colors = MiuixTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(colors.surfaceContainer.copy(alpha = 0.68f)).padding(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        if (!comment.avatarUrl.isNullOrBlank()) {
            AsyncImage(comment.avatarUrl, comment.userName,
                Modifier.size(36.dp).clip(CircleShape), contentScale = ContentScale.Crop)
        } else {
            Box(Modifier.size(36.dp).clip(CircleShape).background(colors.surfaceContainerHigh),
                contentAlignment = Alignment.Center) {
                Text(comment.userName.take(1).ifBlank { "用" }, color = colors.onBackgroundVariant, fontSize = 14.sp)
            }
        }
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(comment.userName.ifBlank { "用户" }, color = colors.onBackgroundVariant,
                    fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f))
                if (comment.isHot) Text("热门", color = colors.primary, fontSize = 11.sp)
                if (comment.likedCount > 0) Text("♡ ${comment.likedCount}", color = colors.onBackgroundVariant,
                    fontSize = 11.sp, modifier = Modifier.padding(start = 8.dp))
            }
            Text(comment.content, color = colors.onBackground, fontSize = 14.sp,
                modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
internal fun MusicMiniPlayer(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val playback by MusicPlayback.state.collectAsState()
    val item = playback.current ?: return
    val colors = MiuixTheme.colorScheme
    val oneTake = rememberOneTakeAnchor()
    LaunchedEffect(Unit) {
        while (true) {
            MusicPlayback.syncPosition()
            delay(500)
        }
    }
    TeakGlassSurface(
        modifier = modifier.fillMaxWidth().height(64.dp),
        shape = TeakFloatingTabBarDefaults.ContainerShape,
    ) {
        Row(Modifier.fillMaxSize().then(oneTake.modifier).clickable {
            val intent = android.content.Intent(context, MusicPlayerActivity::class.java)
            oneTake.openActivity(context, intent, with(density) { 20.dp.toPx() }, colors.background.toArgb()) {
                context.startActivity(intent)
            }
        }.padding(start = 10.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(item.track.coverUrl, null, Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text(item.track.title, color = colors.onBackground, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(item.track.artist, color = colors.onBackgroundVariant, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            PlayerIcon(if (playback.playing) teakIcons.lucide.CirclePause else teakIcons.Play,
                if (playback.playing) "暂停" else "播放", MusicPlayback::toggle, size = 42.dp)
            PlayerIcon(teakIcons.ChevronForward, "下一首", MusicPlayback::next, size = 42.dp)
        }
        val fraction = if (playback.durationMs > 0) playback.positionMs.toFloat() / playback.durationMs else 0f
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(fraction.coerceIn(0f, 1f)).height(2.dp)
            .background(colors.primary))
    }
}

private data class MusicQualityUiState(
    val provider: HyperSonaProvider,
    val quality: MusicQuality,
    val actualQuality: MusicQuality?,
    val codec: String,
    val bitrate: Int,
    val options: List<MusicQualityOption>,
    val loading: Boolean,
    val failed: Boolean,
    val menu: TeakMorphMenuState,
    val onSelect: (MusicQuality) -> Unit,
    val onRefresh: () -> Unit,
)

@Composable
private fun MusicQualityChip(ui: MusicQualityUiState) {
    val colors = MiuixTheme.colorScheme
    val shown = ui.actualQuality ?: ui.quality
    val option = ui.options.firstOrNull { it.quality == shown }
    val matched = if (option != null) {
        option.copy(
            codec = ui.codec.ifBlank { option.codec },
            bitrate = ui.bitrate.takeIf { it > 0 } ?: option.bitrate,
        )
    } else {
        MusicQualityOption(shown, ui.codec, bitrate = ui.bitrate)
            .takeIf { ui.codec.isNotBlank() || ui.bitrate > 0 }
    }
    val summary = matched?.summary(ui.provider) ?: MusicQualitySettings.label(ui.provider, shown)
    // 原生玻璃形变菜单：箭头随菜单开合做 spring 旋转，在绘制阶段读取避免逐帧重组。
    val arrowRotation = animateFloatAsState(
        targetValue = if (ui.menu.isOpen) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
        label = "quality_arrow_rotation",
    )
    Box(Modifier.padding(top = 6.dp)) {
        TeakMorphMenuAnchor(
            state = ui.menu,
            cornerRadius = 15.dp,
        ) { open ->
            TeakGlassButton(
                onClick = open,
                capsule = true,
                minHeight = 30.dp,
                insideMargin = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                colors = MiuixButtonDefaults.buttonColors(
                    color = Color.Transparent,
                    disabledColor = Color.Transparent,
                    contentColor = colors.primary,
                    disabledContentColor = colors.primary.copy(alpha = 0.5f),
                ),
                textStyle = MiuixTheme.textStyles.body2,
            ) {
                AppGlyph(teakIcons.VolumeUp, tint = colors.primary, size = 14.dp)
                Spacer(Modifier.width(4.dp))
                Text(
                    text = summary,
                    color = colors.primary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.width(2.dp))
                AppGlyph(
                    icon = teakIcons.lucide.ChevronDown,
                    tint = colors.primary,
                    modifier = Modifier.graphicsLayer { rotationZ = arrowRotation.value },
                    size = 14.dp,
                )
            }
        }
    }
}

/** 原生 Miuix 玻璃形变菜单宿主，必须与锚点处于同一根 Box 才能正确接收窗口坐标。 */
@Composable
private fun MusicQualityMenuHost(ui: MusicQualityUiState) {
    TeakMorphMenuHost(
        state = ui.menu,
        minWidth = 200.dp,
        maxWidth = 340.dp,
    ) { dismiss ->
        val shown = ui.actualQuality ?: ui.quality
        if (ui.loading) {
            TeakMenuItem(text = "正在读取可用音质…", enabled = false, onClick = {})
        }
        if (ui.failed && !ui.loading) {
            TeakMenuItem(
                text = "获取音质失败，点击重试",
                contentColor = Color(0xFFE53955),
                onClick = { dismiss { ui.onRefresh() } },
            )
        }
        val sorted = ui.options.sortedBy { it.quality.ordinal }
        sorted.forEach { option ->
            TeakMenuItem(
                text = option.summary(ui.provider),
                selected = option.quality == shown,
                onClick = { dismiss { ui.onSelect(option.quality) } },
            )
        }
        if (!ui.loading && !ui.failed && sorted.isEmpty()) {
            TeakMenuItem(text = "当前平台暂无可选音质", enabled = false, onClick = {})
        }
    }
}

@Composable
private fun PlayerMainContent(
    title: String, artist: String, cover: String?, position: Long, duration: Long,
    playing: Boolean, hasQueue: Boolean, shuffle: Boolean, repeatMode: Int,
    isFavorite: Boolean,
    favoriteBusy: Boolean,
    qualityUi: MusicQualityUiState?,
    onFavorite: () -> Unit,
    onSeek: (Long) -> Unit, onShuffle: () -> Unit, onRepeat: () -> Unit,
    lxSourceEnabled: Boolean, onToggleLxSource: () -> Unit,
    sleepTimerRemainingMs: Long,
    onSleepTimer: () -> Unit,
    modifier: Modifier = Modifier,
    widePane: Boolean = false,
    showFavorite: Boolean = true,
    onArtistClick: (() -> Unit)? = null,
) {
    val colors = MiuixTheme.colorScheme
    val primaryText = if (widePane) Color.White else colors.onBackground
    val secondaryText = if (widePane) Color.White.copy(alpha = 0.72f) else colors.onBackgroundVariant
    Column(
        modifier = modifier.padding(bottom = if (widePane) 14.dp else 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            val coverSide = if (widePane) {
                minOf(maxWidth * 0.78f, maxHeight * 0.94f, 320.dp)
            } else {
                minOf(maxWidth * 0.78f, maxHeight)
            }
            val coverShape = RoundedCornerShape(if (widePane) 24.dp else 28.dp)
            if (!cover.isNullOrBlank()) {
                AsyncImage(
                    model = cover,
                    contentDescription = "歌曲封面",
                    modifier = Modifier.size(coverSide).clip(coverShape),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Box(Modifier.size(coverSide).clip(coverShape)
                    .background(if (widePane) Color.White.copy(alpha = 0.14f) else colors.surfaceContainerHigh),
                    contentAlignment = Alignment.Center) {
                    Icon(teakIcons.Playlist, null, tint = secondaryText,
                        modifier = Modifier.size(if (widePane) 44.dp else 54.dp))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = if (widePane) 10.dp else 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, color = primaryText, fontSize = if (widePane) 20.sp else 22.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .then(
                            if (onArtistClick != null) {
                                Modifier
                                    .clickable(onClick = onArtistClick)
                                    .semantics { contentDescription = "查看歌手主页" }
                            } else Modifier,
                        )
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        artist.ifBlank { "未知歌手" },
                        color = if (onArtistClick != null) primaryText.copy(alpha = 0.86f) else secondaryText,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (onArtistClick != null) {
                        AppGlyph(
                            teakIcons.ChevronForward,
                            secondaryText,
                            size = 14.dp,
                            modifier = Modifier.padding(start = 2.dp),
                        )
                    }
                }
                if (qualityUi != null) MusicQualityChip(qualityUi)
            }
            if (showFavorite) {
                PlayerIcon(
                    if (isFavorite) teakIcons.HeartFilled else teakIcons.Heart,
                    when {
                        favoriteBusy -> "正在更新收藏"
                        isFavorite -> "取消收藏"
                        else -> "收藏到我喜欢的音乐"
                    },
                    onClick = { if (!favoriteBusy) onFavorite() },
                    tint = if (isFavorite) Color(0xFFE53955) else secondaryText,
                    size = 48.dp,
                )
            }
        }
        ProgressiveSeekBar(
            progress = if (duration > 0) position.toFloat() / duration.toFloat() else 0f,
            enabled = duration > 0,
            onSeek = { fraction -> onSeek((duration * fraction).toLong()) },
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            onDarkBackdrop = widePane,
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(formatTime(position), color = secondaryText, fontSize = 11.sp, modifier = Modifier.weight(1f))
            if (sleepTimerRemainingMs > 0L) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp)) {
                    AppGlyph(teakIcons.Recent, if (widePane) Color.White else colors.primary, size = 12.dp)
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "定时 ${formatSleepTimer(sleepTimerRemainingMs)}",
                        color = if (widePane) Color.White else colors.primary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
            Text(formatTime(duration), color = secondaryText, fontSize = 11.sp, modifier = Modifier.weight(1f), textAlign = TextAlign.End)
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 0.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            PlayerIcon(teakIcons.lucide.Shuffle, if (shuffle) "关闭随机播放" else "随机播放", onShuffle,
                tint = if (shuffle) colors.primary else secondaryText)
            PlayerIcon(
                when (repeatMode) {
                    1 -> teakIcons.lucide.Repeat
                    2 -> teakIcons.lucide.Repeat1
                    else -> teakIcons.Refresh
                },
                when (repeatMode) { 1 -> "列表循环"; 2 -> "单曲循环"; else -> "顺序播放" },
                onRepeat,
                tint = if (repeatMode == 0) secondaryText else colors.primary,
            )
            LxSourceToggleIcon(
                if (lxSourceEnabled) "关闭自定义音源接入" else "开启自定义音源接入",
                onToggleLxSource,
                tint = if (lxSourceEnabled) colors.primary else secondaryText,
            )
            PlayerIcon(
                teakIcons.Recent,
                if (sleepTimerRemainingMs > 0L) "定时关闭，剩余 ${formatSleepTimer(sleepTimerRemainingMs)}" else "定时关闭",
                onSleepTimer,
                tint = if (sleepTimerRemainingMs > 0L) colors.primary else secondaryText,
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            PlayerIcon(teakIcons.ChevronBackward, "上一首", MusicPlayback::previous, size = 48.dp, tint = primaryText)
            PlayerIcon(if (playing) teakIcons.lucide.CirclePause else teakIcons.Play, if (playing) "暂停" else "播放", MusicPlayback::toggle, size = 64.dp, tint = primaryText)
            PlayerIcon(teakIcons.ChevronForward, "下一首", MusicPlayback::next, size = 48.dp, tint = primaryText)
        }
        if (!hasQueue) Spacer(Modifier.height(8.dp))
    }
}

/** 澎湃 OS 风格的渐进高亮轨道，保留全宽点击和拖动热区。 */
@Composable
private fun ProgressiveSeekBar(
    progress: Float,
    enabled: Boolean,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onDarkBackdrop: Boolean = false,
) {
    val colors = MiuixTheme.colorScheme
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableStateOf(progress.coerceIn(0f, 1f)) }
    val shown = if (dragging) dragValue else progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier.height(32.dp)
            .semantics { contentDescription = "播放进度" }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset -> onSeek((offset.x / size.width).coerceIn(0f, 1f)) }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        dragging = true
                        dragValue = (offset.x / size.width).coerceIn(0f, 1f)
                    },
                    onDragEnd = {
                        dragging = false
                        onSeek(dragValue)
                    },
                    onDragCancel = { dragging = false },
                ) { change, _ ->
                    dragValue = (change.position.x / size.width).coerceIn(0f, 1f)
                    change.consume()
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val centerY = size.height / 2f
            val startX = 2.dp.toPx()
            val endX = size.width - 2.dp.toPx()
            val x = startX + (endX - startX) * shown
            val trackWidth = 6.dp.toPx()
            drawLine(
                color = if (onDarkBackdrop) Color.White.copy(alpha = 0.28f)
                else colors.onBackground.copy(alpha = 0.16f),
                start = Offset(startX, centerY),
                end = Offset(endX, centerY),
                strokeWidth = trackWidth,
                cap = StrokeCap.Round,
            )
            if (shown > 0f) {
                drawLine(
                    brush = Brush.horizontalGradient(
                        colors = listOf(colors.primary.copy(alpha = 0.82f), Color.White.copy(alpha = 0.96f)),
                        startX = startX,
                        endX = x.coerceAtLeast(startX + 1f),
                    ),
                    start = Offset(startX, centerY),
                    end = Offset(x, centerY),
                    strokeWidth = trackWidth,
                    cap = StrokeCap.Round,
                )
                val glowRadius = 23.dp.toPx()
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.30f),
                            Color.White.copy(alpha = 0.16f),
                            colors.primary.copy(alpha = 0.18f),
                            Color.Transparent,
                        ),
                        center = Offset(x, centerY),
                        radius = glowRadius,
                    ),
                    radius = glowRadius,
                    center = Offset(x, centerY),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color.White.copy(alpha = 0.82f), Color.White.copy(alpha = 0.38f), Color.Transparent),
                        center = Offset(x, centerY),
                        radius = 7.dp.toPx(),
                    ),
                    radius = 7.dp.toPx(),
                    center = Offset(x, centerY),
                )
            }
        }
    }
}

@Composable
private fun MusicQueueContent(queue: List<com.aritxonly.bdfun.account.MusicQueueItem>, currentIndex: Int, onSelect: (Int) -> Unit) {
    val colors = MiuixTheme.colorScheme
    if (queue.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("播放队列为空", color = colors.onBackgroundVariant) }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        itemsIndexed(queue, key = { index, item -> "${item.provider}:${item.track.id}:$index" }) { index, item ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onSelect(index) }
                    .background(if (index == currentIndex) colors.surfaceContainerHigh else colors.surfaceContainer.copy(alpha = 0.52f))
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${index + 1}", color = if (index == currentIndex) colors.primary else colors.onBackgroundVariant, fontSize = 12.sp,
                    modifier = Modifier.width(30.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.track.title, color = colors.onBackground, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(item.track.artist, color = colors.onBackgroundVariant, fontSize = 12.sp, maxLines = 1)
                }
                if (index == currentIndex) Icon(teakIcons.Play, "正在播放", tint = colors.primary, modifier = Modifier.size(18.dp))
            }
        }
    }
}

internal const val LYRIC_FONT_SIZE_DEFAULT_SP = 26f
internal const val LYRIC_FONT_SIZE_MIN_SP = 18f
internal const val LYRIC_FONT_SIZE_MAX_SP = 36f

@Composable
private fun LyricsContent(
    payload: HyperSonaLyrics?,
    loading: Boolean,
    positionMs: Long,
    playing: Boolean,
    track: HyperSonaTrack?,
    onOpenSettings: () -> Unit,
    showHeader: Boolean = true,
    modifier: Modifier = Modifier,
    onArtistClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val prefs = remember(context) { LyricsStyleStore.prefs(context) }
    var prefsTick by remember { mutableStateOf(0) }
    DisposableEffect(prefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> prefsTick++ }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val style = remember(prefsTick) { LyricsStyleStore.read(prefs).toMd3Style() }
    val lyrics = remember(payload) {
        payload?.let {
            val source = if (it.text.lineSequence().any { row ->
                    row.trim().matches(Regex("""^\[\d+,\d+].*"""))
                }) "KRC" else "LRC"
            LyricsParser.parse(it.text, source, it.translation, it.romanization)
        }
    }
    val lyricColors = TeakDarkColors.copy(
        primary = Color.White,
        background = Color.Transparent,
        onBackground = Color.White,
        onBackgroundVariant = Color.White.copy(alpha = 0.72f),
        surfaceContainer = Color.White.copy(alpha = 0.16f),
        surfaceContainerHigh = Color.White.copy(alpha = 0.24f),
        outline = Color.White.copy(alpha = 0.32f),
    )
    Column(modifier.fillMaxSize()) {
        if (showHeader && track != null) AppleMusicLyricHeader(track, onOpenSettings, onArtistClick)
        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
            when {
                loading -> Text("正在读取歌词…", color = Color.White.copy(alpha = 0.86f), fontSize = 14.sp)
                lyrics == null || lyrics.isEmpty -> Text("暂无歌词", color = Color.White.copy(alpha = 0.78f), fontSize = 14.sp)
                else -> CompositionLocalProvider(LocalTeakColors provides lyricColors) {
                    TeakMd3LyricsView(
                        lyrics = lyrics,
                        state = PlayerUiState(positionMs = positionMs, isPlaying = playing),
                        onSeek = MusicPlayback::seek,
                        style = style,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

@Composable
private fun AppleMusicLyricHeader(track: HyperSonaTrack, onOpenSettings: () -> Unit, onArtistClick: (() -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!track.coverUrl.isNullOrBlank()) {
            AsyncImage(
                model = track.coverUrl,
                contentDescription = "歌曲封面",
                modifier = Modifier.size(58.dp).clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.16f)),
                contentScale = ContentScale.Crop,
            )
        } else {
            Box(
                Modifier.size(58.dp).clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(teakIcons.Playlist, null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(24.dp))
            }
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(
                track.title,
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                modifier = Modifier
                    .padding(top = 3.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .then(
                        if (onArtistClick != null) {
                            Modifier
                                .clickable(onClick = onArtistClick)
                                .semantics { contentDescription = "查看歌手主页" }
                        } else Modifier,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    track.artist.ifBlank { "未知歌手" },
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (onArtistClick != null) {
                    AppGlyph(
                        teakIcons.ChevronForward,
                        Color.White.copy(alpha = 0.62f),
                        size = 14.dp,
                        modifier = Modifier.padding(start = 2.dp),
                    )
                }
            }
        }
        Box(
            Modifier.size(34.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f))
                .clickable(onClick = onOpenSettings)
                .semantics { contentDescription = "歌词设置" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(teakIcons.More, contentDescription = "歌词设置", tint = Color.White, modifier = Modifier.size(18.dp))
        }
    }
}

/** 播放器专用歌词图标：左侧三行歌词文本，右侧八分音符，避免与评论气泡混淆。 */
@Composable
private fun LyricsPlayerIcon(label: String, onClick: () -> Unit, size: androidx.compose.ui.unit.Dp = 44.dp, tint: Color) {
    val lineWidth = 1.75.dp
    Box(
        Modifier.size(size).clip(CircleShape).clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(22.dp)) {
            val w = this.size.width
            val h = this.size.height
            val brush = tint
            val sw = lineWidth.toPx()
            val cap = StrokeCap.Round
            // 歌词行
            drawLine(brush, Offset(w * 0.14f, h * 0.28f), Offset(w * 0.54f, h * 0.28f), sw, cap)
            drawLine(brush, Offset(w * 0.14f, h * 0.50f), Offset(w * 0.46f, h * 0.50f), sw, cap)
            drawLine(brush, Offset(w * 0.14f, h * 0.72f), Offset(w * 0.36f, h * 0.72f), sw, cap)
            // 八分音符：符干、符尾与符头
            drawLine(brush, Offset(w * 0.74f, h * 0.20f), Offset(w * 0.74f, h * 0.66f), sw, cap)
            val flag = Path().apply {
                moveTo(w * 0.74f, h * 0.22f)
                cubicTo(w * 0.90f, h * 0.25f, w * 0.94f, h * 0.38f, w * 0.90f, h * 0.50f)
            }
            drawPath(flag, brush, style = Stroke(width = sw, cap = cap))
            drawCircle(brush, radius = w * 0.12f, center = Offset(w * 0.62f, h * 0.68f))
        }
    }
}

/** 播放器专用的自定义音源接入图标：自绘插头与线路，开启时高亮。 */
@Composable
private fun LxSourceToggleIcon(label: String, onClick: () -> Unit, size: androidx.compose.ui.unit.Dp = 44.dp, tint: Color) {
    val lineWidth = 1.75.dp
    Box(
        Modifier.size(size).clip(CircleShape).clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(22.dp)) {
            val w = this.size.width
            val h = this.size.height
            val sw = lineWidth.toPx()
            val cap = StrokeCap.Round
            val left = w * 0.27f
            val right = w * 0.73f
            val top = h * 0.40f
            val bottom = h * 0.68f
            drawRoundRect(
                color = tint, topLeft = Offset(left, top), size = Size(right - left, bottom - top),
                cornerRadius = CornerRadius(w * 0.10f, h * 0.10f), style = Stroke(width = sw),
            )
            drawLine(tint, Offset(w * 0.40f, top), Offset(w * 0.40f, h * 0.17f), sw, cap)
            drawLine(tint, Offset(w * 0.60f, top), Offset(w * 0.60f, h * 0.17f), sw, cap)
            drawLine(tint, Offset(w * 0.50f, bottom), Offset(w * 0.50f, h * 0.86f), sw, cap)
        }
    }
}

@Composable
private fun PlayerIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit, size: androidx.compose.ui.unit.Dp = 44.dp, tint: androidx.compose.ui.graphics.Color = MiuixTheme.colorScheme.onBackground) {
    Box(
        Modifier.size(size).clip(CircleShape).clickable(onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { AppGlyph(icon, tint, size = if (size > 52.dp) 28.dp else 22.dp) }
}

@Composable
private fun SleepTimerSheet(visible: Boolean, remainingMs: Long, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val colors = MiuixTheme.colorScheme
    TeakActionSheet(visible = visible, onDismiss = onDismiss, title = "定时关闭") {
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .background(colors.surfaceContainer).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppGlyph(teakIcons.Recent, colors.primary, size = 22.dp)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(
                    if (remainingMs > 0L) "将在 ${formatSleepTimer(remainingMs)} 后自动暂停播放"
                    else "设置倒计时自动暂停播放",
                    color = colors.onBackground,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    "后台播放或锁屏时也会按时暂停",
                    color = colors.onBackgroundVariant,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        listOf(
            1 to "1 分钟",
            5 to "5 分钟",
            15 to "15 分钟",
            30 to "30 分钟",
            45 to "45 分钟",
            60 to "60 分钟",
            90 to "90 分钟",
            120 to "120 分钟",
        ).forEach { (minutes, label) ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.surfaceContainer)
                    .clickable {
                        MusicPlayback.setSleepTimer(minutes)
                        onDismiss()
                        android.widget.Toast.makeText(
                            context,
                            "已设置 $label 后自动暂停播放",
                            android.widget.Toast.LENGTH_SHORT,
                        ).show()
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppGlyph(teakIcons.Recent, colors.onBackgroundVariant, size = 18.dp)
                Text(
                    label,
                    color = colors.onBackground,
                    fontSize = 15.sp,
                    modifier = Modifier.weight(1f).padding(start = 12.dp),
                )
                AppGlyph(teakIcons.ChevronForward, colors.onBackgroundVariant, size = 16.dp)
            }
        }
        if (remainingMs > 0L) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(colors.primary.copy(alpha = 0.12f))
                    .clickable {
                        MusicPlayback.cancelSleepTimer()
                        onDismiss()
                        android.widget.Toast.makeText(context, "已关闭定时关闭", android.widget.Toast.LENGTH_SHORT).show()
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                AppGlyph(teakIcons.Close, colors.primary, size = 18.dp)
                Spacer(Modifier.width(8.dp))
                Text("关闭定时", color = colors.primary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

private fun formatSleepTimer(remainingMs: Long): String {
    val totalSeconds = (remainingMs.coerceAtLeast(0L) + 999L) / 1000L
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds)
    else "%d:%02d".format(minutes, seconds)
}

private fun formatTime(value: Long): String {
    val seconds = value.coerceAtLeast(0) / 1_000
    return "%d:%02d".format(seconds / 60, seconds % 60)
}

