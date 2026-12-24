package com.musicfusion.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musicfusion.ui.components.AlbumArtwork
import com.musicfusion.ui.components.MfIcon
import com.musicfusion.ui.components.MfIconKind
import com.musicfusion.ui.design.AlbumArtworkPalette
import com.musicfusion.ui.model.AppSection
import com.musicfusion.ui.model.LibrarySnapshot
import com.musicfusion.ui.model.PlayerUiState
import com.musicfusion.ui.model.Track
import com.musicfusion.ui.teak.LocalTeakColors
import com.musicfusion.ui.teak.TeakActionRow
import com.musicfusion.ui.teak.TeakBackdropHandle
import com.musicfusion.ui.teak.TeakBackdropSourceHost
import com.musicfusion.ui.teak.TeakButton
import com.musicfusion.ui.teak.TeakButtonStyle
import com.musicfusion.ui.teak.TeakCard
import com.musicfusion.ui.teak.TeakContinuousCornerShape
import com.musicfusion.ui.teak.TeakEmptyState
import com.musicfusion.ui.teak.TeakHyperOsBlueBright
import com.musicfusion.ui.teak.TeakHyperOsBlueDeep
import com.musicfusion.ui.teak.HyperBackgroundGlow
import com.musicfusion.ui.teak.TeakIconPillButton
import com.musicfusion.ui.teak.TeakSectionHeader
import com.musicfusion.ui.teak.TeakSwitch

data class MineOnlineLink(
    val title: String,
    val subtitle: String,
    val icon: MfIconKind,
    val onClick: () -> Unit,
)

data class MineAccountEntry(
    val key: String,
    val providerName: String,
    val glyph: String,
    val summary: String,
    val connected: Boolean,
    val selected: Boolean,
    val avatar: ImageBitmap? = null,
    val accent: Color,
    val onManage: () -> Unit,
)

