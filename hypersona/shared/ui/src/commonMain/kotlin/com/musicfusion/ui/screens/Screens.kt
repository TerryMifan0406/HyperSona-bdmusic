package com.musicfusion.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musicfusion.ui.components.AlbumArtwork
import com.musicfusion.ui.components.MfIcon
import com.musicfusion.ui.components.MfIconKind
import com.musicfusion.ui.design.AlbumArtworkPalette
import com.musicfusion.ui.lyrics.Lyrics
import com.musicfusion.ui.lyrics.formatDuration
import com.musicfusion.ui.model.AppSection
import com.musicfusion.ui.model.LibrarySnapshot
import com.musicfusion.ui.model.Playlist
import com.musicfusion.ui.model.PlayerUiState
import com.musicfusion.ui.model.Track
import com.musicfusion.ui.teak.LocalTeakColors
import com.musicfusion.ui.teak.TeakAlbumCard
import com.musicfusion.ui.teak.TeakButton
import com.musicfusion.ui.teak.TeakButtonStyle
import com.musicfusion.ui.teak.TeakBottomContentPadding
import com.musicfusion.ui.teak.TeakCard
import com.musicfusion.ui.teak.TeakChipRow
import com.musicfusion.ui.teak.TeakContinuousCornerShape
import com.musicfusion.ui.teak.TeakDialog
import com.musicfusion.ui.teak.TeakEmptyState
import com.musicfusion.ui.teak.TeakGlassBackButton
import com.musicfusion.ui.teak.TeakIconPillButton
import com.musicfusion.ui.teak.TeakLyricsScreen
import com.musicfusion.ui.teak.TeakNowPlayingScreen
import com.musicfusion.ui.teak.TeakPageScaffold
import com.musicfusion.ui.teak.TeakPagerTabs
import com.musicfusion.ui.teak.TeakPlaylistCard
import com.musicfusion.ui.teak.TeakSearchField
import com.musicfusion.ui.teak.TeakSectionHeader
import com.musicfusion.ui.teak.TeakTextField
import com.musicfusion.ui.teak.TeakTopGlassButton
import com.musicfusion.ui.teak.TeakTrackRow
import com.musicfusion.ui.teak.TrackTeakPageScroll
import com.musicfusion.ui.teak.rememberTeakPageScrollState
import com.musicfusion.ui.teak.teakPageContentTopPadding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class LibrarySort { TITLE, ARTIST, ALBUM, RECENT }

fun sortedTracks(tracks: List<Track>, sort: LibrarySort): List<Track> = when (sort) {
    LibrarySort.TITLE -> tracks.sortedBy { it.title.lowercase() }
    LibrarySort.ARTIST -> tracks.sortedWith(compareBy({ it.artist.lowercase() }, { it.title.lowercase() }))
    LibrarySort.ALBUM -> tracks.sortedWith(compareBy({ it.album.lowercase() }, { it.title.lowercase() }))
    LibrarySort.RECENT -> tracks.sortedByDescending { it.durationMs }
}

