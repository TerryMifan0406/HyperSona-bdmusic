package com.musicfusion.ui.teak

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode as AnimationRepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.zIndex
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musicfusion.ui.components.AlbumArtwork
import com.musicfusion.ui.components.MfIcon
import com.musicfusion.ui.components.MfIconKind
import com.musicfusion.ui.components.repeatLabel
import com.musicfusion.ui.design.decodeArtwork
import com.musicfusion.ui.lyrics.Lyrics
import com.musicfusion.ui.lyrics.formatDuration
import com.musicfusion.ui.model.PlayerUiState
import com.musicfusion.ui.model.RepeatMode
import com.musicfusion.ui.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
private fun rememberArtworkBitmap(artworkBytes: ByteArray?): ImageBitmap? {
    val bitmap by produceState<ImageBitmap?>(null, artworkBytes) {
        value = withContext(Dispatchers.Default) { decodeArtwork(artworkBytes) }
    }
    return bitmap
}

private data class ArtworkPalette(
    val accent: Color,
    val isDark: Boolean,
)

@Composable
private fun rememberArtworkPalette(bitmap: ImageBitmap?): ArtworkPalette? = remember(bitmap) {
    if (bitmap == null || bitmap.width == 0 || bitmap.height == 0) return@remember null
    val pixels = bitmap.toPixelMap()
    val points = listOf(
        (bitmap.width / 2) to (bitmap.height / 2),
        (bitmap.width / 3) to (bitmap.height / 3),
        (bitmap.width * 2 / 3) to (bitmap.height / 3),
        (bitmap.width / 3) to (bitmap.height * 2 / 3),
        (bitmap.width * 2 / 3) to (bitmap.height * 2 / 3),
    )
    val samples = points.map { (x, y) -> pixels[x, y] }
    val accent = Color(
        red = samples.sumOf { it.red.toDouble() }.div(samples.size).toFloat(),
        green = samples.sumOf { it.green.toDouble() }.div(samples.size).toFloat(),
        blue = samples.sumOf { it.blue.toDouble() }.div(samples.size).toFloat(),
        alpha = 1f,
    )
    val luminance = accent.red * 0.2126f + accent.green * 0.7152f + accent.blue * 0.0722f
    ArtworkPalette(accent = accent, isDark = luminance < 0.58f)
}

/** 播放页/歌词页以放大模糊的封面作背景，并叠加轻柔的主题色遮罩。 */
@Composable
fun TeakArtworkBackdrop(
    artworkBytes: ByteArray?,
    modifier: Modifier = Modifier,
    artworkBitmap: ImageBitmap? = null,
    content: @Composable () -> Unit,
) {
    val colors = LocalTeakColors.current
    val bitmap = artworkBitmap ?: rememberArtworkBitmap(artworkBytes)
    Box(modifier.fillMaxSize().background(colors.background)) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.25f
                        scaleY = 1.25f
                        alpha = if (colors.isDark) 0.72f else 0.60f
                    }
                    .blur(56.dp),
                contentScale = ContentScale.Crop,
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to colors.background.copy(alpha = if (colors.isDark) 0.28f else 0.20f),
                        0.38f to colors.background.copy(alpha = if (colors.isDark) 0.58f else 0.50f),
                        1f to colors.background.copy(alpha = if (colors.isDark) 0.82f else 0.76f),
                    ),
                ),
        )
        content()
    }
}

