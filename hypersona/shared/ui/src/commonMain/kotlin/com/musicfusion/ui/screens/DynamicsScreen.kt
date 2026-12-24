package com.musicfusion.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musicfusion.ui.components.AlbumArtwork
import com.musicfusion.ui.components.MfIcon
import com.musicfusion.ui.components.MfIconKind
import com.musicfusion.ui.design.AlbumArtworkPalette
import com.musicfusion.ui.model.LibrarySnapshot
import com.musicfusion.ui.model.PlayerUiState
import com.musicfusion.ui.model.Track
import com.musicfusion.ui.teak.LocalTeakColors
import com.musicfusion.ui.teak.TeakBackdropHandle
import com.musicfusion.ui.teak.TeakBackdropSourceHost
import com.musicfusion.ui.teak.TeakCard
import com.musicfusion.ui.teak.TeakContinuousCornerShape
import com.musicfusion.ui.teak.TeakEmptyState
import com.musicfusion.ui.teak.TeakIconPillButton
import com.musicfusion.ui.teak.TeakPagerTabs
import com.musicfusion.ui.teak.TeakProgressiveTopBarBackground

@Composable
fun DynamicsScreen(
    snapshot: LibrarySnapshot,
    player: PlayerUiState,
    artwork: (String) -> ByteArray?,
    onSearch: () -> Unit,
    onAccount: () -> Unit,
    onPlay: (Track, List<Track>) -> Unit,
    onFavorite: (Track) -> Unit,
    onOpenPlayer: () -> Unit,
    backdrop: TeakBackdropHandle? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTeakColors.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val feedTracks = when (tab) {
        1 -> snapshot.recentlyAdded().ifEmpty { snapshot.tracks }
        else -> snapshot.recentlyAdded()
            .ifEmpty { snapshot.recentTrackIds.mapNotNull(snapshot::track) }
            .ifEmpty { snapshot.tracks }
    }
    val queue = feedTracks.ifEmpty { snapshot.tracks }
    val statusTop = androidx.compose.foundation.layout.WindowInsets.statusBars
        .asPaddingValues().calculateTopPadding()

    BoxWithConstraints(modifier.fillMaxSize().background(colors.background)) {
            val listState = rememberLazyListState()
            val density = LocalDensity.current
            val thresholdPx = with(density) { 72.dp.toPx() }.coerceAtLeast(1f)
            val targetMaterial = if (listState.firstVisibleItemIndex > 0) {
                1f
            } else {
                (listState.firstVisibleItemScrollOffset / thresholdPx).coerceIn(0f, 1f)
            }
            val materialProgress by animateFloatAsState(
                targetValue = targetMaterial,
                animationSpec = tween(280, easing = FastOutSlowInEasing),
                label = "dynamic_top_bar_progressive_material",
            )

            TeakBackdropSourceHost(
                backdrop = backdrop,
                modifier = Modifier.fillMaxSize(),
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.background),
                    state = listState,
                    contentPadding = PaddingValues(
                        start = 12.dp,
                        end = 12.dp,
                        top = statusTop + 72.dp,
                        bottom = 120.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
            item(key = "avatar-card") {
                DynamicsAvatarCard(
                    snapshot = snapshot,
                    accountName = "我",
                    onAccount = onAccount,
                    onSelect = { tab = 0 },
                )
            }
            if (feedTracks.isEmpty()) {
                item(key = "dynamic-empty") {
                    TeakEmptyState(
                        title = "动态还是空的",
                        description = "导入音乐后，新加入的歌曲会以动态卡片显示。",
                    )
                }
            } else {
                items(feedTracks, key = { "dynamic-${it.id}" }) { track ->
                    DynamicTrackCard(
                        track = track,
                        artworkBytes = artwork(track.id),
                        isPlaying = player.currentTrack?.id == track.id && player.isPlaying,
                        onPlay = {
                            onPlay(track, queue)
                            onOpenPlayer()
                        },
                        onFavorite = { onFavorite(track) },
                    )
                }
            }
                }
            }

            DynamicsTopBar(
                tab = tab,
                onTab = { tab = it },
                materialProgress = materialProgress,
            )
    }
}

