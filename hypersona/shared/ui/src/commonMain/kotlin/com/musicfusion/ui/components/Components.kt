package com.musicfusion.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Image
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import com.musicfusion.ui.design.AlbumArtworkPalette
import com.musicfusion.ui.design.LocalMfDark
import com.musicfusion.ui.design.LocalMfDimensions
import com.musicfusion.ui.design.LocalMfRadius
import com.musicfusion.ui.design.LocalMfSpacing
import com.musicfusion.ui.design.MfIconSize
import com.musicfusion.ui.design.decodeArtwork
import com.musicfusion.ui.lyrics.Lyrics
import com.musicfusion.ui.lyrics.LyricsLine
import com.musicfusion.ui.lyrics.formatDuration
import com.musicfusion.ui.model.Playlist
import com.musicfusion.ui.model.PlayerUiState
import com.musicfusion.ui.model.RepeatMode
import com.musicfusion.ui.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun AlbumArtwork(
    trackId: String,
    title: String,
    artworkBytes: ByteArray?,
    modifier: Modifier = Modifier,
    size: Dp = LocalMfDimensions.current.artworkSmall.dp,
    cornerRadius: Dp = LocalMfRadius.current.medium.dp,
    artworkBitmap: ImageBitmap? = null,
) {
    val bitmap by produceState<ImageBitmap?>(
        initialValue = artworkBitmap,
        trackId,
        artworkBytes,
        artworkBitmap,
    ) {
        value = artworkBitmap ?: withContext(Dispatchers.Default) {
            decodeArtwork(artworkBytes)
        }
    }
    val palette = AlbumArtworkPalette.forId(trackId)
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier.size(size).clip(shape).background(
            Brush.linearGradient(palette)
        ),
        contentAlignment = Alignment.Center
    ) {
        val image = bitmap
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = "专辑封面：$title",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            MfIcon(
                kind = MfIconKind.MUSIC,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.92f),
                size = size * 0.42f,
            )
        }
    }
}