@Composable
fun TeakPlaybackControls(
    state: PlayerUiState,
    onPlayPause: () -> Unit,
    onRepeat: () -> Unit,
    onShuffle: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    glassColors: TeakColors = LocalTeakColors.current,
    isArtworkDark: Boolean = LocalTeakColors.current.isDark,
) {
    val colors = LocalTeakColors.current
    val main = if (compact) 52.dp else 64.dp
    val playPauseDescription = if (state.isPlaying) "暂停" else "播放"
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TeakPlayerIconButton(
            icon = MfIconKind.SHUFFLE,
            description = if (state.shuffle) "关闭随机播放" else "开启随机播放",
            onClick = onShuffle,
            tint = if (state.shuffle) colors.primary else colors.onBackgroundVariant,
            size = 44.dp,
        )
        Box(
            modifier = Modifier
                .size(main)
                .teakGlassControl(
                    shape = CircleShape,
                    colors = glassColors,
                    elevation = if (isArtworkDark) 10.dp else 8.dp,
                )
                .semantics {
                    contentDescription = playPauseDescription
                    role = Role.Button
                    onClick(label = playPauseDescription) {
                        onPlayPause()
                        true
                    }
                }
                .clickable(onClick = onPlayPause),
            contentAlignment = Alignment.Center,
        ) {
            MfIcon(
                if (state.isPlaying) MfIconKind.PAUSE else MfIconKind.PLAY,
                playPauseDescription,
                tint = if (isArtworkDark) Color.White else Color(0xFF202124),
                size = if (compact) 24.dp else 30.dp,
            )
        }
        TeakPlayerIconButton(
            icon = if (state.repeatMode == RepeatMode.ONE) MfIconKind.REPEAT_ONE else MfIconKind.REPEAT,
            description = "切换播放模式（当前 ${repeatLabel(state.repeatMode)}）",
            onClick = onRepeat,
            tint = if (state.repeatMode == RepeatMode.OFF) colors.onBackgroundVariant else colors.primary,
            size = 44.dp,
        )
    }
}

@Composable
fun TeakPlayerIconButton(
    icon: MfIconKind,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = LocalTeakColors.current.onBackground,
    size: Dp = 44.dp,
    iconSize: Dp = 22.dp,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        MfIcon(icon, description, tint = tint, size = iconSize)
    }
}