@Composable
fun MineScreen(
    snapshot: LibrarySnapshot,
    player: PlayerUiState,
    artwork: (String) -> ByteArray?,
    accounts: List<MineAccountEntry>,
    onDevices: () -> Unit,
    onNavigate: (AppSection) -> Unit,
    onPlay: (Track, List<Track>) -> Unit,
    onOpenPlayer: () -> Unit,
    onOpenRustSearch: (() -> Unit)? = null,
    onlineSectionTitle: String? = null,
    onlineLinks: List<MineOnlineLink> = emptyList(),
    tiltBackMotionEnabled: Boolean = true,
    onTiltBackMotionEnabledChange: (Boolean) -> Unit = {},
    backdrop: TeakBackdropHandle? = null,
    versionName: String = "",
    onOpenRecent: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    recentArtwork: @Composable (Track) -> ImageBitmap? = { null },
) {
    val colors = LocalTeakColors.current
    val recent = snapshot.recentTrackIds.mapNotNull(snapshot::track)

    val listState = rememberLazyGridState()
    BoxWithConstraints(modifier.fillMaxSize()) {
        val availableWidth = maxWidth
        val wideLayout = availableWidth >= 840.dp
        val pageInset = if (wideLayout) 24.dp else 16.dp
        val heroHeight = (maxHeight * 0.53f).coerceIn(320.dp, 520.dp)
        HyperBackgroundGlow(
            modifier = Modifier.fillMaxSize().testTag("hyper-background-glow"),
            darkTheme = colors.isDark,
            animated = false,
        )
        TeakBackdropSourceHost(
            backdrop = backdrop,
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(if (wideLayout) 2 else 1),
                state = listState,
                modifier = Modifier
                    .widthIn(max = if (wideLayout) 1200.dp else availableWidth)
                    .fillMaxSize()
                    .testTag("mine-list"),
                contentPadding = PaddingValues(
                    start = pageInset,
                    end = pageInset,
                    top = 0.dp,
                    bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 126.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(if (wideLayout) 20.dp else 14.dp),
                verticalArrangement = Arrangement.spacedBy(if (wideLayout) 20.dp else 14.dp),
            ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().height(heroHeight).statusBarsPadding(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("HyperSona", fontSize = 46.sp, fontWeight = FontWeight.Medium,
                            color = colors.onBackground, modifier = Modifier.testTag("mine-brand"))
                        Spacer(Modifier.height(16.dp))
                        Text(versionName, color = colors.onBackgroundVariant, fontSize = 16.sp,
                            modifier = Modifier.testTag("mine-version"))
                    }
                    MineAccountsHero(accounts = accounts)
                }
            }
            if (onlineLinks.isNotEmpty()) {
                item {
                    Column {
                        Text(
                            text = onlineSectionTitle ?: "在线音乐",
                            color = colors.onBackgroundVariant,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(start = 7.dp, bottom = 8.dp),
                        )
                        TeakCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth()) {
                                onlineLinks.forEachIndexed { index, link ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(onClick = link.onClick)
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(TeakContinuousCornerShape(13.dp))
                                                .background(colors.surfaceContainerHigh),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            MfIcon(
                                                kind = link.icon,
                                                contentDescription = null,
                                                tint = colors.primary,
                                                size = 20.dp,
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                text = link.title,
                                                color = colors.onBackground,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = link.subtitle,
                                                color = colors.onBackgroundVariant,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        MfIcon(
                                            MfIconKind.NEXT,
                                            contentDescription = null,
                                            tint = colors.onBackgroundVariant,
                                            size = 18.dp,
                                        )
                                    }
                                    if (index < onlineLinks.lastIndex) {
                                        Box(
                                            Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp)
                                                .height(0.5.dp)
                                                .background(colors.dividerLine),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item {
                Column {
                    MinePreviewCard(
                        title = "最近播放",
                        action = "查看全部",
                        onAction = onOpenRecent ?: { onNavigate(AppSection.LIBRARY) },
                    ) {
                        if (recent.isEmpty()) {
                            MinePreviewEmpty("还没有播放记录")
                        } else {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(recent.take(8), key = { "mine-recent-${it.id}" }) { track ->
                                    MineMediaPreview(
                                        title = track.title,
                                        subtitle = track.artist,
                                        source = track.sourceLabel,
                                        artworkBytes = artwork(track.id),
                                        artworkBitmap = recentArtwork(track),
                                        trackId = track.id,
                                        onClick = {
                                            onPlay(track, recent)
                                            onOpenPlayer()
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Column {
                    Text(
                        text = "交互",
                        color = colors.onBackgroundVariant,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(start = 7.dp, bottom = 8.dp),
                    )
                    TeakCard(Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "倾斜返回动画",
                                    color = colors.onBackground,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = "关闭后改用左右滑动切换页面",
                                    color = colors.onBackgroundVariant,
                                    fontSize = 11.sp,
                                )
                            }
                            TeakSwitch(
                                checked = tiltBackMotionEnabled,
                                onCheckedChange = onTiltBackMotionEnabledChange,
                                modifier = Modifier.testTag("mine-tilt-back-motion-switch"),
                            )
                        }
                    }
                }
            }

            }
            }
            }
        com.musicfusion.ui.teak.TeakProgressiveTopBarBackground(
            progress = if (listState.firstVisibleItemIndex > 0) 1f else
                with(androidx.compose.ui.platform.LocalDensity.current) {
                    ((listState.firstVisibleItemScrollOffset - (heroHeight - 90.dp).toPx()) / 32.dp.toPx()).coerceIn(0f, 1f)
                },
            modifier = Modifier.fillMaxWidth().height(
                WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 64.dp),
        )
    }
}

@Composable
private fun MineAccountsHero(accounts: List<MineAccountEntry>) {
    val colors = LocalTeakColors.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth()) {
            TeakCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 14.dp),
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "账号管理",
                            color = colors.onBackground,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "${accounts.count { it.connected }}/${accounts.size} 已登录",
                            color = colors.onBackgroundVariant,
                            fontSize = 11.5.sp,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    accounts.forEachIndexed { index, account ->
                        MineAccountRow(account = account)
                        if (index < accounts.lastIndex) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(start = 64.dp)
                                    .height(0.5.dp)
                                    .background(colors.dividerLine),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MineAccountRow(account: MineAccountEntry) {
    val colors = LocalTeakColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(TeakContinuousCornerShape(16.dp))
            .testTag("mine-account-${account.key}")
            .clickable(onClick = account.onManage)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .border(2.dp, colors.surfaceContainer, CircleShape)
                .padding(2.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(account.accent, account.accent.copy(alpha = 0.62f)),
                    ),
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (account.avatar != null) {
                Image(
                    bitmap = account.avatar,
                    contentDescription = "${account.providerName}账号头像",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = account.glyph,
                    color = Color.White,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = account.providerName,
                    color = colors.onBackground,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (account.selected) {
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = "当前模式",
                        color = colors.primary,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(TeakContinuousCornerShape(7.dp))
                            .background(colors.primary.copy(alpha = 0.13f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = account.summary,
                color = if (account.connected) colors.success else colors.onBackgroundVariant,
                fontSize = 11.5.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        TeakButton(
            text = if (account.connected) "管理" else "登录",
            onClick = account.onManage,
            style = if (account.connected) TeakButtonStyle.Tonal else TeakButtonStyle.Primary,
        )
    }
}

@Composable
private fun MineQuickActions(
    onLibrary: () -> Unit,
    onPlaylists: () -> Unit,
    onDevices: () -> Unit,
) {
    val colors = LocalTeakColors.current
    TeakCard(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            QuickMineAction("本地音乐", MfIconKind.LIBRARY, onLibrary)
            QuickMineAction("我的歌单", MfIconKind.PLAYLIST, onPlaylists)
            QuickMineAction("设备与同步", MfIconKind.GRID, onDevices)
        }
    }
}

@Composable
private fun QuickMineAction(label: String, icon: MfIconKind, onClick: () -> Unit) {
    val colors = LocalTeakColors.current
    Column(
        modifier = Modifier
            .clip(TeakContinuousCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(colors.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            MfIcon(icon, label, tint = colors.primary, size = 21.dp)
        }
        Spacer(Modifier.height(6.dp))
        Text(label, color = colors.onBackground, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun MinePreviewCard(
    title: String,
    action: String,
    onAction: () -> Unit,
    content: @Composable () -> Unit,
) {
    val colors = LocalTeakColors.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(TeakContinuousCornerShape(22.dp))
            .background(colors.surfaceContainer)
            .padding(15.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                color = colors.onBackground,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
            Row(
                modifier = Modifier
                    .clip(TeakContinuousCornerShape(14.dp))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 7.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(action, color = colors.onBackgroundVariant, fontSize = 11.5.sp)
                MfIcon(
                    MfIconKind.CHEVRON_RIGHT,
                    null,
                    tint = colors.onBackgroundVariant,
                    size = 12.dp,
                    modifier = Modifier.padding(start = 2.dp),
                )
            }
        }
        content()
    }
}

@Composable
private fun MinePreviewEmpty(text: String) {
    Text(
        text = text,
        color = LocalTeakColors.current.onBackgroundVariant,
        fontSize = 12.5.sp,
        modifier = Modifier.padding(vertical = 14.dp),
    )
}

@Composable
private fun MineMediaPreview(
    title: String,
    subtitle: String,
    source: String,
    artworkBytes: ByteArray?,
    trackId: String,
    onClick: () -> Unit,
    artworkBitmap: ImageBitmap? = null,
) {
    val colors = LocalTeakColors.current
    Column(
        modifier = Modifier.width(154.dp).clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(TeakContinuousCornerShape(14.dp)),
        ) {
            AlbumArtwork(
                trackId = trackId,
                title = title,
                artworkBytes = artworkBytes,
                artworkBitmap = artworkBitmap,
                size = 154.dp,
                cornerRadius = 14.dp,
            )
        }
        Spacer(Modifier.height(7.dp))
        Text(
            title,
            color = colors.onBackground,
            fontSize = 12.5.sp,
            lineHeight = 17.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            subtitle,
            color = colors.onBackgroundVariant,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(3.dp))
        Text("来自$source", color = colors.onBackgroundVariant, fontSize = 10.sp,
            modifier = Modifier.testTag("recent-source-$trackId"))
    }
}