@Composable
private fun DynamicsTopBar(
    tab: Int,
    onTab: (Int) -> Unit,
    materialProgress: Float,
) {
    val colors = LocalTeakColors.current
    val statusTop = androidx.compose.foundation.layout.WindowInsets.statusBars
        .asPaddingValues().calculateTopPadding()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(statusTop + 64.dp + 48.dp),
    ) {
        TeakProgressiveTopBarBackground(
            progress = materialProgress,
            modifier = Modifier
                .fillMaxWidth()
                .height(statusTop + 64.dp + 48.dp),
            colors = colors,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(64.dp)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            TeakPagerTabs(
                options = listOf("全部", "歌曲", "歌单"),
                selected = tab,
                onSelect = onTab,
                itemWidth = 68.dp,
            )
        }
    }
}

@Composable
private fun DynamicsAvatarCard(
    snapshot: LibrarySnapshot,
    accountName: String,
    onAccount: () -> Unit,
    onSelect: () -> Unit,
) {
    val authors = snapshot.recentlyAdded().ifEmpty { snapshot.tracks }.take(8)
    TeakCard(Modifier.fillMaxWidth()) {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "all-dynamics") {
                DynamicsAvatar(
                    label = "全部动态",
                    initial = "⌂",
                    selected = true,
                    onClick = onSelect,
                )
            }
            item(key = "my-dynamics") {
                DynamicsAvatar(
                    label = accountName,
                    initial = "H",
                    onClick = onAccount,
                )
            }
            items(authors, key = { "author-${it.id}" }) { track ->
                DynamicsAvatar(
                    label = track.artist.ifBlank { "本地音乐" },
                    initial = track.artist.take(1).ifBlank { "M" },
                    colors = AlbumArtworkPalette.forId(track.id),
                    onClick = onSelect,
                )
            }
        }
    }
}

@Composable
private fun DynamicsAvatar(
    label: String,
    initial: String,
    selected: Boolean = false,
    colors: List<Color> = listOf(
        LocalTeakColors.current.primary,
        LocalTeakColors.current.primary.copy(alpha = 0.58f),
    ),
    onClick: () -> Unit,
) {
    val teak = LocalTeakColors.current
    Column(
        modifier = Modifier
            .width(62.dp)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(CircleShape)
                .background(if (selected) teak.primaryContainer else teak.surfaceContainerHigh)
                .padding(if (selected) 3.dp else 2.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(Brush.linearGradient(colors)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = initial,
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            color = teak.onBackground,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DynamicTrackCard(
    track: Track,
    artworkBytes: ByteArray?,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onFavorite: () -> Unit,
) {
    val colors = LocalTeakColors.current
    TeakCard(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(colors.primary),
                contentAlignment = Alignment.Center,
            ) {
                Text("H", color = colors.onPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "HyperSona",
                    color = colors.onBackground,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    "本地音乐 · 刚刚",
                    color = colors.onBackgroundVariant,
                    fontSize = 11.sp,
                )
            }
            TeakIconPillButton(
                icon = MfIconKind.MORE,
                contentDescription = "更多",
                onClick = {},
                tint = colors.onBackgroundVariant,
                size = 30.dp,
                iconSize = 16.dp,
            )
        }
        Text(
            text = "分享了一首歌：${track.title}",
            color = colors.onBackground,
            fontSize = 15.5.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 4.dp),
        )
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clickable(onClick = onPlay),
            contentAlignment = Alignment.Center,
        ) {
            AlbumArtwork(
                trackId = track.id,
                title = track.title,
                artworkBytes = artworkBytes,
                size = maxWidth,
                cornerRadius = 0.dp,
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.44f)),
                        ),
                    ),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.42f)),
                contentAlignment = Alignment.Center,
            ) {
                MfIcon(
                    if (isPlaying) MfIconKind.PAUSE else MfIconKind.PLAY,
                    "播放 ${track.title}",
                    tint = Color.White,
                    size = 27.dp,
                )
            }
            Text(
                text = track.artist,
                color = Color.White,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp),
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            DynamicAction(
                icon = if (track.isFavorite) MfIconKind.HEART_FILLED else MfIconKind.HEART,
                label = if (track.isFavorite) "已收藏" else "收藏",
                tint = if (track.isFavorite) colors.primary else colors.onBackgroundVariant,
                onClick = onFavorite,
            )
            DynamicAction(MfIconKind.LYRICS, "歌词", colors.onBackgroundVariant, {})
            DynamicAction(MfIconKind.SHARE, "分享", colors.onBackgroundVariant, {})
            DynamicAction(MfIconKind.MORE, "更多", colors.onBackgroundVariant, {})
        }
    }
}

@Composable
private fun DynamicAction(
    icon: MfIconKind,
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(TeakContinuousCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MfIcon(icon, label, tint = tint, size = 18.dp)
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            color = tint,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