@Composable
fun HomeScreen(
    snapshot: LibrarySnapshot,
    player: PlayerUiState,
    artwork: (String) -> ByteArray?,
    onPlay: (Track, List<Track>) -> Unit,
    onPlayPlaylist: (Playlist, List<Track>) -> Unit,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onNavigate: (AppSection) -> Unit,
    onImport: () -> Unit,
    onOpenPlayer: () -> Unit,
    onFavorite: (Track) -> Unit,
    modifier: Modifier = Modifier,
    onDevices: () -> Unit = {},
    onAccount: (() -> Unit)? = null
) {
    val colors = LocalTeakColors.current
    val pageState = rememberTeakPageScrollState()
    val listState = rememberLazyListState()
    TrackTeakPageScroll(listState, pageState)
    val recent = snapshot.recentTrackIds.mapNotNull { snapshot.track(it) }.take(8)
    val allTracks = snapshot.tracks
    val added = snapshot.recentlyAdded().take(6).ifEmpty { allTracks.take(6) }
    val favorites = snapshot.favorites().take(5)
    val albums = remember(snapshot.tracks) {
        snapshot.tracks.groupBy { it.album.ifBlank { "未知专辑" } }.entries.take(10)
    }

    TeakPageScaffold(
        title = "首页",
        subtitle = "你的本地音乐空间",
        pageState = pageState,
        modifier = modifier,
        actions = {
            TeakTopGlassButton(
                onClick = { onNavigate(AppSection.SEARCH) },
                contentDescription = "搜索",
                icon = MfIconKind.SEARCH,
            )
            TeakTopGlassButton(
                onClick = onDevices,
                contentDescription = "设备与同步",
                icon = MfIconKind.SETTINGS,
            )
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(colors.primary, colors.primary.copy(alpha = 0.65f)),
                        ),
                    )
                    .clickable {
                        if (onAccount != null) onAccount() else onNavigate(AppSection.FAVORITES)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text("M", color = colors.onPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
        },
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = teakPageContentTopPadding(true),
                bottom = 148.dp,
            ),
        ) {
            item { ContinueListeningCard(player, artwork, onPlayPause, onOpenPlayer) }
            item {
                Row(
                    Modifier.fillMaxWidth().padding(top = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    QuickEntry("搜索", MfIconKind.SEARCH, Modifier.weight(1f)) { onNavigate(AppSection.SEARCH) }
                    QuickEntry("本地", MfIconKind.LIBRARY, Modifier.weight(1f)) { onNavigate(AppSection.LIBRARY) }
                    QuickEntry("收藏", MfIconKind.HEART, Modifier.weight(1f)) { onNavigate(AppSection.FAVORITES) }
                    QuickEntry("导入", MfIconKind.IMPORT, Modifier.weight(1f), onImport)
                }
            }
            if (recent.isNotEmpty()) {
                item {
                    TeakSectionHeader("最近播放", action = "查看全部") { onNavigate(AppSection.LIBRARY) }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(recent, key = { "recent-${it.id}" }) { track ->
                            TeakTrackTile(
                                track = track,
                                isCurrent = player.currentTrack?.id == track.id,
                                artworkBytes = artwork(track.id),
                                onClick = { onPlay(track, recent) },
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
            if (added.isNotEmpty()) {
                item { TeakSectionHeader("最近添加", action = "本地音乐") { onNavigate(AppSection.LIBRARY) } }
                items(added, key = { "added-${it.id}" }) { track ->
                    TeakTrackRow(
                        track = track,
                        isCurrent = player.currentTrack?.id == track.id,
                        artworkBytes = artwork(track.id),
                        onPlay = { onPlay(track, allTracks) },
                        onFavorite = { onFavorite(track) },
                    )
                }
            }
            if (snapshot.playlists.isNotEmpty()) {
                item {
                    TeakSectionHeader("我的歌单", action = "管理") { onNavigate(AppSection.PLAYLISTS) }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(snapshot.playlists, key = { "playlist-${it.id}" }) { playlist ->
                            TeakPlaylistCard(
                                playlist = playlist,
                                trackCount = playlist.trackIds.size,
                                onClick = {
                                    onPlayPlaylist(playlist, playlist.trackIds.mapNotNull(snapshot::track))
                                },
                            )
                        }
                    }
                }
            }
            if (albums.isNotEmpty()) {
                item {
                    TeakSectionHeader("专辑", action = "查看全部") { onNavigate(AppSection.LIBRARY) }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(albums, key = { "album-${it.key}" }) { entry ->
                            val first = entry.value.firstOrNull() ?: return@items
                            TeakAlbumCard(
                                album = entry.key,
                                artist = first.artist,
                                track = first,
                                artworkBytes = artwork(first.id),
                                onClick = { onPlay(first, entry.value) },
                            )
                        }
                    }
                }
            }
            if (favorites.isNotEmpty()) {
                item { TeakSectionHeader("收藏", action = "查看全部") { onNavigate(AppSection.FAVORITES) } }
                items(favorites, key = { "fav-${it.id}" }) { track ->
                    TeakTrackRow(
                        track = track,
                        isCurrent = player.currentTrack?.id == track.id,
                        artworkBytes = artwork(track.id),
                        onPlay = { onPlay(track, favorites) },
                        onFavorite = { onFavorite(track) },
                    )
                }
            }
            if (allTracks.isEmpty()) {
                item {
                    TeakEmptyState(
                        "还没有本地音乐",
                        "导入你拥有合法访问权的 WAV、MP3、FLAC 等本地音频。",
                        actionLabel = "开始导入",
                        onAction = onImport,
                    )
                }
            }
        }
    }
}

@Composable
private fun ContinueListeningCard(
    player: PlayerUiState,
    artwork: (String) -> ByteArray?,
    onPlayPause: () -> Unit,
    onOpenPlayer: () -> Unit,
) {
    val colors = LocalTeakColors.current
    val track = player.currentTrack
    TeakCard(Modifier.fillMaxWidth()) {
        if (track == null) {
            Column(Modifier.padding(18.dp)) {
                Text("开始你的本地音乐", color = colors.onBackground, fontSize = 20.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "导入本地文件，MusicFusion 会建立索引、读取封面与歌词。",
                    color = colors.onBackgroundVariant,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            }
        } else {
            Box(Modifier.fillMaxWidth()) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(112.dp)
                        .background(
                            Brush.linearGradient(
                                listOf(colors.primaryContainer, colors.surfaceContainer),
                            ),
                        ),
                )
                Row(
                    Modifier.fillMaxWidth().clickable(onClick = onOpenPlayer).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AlbumArtwork(
                        trackId = track.id,
                        title = track.title,
                        artworkBytes = artwork(track.id),
                        size = 84.dp,
                        cornerRadius = 18.dp,
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("继续聆听", color = colors.onBackgroundVariant, fontSize = 11.5.sp)
                        Spacer(Modifier.height(3.dp))
                        Text(
                            track.title,
                            color = colors.onBackground,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            track.artist,
                            color = colors.onBackgroundVariant,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(10.dp))
                        val fraction = player.durationMs?.takeIf { it > 0 }?.let {
                            (player.positionMs.toFloat() / it).coerceIn(0f, 1f)
                        } ?: 0f
                        Box(Modifier.fillMaxWidth().height(2.dp)) {
                            Box(Modifier.fillMaxSize().background(colors.onBackground.copy(alpha = 0.08f)))
                            Box(Modifier.fillMaxWidth(fraction).height(2.dp).background(colors.primary))
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(colors.primary)
                            .clickable(onClick = onPlayPause),
                        contentAlignment = Alignment.Center,
                    ) {
                        MfIcon(
                            if (player.isPlaying) MfIconKind.PAUSE else MfIconKind.PLAY,
                            if (player.isPlaying) "暂停" else "播放",
                            tint = colors.onPrimary,
                            size = 24.dp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickEntry(
    label: String,
    icon: MfIconKind,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = LocalTeakColors.current
    Column(
        modifier = modifier
            .clip(TeakContinuousCornerShape(18.dp))
            .background(colors.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(vertical = 13.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MfIcon(icon, label, tint = colors.primary, size = 22.dp)
        Spacer(Modifier.height(6.dp))
        Text(label, color = colors.onBackground, fontSize = 11.5.sp, maxLines = 1)
    }
}

@Composable
private fun TeakTrackTile(
    track: Track,
    isCurrent: Boolean,
    artworkBytes: ByteArray?,
    onClick: () -> Unit,
) {
    val colors = LocalTeakColors.current
    Column(
        modifier = Modifier.width(128.dp).clickable(onClick = onClick),
    ) {
        AlbumArtwork(
            trackId = track.id,
            title = track.title,
            artworkBytes = artworkBytes,
            size = 128.dp,
            cornerRadius = 18.dp,
        )
        Spacer(Modifier.height(7.dp))
        Text(
            track.title,
            color = if (isCurrent) colors.primary else colors.onBackground,
            fontSize = 13.sp,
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
}

@Composable
fun SearchScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    snapshot: LibrarySnapshot,
    artwork: (String) -> ByteArray?,
    onPlay: (Track, List<Track>) -> Unit,
    onFavorite: (Track) -> Unit,
    onOpenPlaylist: (Playlist) -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: androidx.compose.ui.focus.FocusRequester? = null,
    onBack: (() -> Unit)? = null,
) {
    val colors = LocalTeakColors.current
    val listState = rememberLazyListState()
    val statusTop = androidx.compose.foundation.layout.WindowInsets.statusBars
        .asPaddingValues().calculateTopPadding()
    LaunchedEffect(focusRequester) {
        runCatching { focusRequester?.requestFocus() }
    }
    val normalized = query.trim()
    val tracks by produceState(emptyList<Track>(), normalized, snapshot.tracks) {
        value = withContext(Dispatchers.Default) {
            if (normalized.isEmpty()) emptyList() else snapshot.tracks.filter {
                it.title.contains(normalized, ignoreCase = true) ||
                    it.artist.contains(normalized, ignoreCase = true) ||
                    it.album.contains(normalized, ignoreCase = true)
            }
        }
    }
    val playlists by produceState(emptyList<Playlist>(), normalized, snapshot.playlists) {
        value = withContext(Dispatchers.Default) {
            if (normalized.isEmpty()) emptyList() else snapshot.playlists.filter {
                it.name.contains(normalized, ignoreCase = true)
            }
        }
    }
    androidx.compose.foundation.layout.Box(
        modifier.fillMaxSize().background(colors.background),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = statusTop + 70.dp,
                bottom = TeakBottomContentPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            when {
                normalized.isEmpty() -> item {
                    SearchLandingContent(
                        snapshot = snapshot,
                        artwork = artwork,
                        onPickKeyword = onQueryChange,
                        onPlay = onPlay,
                        onFavorite = onFavorite,
                    )
                }
                tracks.isEmpty() && playlists.isEmpty() -> item {
                    Box(
                        Modifier.fillMaxWidth().height(320.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "没有找到相关内容",
                            color = colors.onBackgroundVariant,
                            fontSize = 13.sp,
                        )
                    }
                }
                else -> {
                    if (playlists.isNotEmpty()) {
                        item { TeakSectionHeader("歌单") }
                        items(playlists, key = { "sp-${it.id}" }) { playlist ->
                            TeakCard(
                                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                onClick = { onOpenPlaylist(playlist) },
                            ) {
                                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        Modifier
                                            .size(44.dp)
                                            .clip(TeakContinuousCornerShape(12.dp))
                                            .background(Brush.linearGradient(AlbumArtworkPalette.forId(playlist.id))),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        MfIcon(MfIconKind.MUSIC, null, tint = androidx.compose.ui.graphics.Color.White, size = 20.dp)
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(playlist.name, color = colors.onBackground, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                        Text("${playlist.trackIds.size} 首歌曲", color = colors.onBackgroundVariant, fontSize = 11.5.sp)
                                    }
                                    MfIcon(MfIconKind.CHEVRON_DOWN, null, tint = colors.onBackgroundVariant, size = 16.dp, modifier = Modifier.padding(end = 4.dp))
                                }
                            }
                        }
                    }
                    if (tracks.isNotEmpty()) {
                        item { TeakSectionHeader("歌曲") }
                        items(tracks, key = { "st-${it.id}" }) { track ->
                            TeakTrackRow(
                                track = track,
                                isCurrent = false,
                                artworkBytes = artwork(track.id),
                                onPlay = { onPlay(track, tracks) },
                                onFavorite = { onFavorite(track) },
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.background.copy(alpha = 0.94f))
                .statusBarsPadding()
                .height(64.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                TeakGlassBackButton(onClick = onBack, revealed = true)
                Spacer(Modifier.width(8.dp))
            }
            TeakSearchField(
                query = query,
                onQueryChange = onQueryChange,
                onFocusChanged = onFocusChanged,
                focusRequester = focusRequester,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SearchLandingContent(
    snapshot: LibrarySnapshot,
    artwork: (String) -> ByteArray?,
    onPickKeyword: (String) -> Unit,
    onPlay: (Track, List<Track>) -> Unit,
    onFavorite: (Track) -> Unit,
) {
    val colors = LocalTeakColors.current
    val recent = snapshot.recentlyAdded().ifEmpty { snapshot.tracks }
    val suggestions = remember(snapshot.tracks) {
        (
            snapshot.tracks.map { it.artist } +
                snapshot.tracks.map { it.album } +
                snapshot.playlists.map { it.name }
            )
            .filter { it.isNotBlank() }
            .distinct()
            .take(8)
    }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        if (suggestions.isNotEmpty()) {
            TeakSectionHeader("热搜")
            TeakCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                    suggestions.chunked(2).forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            row.forEach { word ->
                                SearchKeywordCell(
                                    word = word,
                                    onClick = { onPickKeyword(word) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        TeakSectionHeader("最近添加", action = "全部") {
            onPickKeyword("")
        }
        if (recent.isEmpty()) {
            TeakCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp)) {
                    Text(
                        "还没有可搜索的音乐",
                        color = colors.onBackground,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        "导入本地音乐后，歌曲、艺术家和专辑会出现在这里。",
                        color = colors.onBackgroundVariant,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                    )
                }
            }
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(recent.take(8), key = { "search-landing-${it.id}" }) { track ->
                    TeakTrackTile(
                        track = track,
                        isCurrent = false,
                        artworkBytes = artwork(track.id),
                        onClick = { onPlay(track, recent) },
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            recent.take(3).forEach { track ->
                TeakTrackRow(
                    track = track,
                    isCurrent = false,
                    artworkBytes = artwork(track.id),
                    onPlay = { onPlay(track, recent) },
                    onFavorite = { onFavorite(track) },
                )
            }
        }
    }
}

@Composable
private fun SearchKeywordCell(
    word: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTeakColors.current
    Row(
        modifier = modifier
            .clip(TeakContinuousCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = word,
            color = colors.onBackground,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        MfIcon(
            MfIconKind.SEARCH,
            null,
            tint = colors.onBackgroundVariant,
            size = 14.dp,
            modifier = Modifier.padding(start = 4.dp, end = 2.dp),
        )
    }
}

@Composable
fun LibraryScreen(
    snapshot: LibrarySnapshot,
    player: PlayerUiState,
    artwork: (String) -> ByteArray?,
    loading: Boolean,
    error: String?,
    onImport: () -> Unit,
    onPlay: (Track, List<Track>) -> Unit,
    onFavorite: (Track) -> Unit,
    onMore: (Track) -> Unit,
    onCancel: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    initialTab: Int = 0,
    modifier: Modifier = Modifier,
    recentArtwork: @Composable (Track) -> ImageBitmap? = { null },
) {
    val colors = LocalTeakColors.current
    val pageState = rememberTeakPageScrollState()
    val listState = rememberLazyListState()
    TrackTeakPageScroll(listState, pageState)
    var tab by remember { mutableIntStateOf(initialTab.coerceIn(0, 3)) }
    var sort by remember { mutableStateOf(LibrarySort.TITLE) }
    val tabs = listOf("歌曲", "专辑", "艺术家", "最近")
    val sorted by produceState(emptyList<Track>(), snapshot.tracks, sort) {
        value = withContext(Dispatchers.Default) { sortedTracks(snapshot.tracks, sort) }
    }
    val albums = remember(snapshot.tracks) {
        snapshot.tracks.groupBy { it.album.ifBlank { "未知专辑" } }.entries.toList()
    }
    val artists = remember(snapshot.tracks) {
        snapshot.tracks.groupBy { it.artist.ifBlank { "未知艺术家" } }.entries.toList()
    }
    val recent = snapshot.recentTrackIds.mapNotNull { snapshot.track(it) }

    TeakPageScaffold(
        title = if (tab == 3) "最近播放" else "本地音乐",
        subtitle = if (tab == 3) "${recent.size} 首 · 各平台播放记录" else "${snapshot.tracks.size} 首歌曲 · ${formatDuration(snapshot.tracks.sumOf { it.durationMs })}",
        pageState = pageState,
        modifier = modifier,
        onBack = onBack,
        actions = {
            TeakTopGlassButton(
                onClick = onImport,
                contentDescription = "导入本地音乐",
                icon = MfIconKind.PLUS,
            )
        },
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = teakPageContentTopPadding(true),
                bottom = 148.dp,
            ),
        ) {
            item {
                TeakPagerTabs(
                    options = tabs,
                    selected = tab,
                    onSelect = { tab = it },
                )
            }
            if (loading) {
                item {
                    Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("正在扫描本地音乐…", color = colors.onBackgroundVariant, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        if (onCancel != null) {
                            TeakButton("取消扫描", onCancel, style = TeakButtonStyle.Tonal)
                        }
                    }
                }
            }
            if (error != null) {
                item {
                    Text(error, color = colors.error, fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp))
                }
            }
            when (tab) {
                0 -> {
                    item {
                        TeakChipRow(
                            options = listOf("标题", "艺术家", "专辑", "时长"),
                            selected = sort.ordinal,
                            onSelect = { index -> sort = LibrarySort.entries[index] },
                            modifier = Modifier.padding(vertical = 10.dp),
                        )
                    }
                    if (sorted.isEmpty() && !loading) {
                        item {
                            TeakEmptyState(
                                "本地音乐库为空",
                                "导入你拥有合法访问权的 WAV、MP3、FLAC 等本地音频。应用只读取你主动选择的文件。",
                                actionLabel = "选择音乐文件",
                                onAction = onImport,
                            )
                        }
                    } else {
                        items(sorted, key = { it.id }) { track ->
                            TeakTrackRow(
                                track = track,
                                isCurrent = player.currentTrack?.id == track.id,
                                artworkBytes = artwork(track.id),
                                onPlay = { onPlay(track, sorted) },
                                onFavorite = { onFavorite(track) },
                                onMore = { onMore(track) },
                            )
                        }
                    }
                }
                1 -> {
                    if (albums.isEmpty()) {
                        item { TeakEmptyState("没有专辑", "导入音乐后，这里会按专辑分组。") }
                    } else {
                        albums.chunked(2).forEach { row ->
                            item(key = "album-row-${row.first().key}") {
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    row.forEach { entry ->
                                        val first = entry.value.first()
                                        TeakAlbumCard(
                                            album = entry.key,
                                            artist = first.artist,
                                            track = first,
                                            artworkBytes = artwork(first.id),
                                            onClick = { onPlay(first, entry.value) },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    if (row.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
                2 -> {
                    if (artists.isEmpty()) {
                        item { TeakEmptyState("没有艺术家", "导入音乐后，这里会按艺术家分组。") }
                    } else {
                        items(artists, key = { "artist-${it.key}" }) { entry ->
                            val first = entry.value.first()
                            Row(
                                Modifier.fillMaxWidth().clickable { onPlay(first, entry.value) }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(Brush.linearGradient(AlbumArtworkPalette.forId(entry.key))),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(entry.key.take(1), color = androidx.compose.ui.graphics.Color.White, fontSize = 18.sp)
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(entry.key, color = colors.onBackground, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                    Text("${entry.value.size} 首歌曲", color = colors.onBackgroundVariant, fontSize = 11.5.sp)
                                }
                                MfIcon(MfIconKind.PLAY, "播放 ${entry.key}", tint = colors.onBackgroundVariant, size = 18.dp)
                            }
                        }
                    }
                }
                else -> {
                    if (recent.isEmpty()) {
                        item { TeakEmptyState("还没有最近播放", "开始播放后，最近听过的歌曲会出现在这里。") }
                    } else {
                        items(recent, key = { "lr-${it.id}" }) { track ->
                            TeakTrackRow(
                                track = track,
                                sourceLabel = track.sourceLabel,
                                artworkBitmap = recentArtwork(track),
                                isCurrent = player.currentTrack?.id == track.id,
                                artworkBytes = artwork(track.id),
                                onPlay = { onPlay(track, recent) },
                                onFavorite = { onFavorite(track) },
                                onMore = { onMore(track) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FavoritesScreen(
    snapshot: LibrarySnapshot,
    player: PlayerUiState,
    artwork: (String) -> ByteArray?,
    onPlay: (Track, List<Track>) -> Unit,
    onFavorite: (Track) -> Unit,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val pageState = rememberTeakPageScrollState()
    val listState = rememberLazyListState()
    TrackTeakPageScroll(listState, pageState)
    val favorites = snapshot.favorites()
    TeakPageScaffold(
        title = "我的收藏",
        subtitle = "${favorites.size} 首歌曲",
        pageState = pageState,
        modifier = modifier,
        onBack = onBack,
        actions = {
            if (favorites.isNotEmpty()) {
                TeakTopGlassButton(
                    onClick = { onPlay(favorites.first(), favorites) },
                    contentDescription = "播放全部",
                    icon = MfIconKind.PLAY,
                )
            }
        },
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = teakPageContentTopPadding(true),
                bottom = 148.dp,
            ),
        ) {
            if (favorites.isEmpty()) {
                item {
                    TeakEmptyState("还没有收藏", "在本地音乐中点击心形按钮，歌曲会出现在这里。")
                }
            } else {
                items(favorites, key = { it.id }) { track ->
                    TeakTrackRow(
                        track = track,
                        isCurrent = player.currentTrack?.id == track.id,
                        artworkBytes = artwork(track.id),
                        onPlay = { onPlay(track, favorites) },
                        onFavorite = { onFavorite(track) },
                    )
                }
            }
        }
    }
}

@Composable
fun PlaylistsScreen(
    snapshot: LibrarySnapshot,
    onCreate: (String) -> Unit,
    onDelete: (Playlist) -> Unit,
    onOpen: (Playlist) -> Unit,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val pageState = rememberTeakPageScrollState()
    val listState = rememberLazyListState()
    TrackTeakPageScroll(listState, pageState)
    var showCreate by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }

    TeakPageScaffold(
        title = "歌单",
        subtitle = "${snapshot.playlists.size} 个歌单",
        pageState = pageState,
        modifier = modifier,
        onBack = onBack,
        actions = {
            TeakTopGlassButton(
                onClick = { showCreate = true },
                contentDescription = "新建歌单",
                icon = MfIconKind.PLUS,
            )
        },
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = teakPageContentTopPadding(true),
                bottom = 148.dp,
            ),
        ) {
            if (snapshot.playlists.isEmpty()) {
                item {
                    TeakEmptyState(
                        "还没有歌单",
                        "创建歌单，把本地音乐按自己的方式组织起来。",
                        actionLabel = "新建歌单",
                        onAction = { showCreate = true },
                    )
                }
            } else {
                snapshot.playlists.chunked(2).forEach { row ->
                    item(key = "pl-row-${row.first().id}") {
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            row.forEach { playlist ->
                                TeakPlaylistCard(
                                    playlist = playlist,
                                    trackCount = playlist.trackIds.size,
                                    onClick = { onOpen(playlist) },
                                    onDelete = { onDelete(playlist) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
    TeakDialog(
        visible = showCreate,
        onDismiss = { showCreate = false; name = "" },
        title = "新建歌单",
        confirmLabel = "创建",
        confirmEnabled = name.isNotBlank(),
        onConfirm = {
            onCreate(name)
            showCreate = false
            name = ""
        },
    ) {
        TeakTextField(
            value = name,
            onValueChange = { name = it },
            placeholder = "歌单名称",
        )
    }
}

@Composable
fun PlaylistDetailScreen(
    playlist: Playlist,
    snapshot: LibrarySnapshot,
    player: PlayerUiState,
    artwork: (String) -> ByteArray?,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onFavorite: (Track) -> Unit,
    onRemove: (Track) -> Unit,
    onMove: (Int, Int) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalTeakColors.current
    val pageState = rememberTeakPageScrollState()
    val listState = rememberLazyListState()
    TrackTeakPageScroll(listState, pageState)
    val tracks = playlist.trackIds.mapNotNull(snapshot::track)
    val cover = tracks.firstOrNull()
    val totalMs = tracks.sumOf { it.durationMs }
    TeakPageScaffold(
        title = playlist.name,
        subtitle = "${tracks.size} 首歌曲 · ${formatDuration(totalMs)}",
        pageState = pageState,
        modifier = modifier,
        onBack = onBack,
        actions = {
            TeakTopGlassButton(
                onClick = onPlayAll,
                contentDescription = "播放全部",
                icon = MfIconKind.PLAY,
                enabled = tracks.isNotEmpty(),
            )
        },
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = teakPageContentTopPadding(true),
                bottom = 148.dp,
            ),
        ) {
            item {
                Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (cover != null) {
                        AlbumArtwork(
                            trackId = cover.id,
                            title = playlist.name,
                            artworkBytes = artwork(cover.id),
                            size = 116.dp,
                            cornerRadius = 22.dp,
                        )
                    } else {
                        Box(
                            Modifier
                                .size(116.dp)
                                .clip(TeakContinuousCornerShape(22.dp))
                                .background(Brush.linearGradient(AlbumArtworkPalette.forId(playlist.id))),
                            contentAlignment = Alignment.Center,
                        ) {
                            MfIcon(MfIconKind.MUSIC, null, tint = androidx.compose.ui.graphics.Color.White, size = 34.dp)
                        }
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "由你创建",
                            color = colors.onBackgroundVariant,
                            fontSize = 11.5.sp,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "${tracks.size} 首歌曲",
                            color = colors.onBackground,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            formatDuration(totalMs),
                            color = colors.onBackgroundVariant,
                            fontSize = 12.sp,
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TeakButton("播放全部", onPlayAll, enabled = tracks.isNotEmpty())
                            TeakButton(
                                "随机播放",
                                {
                                    if (tracks.isNotEmpty()) {
                                        onPlayTrack(tracks.random(), tracks)
                                    }
                                },
                                style = TeakButtonStyle.Tonal,
                                enabled = tracks.isNotEmpty(),
                            )
                        }
                    }
                }
            }
            item {
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TeakIconPillButton(
                        MfIconKind.HEART,
                        "收藏歌单",
                        onClick = { cover?.let(onFavorite) },
                        tint = colors.onBackgroundVariant,
                        glass = true,
                    )
                    TeakIconPillButton(
                        MfIconKind.SHARE,
                        "分享歌单",
                        onClick = { },
                        tint = colors.onBackgroundVariant,
                        glass = true,
                    )
                    Spacer(Modifier.weight(1f))
                    TeakIconPillButton(
                        MfIconKind.CLOSE,
                        "删除歌单",
                        onClick = onDelete,
                        tint = colors.error,
                        glass = true,
                    )
                }
            }
            if (tracks.isEmpty()) {
                item { TeakEmptyState("歌单为空", "在本地音乐中通过更多操作把歌曲加入歌单。") }
            } else {
                itemsIndexed(tracks, key = { _, track -> track.id }) { index, track ->
                    Column {
                        TeakTrackRow(
                            track = track,
                            isCurrent = player.currentTrack?.id == track.id,
                            artworkBytes = artwork(track.id),
                            onPlay = { onPlayTrack(track, tracks) },
                            onFavorite = { onFavorite(track) },
                            showDivider = false,
                        )
                        Row(
                            Modifier.fillMaxWidth().padding(start = 60.dp, bottom = 4.dp),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (index > 0) {
                                TeakIconPillButton(MfIconKind.CHEVRON_UP, "上移", { onMove(index, index - 1) }, tint = colors.onBackgroundVariant, size = 30.dp, iconSize = 16.dp)
                            }
                            if (index < tracks.lastIndex) {
                                TeakIconPillButton(MfIconKind.CHEVRON_DOWN, "下移", { onMove(index, index + 1) }, tint = colors.onBackgroundVariant, size = 30.dp, iconSize = 16.dp)
                            }
                            TeakIconPillButton(MfIconKind.CLOSE, "从歌单移除", { onRemove(track) }, tint = colors.onBackgroundVariant, size = 30.dp, iconSize = 16.dp)
                        }
                        Box(Modifier.fillMaxWidth().padding(start = 60.dp).height(0.5.dp).background(colors.dividerLine))
                    }
                }
            }
        }
    }
}

@Composable
fun FullPlayerScreen(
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
    onOpenDevices: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    artworkBitmap: ImageBitmap? = null,
    onOpenComments: (() -> Unit)? = null,
    lyricStyle: com.musicfusion.ui.teak.Md3LyricStyle =
        com.musicfusion.ui.teak.Md3LyricStyle.Default,
    onLyricStyleChange: ((com.musicfusion.ui.teak.Md3LyricStyle) -> Unit)? = null,
    onLyricSeek: ((Long) -> Boolean)? = null,
    artworkForTrack: (com.musicfusion.ui.model.Track) -> ByteArray? = { null },
) {
    var showLyrics by remember { mutableStateOf(false) }
    com.musicfusion.ui.teak.TeakBackHandler(showLyrics) { showLyrics = false }
    com.musicfusion.ui.teak.TeakSecondaryNavigationHost(
        destination = true.takeIf { showLyrics },
        detail = { TeakLyricsScreen(
            state = state,
            lyrics = lyrics,
            artworkBytes = artworkBytes,
            onBack = { showLyrics = false },
            onSeek = onSeek,
            modifier = modifier,
            artworkBitmap = artworkBitmap,
            lyricStyle = lyricStyle,
            onLyricStyleChange = onLyricStyleChange,
            onLyricSeek = onLyricSeek,
        )
        },
        base = {
        TeakNowPlayingScreen(
            state = state,
            lyrics = lyrics,
            artworkBytes = artworkBytes,
            onBack = onBack,
            onPlayPause = onPlayPause,
            onPrevious = onPrevious,
            onNext = onNext,
            onSeek = onSeek,
            onVolume = onVolume,
            onToggleMute = onToggleMute,
            onRepeat = onRepeat,
            onShuffle = onShuffle,
            onFavorite = onFavorite,
            onOpenQueue = onOpenQueue,
            onOpenLyrics = { showLyrics = true },
            onOpenDevices = onOpenDevices,
            modifier = modifier,
            artworkBitmap = artworkBitmap,
            onOpenComments = onOpenComments,
            artworkForTrack = artworkForTrack,
        )
        },
    )
}