@Composable
fun TrackRow(
    track: Track,
    isCurrent: Boolean,
    artworkBytes: ByteArray?,
    onPlay: () -> Unit,
    onFavorite: () -> Unit,
    modifier: Modifier = Modifier,
    onMore: (() -> Unit)? = null
) {
    val spacing = LocalMfSpacing.current
    val radius = LocalMfRadius.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(radius.medium.dp))
            .background(
                if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                else Color.Transparent
            )
            .clickable(onClick = onPlay)
            .padding(horizontal = spacing.sm.dp, vertical = spacing.xs.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AlbumArtwork(track.id, track.title, artworkBytes, size = LocalMfDimensions.current.artworkSmall.dp)
        Spacer(Modifier.width(spacing.md.dp))
        Column(Modifier.weight(1f)) {
            Text(
                track.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
            Text(
                "${track.artist} · ${track.album}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (isCurrent) {
            MfIcon(MfIconKind.PLAY, "正在播放", tint = MaterialTheme.colorScheme.primary, size = MfIconSize.small)
            Spacer(Modifier.width(spacing.xs.dp))
        }
        IconAction(
            kind = if (track.isFavorite) MfIconKind.HEART_FILLED else MfIconKind.HEART,
            description = if (track.isFavorite) "取消收藏" else "收藏",
            onClick = onFavorite,
            tint = if (track.isFavorite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (onMore != null) {
            IconAction(MfIconKind.MORE, "更多操作", onMore, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun IconAction(
    kind: MfIconKind,
    description: String,
    onClick: () -> Unit,
    tint: Color
) {
    MfIconButton(kind, description, onClick, tint = tint)
}

@Composable
fun SectionTitle(title: String, action: String? = null, onAction: (() -> Unit)? = null) {
    val spacing = LocalMfSpacing.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = spacing.lg.dp, bottom = spacing.sm.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) {
            TextButton(onClick = onAction) { Text(action) }
        }
    }
}

@Composable
fun EmptyState(
    title: String,
    description: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(LocalMfSpacing.current.xl.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(LocalMfSpacing.current.xs.dp))
        Text(
            description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(LocalMfSpacing.current.sm.dp))
            TextButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
fun LoadingState(label: String = "正在准备…", modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(LocalMfSpacing.current.lg.dp), verticalAlignment = Alignment.CenterVertically) {
        LinearProgressIndicator(Modifier.width(40.dp))
        Spacer(Modifier.width(LocalMfSpacing.current.sm.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun ErrorState(message: String, onRetry: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(LocalMfSpacing.current.lg.dp)) {
        Text("播放状态异常", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(LocalMfSpacing.current.xs.dp))
        Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (onRetry != null) {
            Spacer(Modifier.height(LocalMfSpacing.current.sm.dp))
            TextButton(onClick = onRetry) { Text("重试") }
        }
    }
}

@Composable
fun SearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "搜索本地歌曲、艺术家、专辑",
    focusRequester: androidx.compose.ui.focus.FocusRequester? = null
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier
            .fillMaxWidth()
            .let { if (focusRequester != null) it.focusRequester(focusRequester) else it }
            .onFocusChanged { onFocusChanged(it.isFocused) },
        singleLine = true,
        leadingIcon = { MfIcon(MfIconKind.SEARCH, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        placeholder = { Text(placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { })
    )
}

@Composable
fun PlaybackProgressBar(
    positionMs: Long,
    durationMs: Long?,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    showLabels: Boolean = true
) {
    val duration = durationMs ?: 0L
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableStateOf(0f) }
    val fraction = if (duration > 0) (positionMs.toFloat() / duration).coerceIn(0f, 1f) else 0f
    LaunchedEffect(positionMs, duration) {
        if (!dragging) dragValue = fraction
    }
    Column(modifier.fillMaxWidth()) {
        Slider(
            value = if (dragging) dragValue else fraction,
            onValueChange = { value ->
                if (duration > 0) {
                    dragging = true
                    dragValue = value
                }
            },
            onValueChangeFinished = {
                if (duration > 0) onSeek((dragValue * duration).toLong())
                dragging = false
            },
            enabled = duration > 0,
            modifier = Modifier.semantics {
                contentDescription = "播放进度"
                stateDescription = "${formatDuration(positionMs)} / ${formatDuration(duration)}"
            }
        )
        if (showLabels) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatDuration(if (dragging) (dragValue * duration).toLong() else positionMs), style = MaterialTheme.typography.labelSmall)
                Text(formatDuration(duration), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun MiniProgress(positionMs: Long, durationMs: Long?, modifier: Modifier = Modifier) {
    val fraction = if (durationMs != null && durationMs > 0) {
        (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    } else 0f
    Box(modifier.fillMaxWidth().height(2.dp).background(MaterialTheme.colorScheme.surfaceVariant)) {
        Box(Modifier.fillMaxWidth(fraction).height(2.dp).background(MaterialTheme.colorScheme.primary))
    }
}

@Composable
fun MiniPlayer(
    state: PlayerUiState,
    artworkBytes: ByteArray?,
    onExpand: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = LocalMfSpacing.current
    val radius = LocalMfRadius.current
    Surface(
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = radius.large.dp, topEnd = radius.large.dp)),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onExpand).padding(horizontal = spacing.md.dp, vertical = spacing.sm.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val track = state.currentTrack
                if (track == null) {
                    MfIcon(MfIconKind.PLAY, "播放器", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(spacing.sm.dp))
                    Column(Modifier.weight(1f)) {
                        Text("还没有播放中的歌曲", style = MaterialTheme.typography.titleMedium)
                        Text("从本地音乐开始播放", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    AlbumArtwork(track.id, track.title, artworkBytes, size = LocalMfDimensions.current.artworkSmall.dp)
                    Spacer(Modifier.width(spacing.sm.dp))
                    Column(Modifier.weight(1f)) {
                        Text(track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(track.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (state.hasTrack) {
                    MfIconButton(
                        if (state.isPlaying) MfIconKind.PAUSE else MfIconKind.PLAY,
                        if (state.isPlaying) "暂停" else "播放",
                        onPlayPause
                    )
                    MfIconButton(MfIconKind.NEXT, "下一首", onNext)
                }
            }
            MiniProgress(state.positionMs, state.durationMs)
        }
    }
}

@Composable
fun SuperIslandPlayerCard(
    state: PlayerUiState,
    artworkBytes: ByteArray?,
    onPlayPause: () -> Unit,
    onExpand: () -> Unit,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val spacing = LocalMfSpacing.current
    val radius = LocalMfRadius.current
    val track = state.currentTrack
    Card(
        modifier = modifier.fillMaxWidth().animateContentSize(),
        shape = RoundedCornerShape(radius.xlarge.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(spacing.md.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (track != null) {
                    AlbumArtwork(track.id, track.title, artworkBytes, size = LocalMfDimensions.current.artworkSmall.dp)
                    Spacer(Modifier.width(spacing.md.dp))
                    Column(Modifier.weight(1f)) {
                        Text("MusicFusion 正在播放", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text(track.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f), maxLines = 1)
                    }
                    MfIconButton(
                        if (state.isPlaying) MfIconKind.PAUSE else MfIconKind.PLAY,
                        if (state.isPlaying) "暂停" else "播放",
                        onPlayPause,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    MfIconButton(
                        if (expanded) MfIconKind.CHEVRON_UP else MfIconKind.CHEVRON_DOWN,
                        if (expanded) "收起播放卡片" else "展开播放卡片",
                        { expanded = !expanded },
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                } else {
                    Column(Modifier.weight(1f)) {
                        Text("Super Island 风格播放卡片", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text("播放一首本地歌曲后显示播放状态", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f))
                    }
                }
            }
            AnimatedVisibility(visible = expanded) {
                Column(Modifier.padding(start = spacing.md.dp, end = spacing.md.dp, bottom = spacing.md.dp)) {
                    if (track != null) {
                        PlaybackProgressBar(state.positionMs, state.durationMs, onSeek = onSeek)
                        TextButton(onClick = onExpand) { Text("打开完整播放器") }
                    }
                }
            }
        }
    }
}

@Composable
fun PlaybackControls(
    state: PlayerUiState,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onRepeat: () -> Unit,
    onShuffle: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val iconSize = if (compact) MfIconSize.medium else MfIconSize.large
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        MfIconButton(
            MfIconKind.SHUFFLE,
            if (state.shuffle) "关闭随机播放" else "开启随机播放",
            onShuffle,
            tint = if (state.shuffle) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        MfIconButton(MfIconKind.PREVIOUS, "上一首", onPrevious)
        androidx.compose.material3.IconButton(onClick = onPlayPause, modifier = Modifier.size(if (compact) 48.dp else 64.dp)) {
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxSize()
            ) {
                Box(contentAlignment = Alignment.Center) {
                    MfIcon(
                        if (state.isPlaying) MfIconKind.PAUSE else MfIconKind.PLAY,
                        if (state.isPlaying) "暂停" else "播放",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        size = iconSize
                    )
                }
            }
        }
        MfIconButton(MfIconKind.NEXT, "下一首", onNext)
        MfIconButton(
            when (state.repeatMode) {
                RepeatMode.OFF -> MfIconKind.REPEAT
                RepeatMode.ALL -> MfIconKind.REPEAT
                RepeatMode.ONE -> MfIconKind.REPEAT_ONE
            },
            "切换播放模式（当前 ${repeatLabel(state.repeatMode)}）",
            onRepeat,
            tint = if (state.repeatMode == RepeatMode.OFF) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
        )
    }
}

fun repeatLabel(mode: RepeatMode): String = when (mode) {
    RepeatMode.OFF -> "顺序播放"
    RepeatMode.ALL -> "列表循环"
    RepeatMode.ONE -> "单曲循环"
}

@Composable
fun VolumeControl(
    volume: Float,
    muted: Boolean,
    onVolume: (Float) -> Unit,
    onToggleMute: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        MfIconButton(if (muted) MfIconKind.MUTE else MfIconKind.VOLUME, if (muted) "取消静音" else "静音", onToggleMute)
        Slider(
            value = if (muted) 0f else volume,
            onValueChange = onVolume,
            modifier = Modifier.width(120.dp)
        )
    }
}

@Composable
fun QueuePanel(
    state: PlayerUiState,
    artworkProvider: (String) -> ByteArray?,
    onPlayIndex: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxSize().padding(LocalMfSpacing.current.md.dp)) {
        Text("播放队列", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(LocalMfSpacing.current.sm.dp))
        if (state.queue.isEmpty()) {
            EmptyState("队列为空", "从本地音乐选择歌曲或歌单开始播放")
        } else {
            LazyColumn {
                itemsIndexed(state.queue) { index, track ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onPlayIndex(index) }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${index + 1}", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(24.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                track.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (index == state.queueIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(track.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                        if (index > 0) MfIconButton(MfIconKind.CHEVRON_UP, "上移", { onMove(index, index - 1) })
                        if (index < state.queue.lastIndex) MfIconButton(MfIconKind.CHEVRON_DOWN, "下移", { onMove(index, index + 1) })
                        MfIconButton(MfIconKind.CLOSE, "从队列移除", { onRemove(index) })
                    }
                }
            }
        }
    }
}

@Composable
fun LyricsPanel(
    lyrics: Lyrics?,
    currentLineIndex: Int,
    positionMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = LocalMfSpacing.current
    if (lyrics == null || lyrics.isEmpty) {
        EmptyState("暂无歌词", "将同名 .lrc 文件放在音频旁边，或使用带歌词标签的文件", modifier = modifier)
        return
    }
    val listState = rememberLazyListState()
    LaunchedEffect(currentLineIndex) {
        if (currentLineIndex >= 0 && currentLineIndex < lyrics.lines.size) {
            listState.animateScrollToItem(currentLineIndex)
        }
    }
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize().padding(horizontal = spacing.lg.dp),
        verticalArrangement = Arrangement.spacedBy(spacing.sm.dp)
    ) {
        itemsIndexed(lyrics.lines) { index, line ->
            val active = index == currentLineIndex
            val wordIndex = if (active) lyrics.lines[index].words.indexOfLast { it.startMs <= positionMs } else -1
            Column(
                Modifier.fillMaxWidth()
                    .clickable(enabled = line.startMs >= 0) { onSeek(line.startMs) }
                    .padding(vertical = spacing.xs.dp)
            ) {
                Text(
                    text = buildLyricLine(line, wordIndex),
                    style = if (active) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                )
                line.translation?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f))
                }
            }
        }
    }
}

private fun buildLyricLine(line: LyricsLine, currentWordIndex: Int) = buildAnnotatedString {
    if (line.words.isEmpty()) {
        append(line.text)
    } else {
        line.words.forEachIndexed { index, word ->
            if (index == currentWordIndex) {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(word.text) }
            } else {
                append(word.text)
            }
        }
    }
}

@Composable
fun PlaylistCard(
    playlist: Playlist,
    trackCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val radius = LocalMfRadius.current
    Card(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(radius.large.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(LocalMfSpacing.current.md.dp)) {
            Box(
                Modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(radius.medium.dp))
                    .background(Brush.linearGradient(AlbumArtworkPalette.forId(playlist.id)))
            )
            Spacer(Modifier.height(LocalMfSpacing.current.sm.dp))
            Text(playlist.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("$trackCount 首歌曲", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