/** 首页底栏上方的迷你播放器；高度 68dp，保持底色柔和、进度线贴底。 */
@Composable
fun TeakMiniPlayer(
    state: PlayerUiState,
    artworkBytes: ByteArray?,
    onExpand: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    artworkBitmap: ImageBitmap? = null,
) {
    val colors = LocalTeakColors.current
    val shape = TeakContinuousCornerShape(20.dp)
    val track = state.currentTrack
    Column(
        modifier = modifier
            .fillMaxWidth()
            .teakGlass(shape, colors, shadowElevation = 8.dp)
            .clickable(onClick = onExpand),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (track == null) {
                Box(
                    Modifier.size(46.dp).clip(TeakContinuousCornerShape(12.dp))
                        .background(colors.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    MfIcon(MfIconKind.PLAY, null, tint = colors.onBackgroundVariant, size = 20.dp)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("还没有播放中的歌曲", color = colors.onBackground, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text("从本地音乐开始播放", color = colors.onBackgroundVariant, fontSize = 11.5.sp)
                }
            } else {
                AlbumArtwork(
                    trackId = track.id,
                    title = track.title,
                    artworkBytes = artworkBytes,
                    size = 46.dp,
                    cornerRadius = 12.dp,
                    artworkBitmap = artworkBitmap,
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        track.title,
                        color = colors.onBackground,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        track.artist,
                        color = colors.onBackgroundVariant,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TeakPlayerIconButton(
                    icon = if (state.isPlaying) MfIconKind.PAUSE else MfIconKind.PLAY,
                    description = if (state.isPlaying) "暂停" else "播放",
                    onClick = onPlayPause,
                    tint = colors.onBackground,
                    size = 40.dp,
                    iconSize = 22.dp,
                )
                TeakPlayerIconButton(
                    icon = MfIconKind.NEXT,
                    description = "下一首",
                    onClick = onNext,
                    tint = colors.onBackground,
                    size = 40.dp,
                    iconSize = 20.dp,
                )
            }
        }
        val fraction = state.durationMs?.takeIf { it > 0 }?.let {
            (state.positionMs.toFloat() / it).coerceIn(0f, 1f)
        } ?: 0f
        Box(Modifier.fillMaxWidth().height(2.dp)) {
            Box(
                Modifier.fillMaxWidth().height(2.dp).background(colors.onBackground.copy(alpha = 0.06f)),
            )
            Box(
                Modifier.fillMaxWidth(fraction).height(2.dp).background(colors.primary),
            )
        }
    }
}

@Composable
fun TeakNowPlayingScreen(
    state: PlayerUiState,
    lyrics: Lyrics?,
    artworkBytes: ByteArray?,
    onBack: () -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onVolume: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onRepeat: () -> Unit,
    onShuffle: () -> Unit,
    onFavorite: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenDevices: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    artworkBitmap: ImageBitmap? = null,
    onOpenComments: (() -> Unit)? = null,
    artworkForTrack: (Track) -> ByteArray? = { null },
) {
    val colors = LocalTeakColors.current
    val playerArtworkBitmap = artworkBitmap ?: rememberArtworkBitmap(artworkBytes)
    val artworkPalette = rememberArtworkPalette(playerArtworkBitmap)
    val artworkAccent = artworkPalette?.accent ?: colors.primary
    val artworkIsDark = artworkPalette?.isDark ?: colors.isDark
    val playerGlassColors = colors.copy(
        isDark = artworkIsDark,
        glassTint = if (artworkIsDark) Color.Black.copy(alpha = 0.60f) else Color.White.copy(alpha = 0.58f),
        glassHighlight = if (artworkIsDark) Color.White.copy(alpha = 0.15f) else Color.White.copy(alpha = 0.64f),
        glassEdge = if (artworkIsDark) Color.White.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.68f),
        shadow = Color.Black,
    )
    var showVolume by remember { mutableStateOf(false) }
    TeakArtworkBackdrop(artworkBytes, modifier, playerArtworkBitmap) {
        Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(TeakChromeDefaults.TopOverlayHeight)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TeakGlassBackButton(onClick = onBack, revealed = true)
                Spacer(Modifier.weight(1f))
                Text(
                    if (state.queue.size > 1 && state.queueIndex >= 0) "${state.queueIndex + 1} / ${state.queue.size} · 正在播放" else "正在播放",
                    color = colors.onBackground,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(Modifier.weight(1f))
                TeakTopGlassButton(
                    onClick = onOpenQueue,
                    contentDescription = "播放队列",
                    icon = MfIconKind.QUEUE,
                )
            }
            val track = state.currentTrack
            if (track == null) {
                Column(
                    Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    TeakEmptyState("还没有播放中的歌曲", "从本地音乐选择一首歌曲开始。")
                }
                return@Column
            }
            BoxWithConstraints(
                Modifier.weight(1f).fillMaxWidth().padding(bottom = 196.dp),
            ) {
                val artwork = minOf(maxWidth - 104.dp, maxHeight * 0.42f, 360.dp).coerceAtLeast(220.dp)
                Column(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(10.dp))
                    var coverSwipeDistance by remember(track.id) { mutableFloatStateOf(0f) }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(artwork * 1.18f)
                            .pointerInput(track.id) {
                                detectHorizontalDragGestures(
                                    onDragEnd = {
                                        val threshold = (size.width * 0.16f).coerceAtLeast(48.dp.toPx())
                                        when {
                                            coverSwipeDistance < -threshold -> onNext()
                                            coverSwipeDistance > threshold -> onPrevious()
                                        }
                                        coverSwipeDistance = 0f
                                    },
                                    onDragCancel = { coverSwipeDistance = 0f },
                                    onHorizontalDrag = { change, dragAmount ->
                                        change.consume()
                                        coverSwipeDistance += dragAmount
                                    },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        AlbumArtwork(
                            trackId = track.id,
                            title = track.title,
                            artworkBytes = artworkBytes,
                            size = artwork,
                            cornerRadius = 26.dp,
                            artworkBitmap = playerArtworkBitmap,
                            modifier = Modifier
                                .zIndex(1f)
                                .shadow(
                                    elevation = 14.dp,
                                    shape = TeakContinuousCornerShape(26.dp),
                                    clip = false,
                                )
                                .border(
                                    width = 0.6.dp,
                                    color = if (artworkIsDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.12f),
                                    shape = TeakContinuousCornerShape(26.dp),
                                ),
                        )
                    }
                    Spacer(Modifier.height(22.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                track.title,
                                color = colors.onBackground,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "${track.artist} · ${track.album}",
                                color = colors.onBackgroundVariant,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        TeakPlayerIconButton(
                            icon = if (track.isFavorite) MfIconKind.HEART_FILLED else MfIconKind.HEART,
                            description = if (track.isFavorite) "取消收藏" else "收藏",
                            onClick = onFavorite,
                            tint = if (track.isFavorite) colors.primary else colors.onBackgroundVariant,
                            size = 44.dp,
                            iconSize = 24.dp,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Column(
                        Modifier.fillMaxWidth(),
                    ) {
                        TeakProgressSlider(
                            progress = state.durationMs?.takeIf { it > 0 }?.let {
                                state.positionMs.toFloat() / it
                            } ?: 0f,
                            onSeek = { fraction ->
                                state.durationMs?.let { onSeek((fraction * it).toLong()) }
                            },
                            enabled = state.durationMs != null && state.durationMs > 0,
                            activeColor = artworkAccent,
                            glow = true,
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                formatDuration(state.positionMs),
                                color = colors.onBackgroundVariant,
                                fontSize = 11.5.sp,
                            )
                            Text(
                                formatDuration(state.durationMs ?: 0L),
                                color = colors.onBackgroundVariant,
                                fontSize = 11.5.sp,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    TeakPlaybackControls(
                        state = state,
                        onPlayPause = onPlayPause,
                        onRepeat = onRepeat,
                        onShuffle = onShuffle,
                        glassColors = playerGlassColors,
                        isArtworkDark = artworkIsDark,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clickable(onClick = onOpenLyrics).padding(6.dp),
                        ) {
                            MfIcon(MfIconKind.LYRICS, "歌词", tint = colors.onBackgroundVariant, size = 22.dp)
                            Text(
                                "歌词",
                                color = colors.onBackgroundVariant,
                                fontSize = 10.sp,
                                modifier = Modifier.clickable(onClick = onOpenLyrics),
                            )
                        }
                        if (onOpenComments != null) {
                            TeakPlayerIconButton(
                                icon = MfIconKind.MESSAGE,
                                description = "歌曲评论",
                                onClick = onOpenComments,
                                tint = colors.onBackgroundVariant,
                            )
                        }
                        TeakPlayerIconButton(
                            icon = MfIconKind.QUEUE,
                            description = "播放队列",
                            onClick = onOpenQueue,
                            tint = colors.onBackgroundVariant,
                        )
                        if (onOpenDevices != null) {
                            TeakPlayerIconButton(
                                icon = MfIconKind.SETTINGS,
                                description = "输出设备",
                                onClick = onOpenDevices,
                                tint = colors.onBackgroundVariant,
                            )
                        }
                        TeakPlayerIconButton(
                            icon = if (state.muted) MfIconKind.MUTE else MfIconKind.VOLUME,
                            description = if (state.muted) "取消静音" else "静音",
                            onClick = onToggleMute,
                            tint = colors.onBackgroundVariant,
                        )
                        TeakPlayerIconButton(
                            icon = MfIconKind.SPEED,
                            description = "音量",
                            onClick = { showVolume = !showVolume },
                            tint = colors.onBackgroundVariant,
                        )
                    }
                    AnimatedVisibility(visible = showVolume) {
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            MfIcon(MfIconKind.VOLUME, null, tint = colors.onBackgroundVariant, size = 18.dp)
                            Spacer(Modifier.width(10.dp))
                            TeakProgressSlider(
                                progress = if (state.muted) 0f else state.volume,
                                onSeek = onVolume,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    if (state.outputDevices.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "输出设备：${state.outputDevices.size} 个可用",
                            color = colors.onBackgroundVariant,
                            fontSize = 11.5.sp,
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        }
    }
}

@Composable
fun TeakLyricsScreen(
    state: PlayerUiState,
    lyrics: Lyrics?,
    artworkBytes: ByteArray?,
    onBack: () -> Unit,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    artworkBitmap: ImageBitmap? = null,
    lyricStyle: Md3LyricStyle = Md3LyricStyle.Default,
    onLyricStyleChange: ((Md3LyricStyle) -> Unit)? = null,
    onLyricSeek: ((Long) -> Boolean)? = null,
) {
    val colors = LocalTeakColors.current
    val track = state.currentTrack
    var settingsOpen by remember { mutableStateOf(false) }
    var localStyle by remember { mutableStateOf(lyricStyle) }
    LaunchedEffect(lyricStyle) {
        localStyle = lyricStyle
    }
    TeakArtworkBackdrop(artworkBytes, modifier, artworkBitmap) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(TeakChromeDefaults.TopOverlayHeight)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TeakGlassBackButton(onClick = onBack, revealed = true)
                Spacer(Modifier.weight(1f))
                Text(
                    track?.title ?: "歌词",
                    color = colors.onBackground,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.weight(1f))
                TeakTopGlassButton(
                    onClick = { settingsOpen = true },
                    contentDescription = "歌词效果",
                    icon = MfIconKind.SETTINGS,
                )
            }
            if (lyrics == null || lyrics.isEmpty) {
                Column(
                    Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    TeakEmptyState(
                        "暂无歌词",
                        "将同名 .lrc 文件放在音频旁边，或使用带歌词标签的文件",
                    )
                }
                return@Column
            }
            PlatformAppleLyricsView(
                lyrics = lyrics,
                state = state,
                onSeek = { positionMs ->
                    if (onLyricSeek != null) {
                        onLyricSeek(positionMs)
                    } else {
                        onSeek(positionMs)
                        true
                    }
                },
                style = localStyle,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
    Md3LyricSettingsSheet(
        visible = settingsOpen,
        style = localStyle,
        onStyleChange = { next ->
            localStyle = next
            onLyricStyleChange?.invoke(next)
        },
        onDismiss = { settingsOpen = false },
    )
}

@Composable
fun TeakQueueSheet(
    visible: Boolean,
    state: PlayerUiState,
    artworkProvider: (String) -> ByteArray?,
    onDismiss: () -> Unit,
    onPlayIndex: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
) {
    val colors = LocalTeakColors.current
    TeakBottomSheet(visible = visible, onDismiss = onDismiss, title = "播放队列") {
        if (state.queue.isEmpty()) {
            TeakEmptyState("队列为空", "从本地音乐选择歌曲或歌单开始播放")
        } else {
            LazyColumn(Modifier.fillMaxWidth().height(420.dp)) {
                itemsIndexed(state.queue) { index, track ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(TeakContinuousCornerShape(14.dp))
                            .clickable { onPlayIndex(index) }
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (index == state.queueIndex) {
                            MfIcon(MfIconKind.PLAY, "正在播放", tint = colors.primary, size = 16.dp)
                            Spacer(Modifier.width(8.dp))
                        } else {
                            Text(
                                "${index + 1}",
                                color = colors.onBackgroundVariant,
                                fontSize = 12.sp,
                                modifier = Modifier.width(24.dp),
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        AlbumArtwork(
                            trackId = track.id,
                            title = track.title,
                            artworkBytes = artworkProvider(track.id),
                            size = 38.dp,
                            cornerRadius = 10.dp,
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                track.title,
                                color = if (index == state.queueIndex) colors.primary else colors.onBackground,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                track.artist,
                                color = colors.onBackgroundVariant,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                            )
                        }
                        TeakPlayerIconButton(
                            icon = MfIconKind.CLOSE,
                            description = "从队列移除",
                            onClick = { onRemove(index) },
                            tint = colors.onBackgroundVariant,
                            size = 32.dp,
                            iconSize = 16.dp,
                        )
                    }
                }
            }
        }
    }
}
