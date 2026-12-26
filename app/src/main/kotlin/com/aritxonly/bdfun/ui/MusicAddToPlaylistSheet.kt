package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aritxonly.bdfun.account.AddTrackToPlaylistResult
import com.aritxonly.bdfun.account.AggregatePlaylist
import com.aritxonly.bdfun.account.AggregatePlaylistStore
import com.aritxonly.bdfun.account.HyperSonaAuthBackend
import com.aritxonly.bdfun.account.HyperSonaProvider
import com.aritxonly.bdfun.account.HyperSonaTrack
import com.aritxonly.bdfun.account.PlatformPlaylistCategory
import com.aritxonly.bdfun.account.PlatformPlaylistSummary
import com.aritxonly.bdfun.account.PlatformPlaylistsResult
import com.aritxonly.bdfun.navigateToLogin
import com.aritxonly.teakui.chrome.TeakLoadingIndicator
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.material.TeakSlotButton
import com.aritxonly.teakui.modal.TeakActionSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.LocalContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Single-song entry point for home long-press and the expanded player "更多" action. */
@Composable
internal fun MusicAddToPlaylistSheet(
    visible: Boolean,
    provider: HyperSonaProvider?,
    track: HyperSonaTrack?,
    onDismiss: () -> Unit,
) {
    MusicAddToPlaylistSheet(
        visible = visible,
        provider = provider,
        tracks = track?.let(::listOf),
        onDismiss = onDismiss,
    )
}

/**
 * Shared native bottom sheet: pick one writable online playlist of the active platform and
 * add the selected remote track(s). Unsupported playlists (collected/third-party) are filtered
 * out so every listed option can actually be written.
 */
@Composable
internal fun MusicAddToPlaylistSheet(
    visible: Boolean,
    provider: HyperSonaProvider?,
    tracks: List<HyperSonaTrack>?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val backend = remember { runCatching { HyperSonaAuthBackend.get(context.applicationContext) }.getOrNull() }
    val scope = rememberCoroutineScope()
    val colors = MiuixTheme.colorScheme

    var lastProvider by remember { mutableStateOf<HyperSonaProvider?>(null) }
    var lastTracks by remember { mutableStateOf<List<HyperSonaTrack>?>(null) }
    LaunchedEffect(provider, tracks) {
        if (provider != null) lastProvider = provider
        if (!tracks.isNullOrEmpty()) lastTracks = tracks
    }
    val activeProvider = provider ?: lastProvider
    val activeTracks = tracks?.takeIf { it.isNotEmpty() } ?: lastTracks

    var result by remember(activeProvider) { mutableStateOf<PlatformPlaylistsResult?>(null) }
    var loading by remember(activeProvider) { mutableStateOf(false) }
    var refreshToken by remember(activeProvider) { mutableIntStateOf(0) }
    var addingId by remember { mutableStateOf<String?>(null) }
    val aggregateStore = remember { AggregatePlaylistStore(context.applicationContext) }
    var aggregatePlaylists by remember { mutableStateOf<List<AggregatePlaylist>>(emptyList()) }
    var aggregateAddingId by remember { mutableStateOf<String?>(null) }
    var aggregateRefresh by remember { mutableIntStateOf(0) }
    var showCreateAggregate by remember { mutableStateOf(false) }
    var aggregateDraft by remember { mutableStateOf("") }

    LaunchedEffect(visible, activeProvider, refreshToken) {
        if (!visible) return@LaunchedEffect
        val targetProvider = activeProvider ?: return@LaunchedEffect
        loading = true
        val loaded = withContext(Dispatchers.IO) {
            backend?.allPlaylists(targetProvider) ?: PlatformPlaylistsResult.Failed("账号服务暂时不可用")
        }
        result = loaded
        loading = false
    }
    LaunchedEffect(visible, aggregateRefresh) {
        if (!visible) {
            showCreateAggregate = false
            return@LaunchedEffect
        }
        aggregatePlaylists = withContext(Dispatchers.IO) { aggregateStore.playlists() }
    }
    LaunchedEffect(visible) {
        if (!visible) {
            addingId = null
            aggregateAddingId = null
            showCreateAggregate = false
            aggregateDraft = ""
        }
    }

    fun addToAggregate(playlist: AggregatePlaylist) {
        val targetProvider = activeProvider ?: return
        val targetTracks = activeTracks?.takeIf { it.isNotEmpty() } ?: return
        if (aggregateAddingId != null || addingId != null) return
        aggregateAddingId = playlist.id
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                aggregateStore.addTracks(playlist.id, targetProvider, targetTracks)
            }
            aggregateAddingId = null
            if (outcome != null) {
                val skipped = if (outcome.skipped > 0) "（跳过 ${outcome.skipped} 首已存在）" else ""
                context.showToast("已添加到聚合歌单「${playlist.name}」${outcome.added} 首$skipped")
                onDismiss()
            } else {
                context.showToast("聚合歌单不存在")
                aggregateRefresh++
            }
        }
    }

    fun createAggregateAndAdd() {
        val name = aggregateDraft.trim()
        val targetProvider = activeProvider ?: return
        val targetTracks = activeTracks?.takeIf { it.isNotEmpty() } ?: return
        if (name.isBlank() || aggregateAddingId != null) return
        aggregateAddingId = "new"
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                val created = aggregateStore.createPlaylist(name) ?: return@withContext null
                aggregateStore.addTracks(created.id, targetProvider, targetTracks)
            }
            aggregateAddingId = null
            if (outcome != null) {
                showCreateAggregate = false
                aggregateDraft = ""
                context.showToast("已新建聚合歌单「${outcome.playlist.name}」并添加 ${outcome.added} 首歌曲")
                onDismiss()
            } else {
                context.showToast("创建聚合歌单失败")
            }
        }
    }

    fun addTo(playlist: PlatformPlaylistSummary) {
        val targetProvider = activeProvider ?: return
        val targetTracks = activeTracks?.takeIf { it.isNotEmpty() } ?: return
        if (addingId != null) return
        addingId = playlist.id
        scope.launch {
            var successCount = 0
            var failure: AddTrackToPlaylistResult? = null
            for (track in targetTracks) {
                val outcome = withContext(Dispatchers.IO) {
                    backend?.addTrackToPlaylist(targetProvider, track, playlist)
                        ?: AddTrackToPlaylistResult.Failed("账号服务暂时不可用")
                }
                when (outcome) {
                    AddTrackToPlaylistResult.Success -> successCount++
                    else -> {
                        failure = outcome
                        break
                    }
                }
            }
            addingId = null
            val failed = failure
            if (failed == null) {
                context.showToast(
                    if (targetTracks.size > 1) "已收藏 $successCount 首歌曲到「${playlist.title}」"
                    else "已收藏到「${playlist.title}」",
                )
                onDismiss()
            } else {
                val message = when (failed) {
                    AddTrackToPlaylistResult.NotConnected -> "请先登录${providerLabel(targetProvider)}账号"
                    is AddTrackToPlaylistResult.Failed -> failed.message
                    AddTrackToPlaylistResult.Success -> ""
                }
                if (successCount > 0) {
                    context.showToast("已收藏 $successCount 首，其余失败：$message")
                    onDismiss()
                } else {
                    context.showToast(message)
                }
            }
        }
    }

    TeakActionSheet(
        visible = visible,
        onDismiss = { if (addingId == null) onDismiss() },
        title = "收藏到歌单",
        allowDismiss = addingId == null,
    ) {
        val trackList = activeTracks.orEmpty()
        val firstTrack = trackList.firstOrNull()
        if (firstTrack != null) {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.surfaceContainer)
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!firstTrack.coverUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = firstTrack.coverUrl,
                        contentDescription = null,
                        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(11.dp)),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Box(
                        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(11.dp))
                            .background(colors.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        AppGlyph(teakIcons.Play, tint = colors.onBackgroundVariant, size = 18.dp)
                    }
                }
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(
                        if (trackList.size > 1) "已选 ${trackList.size} 首歌曲"
                        else firstTrack.title.ifBlank { "未知歌曲" },
                        color = colors.onBackground,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (trackList.size > 1) "将选中歌曲加入歌单" else firstTrack.artist.ifBlank { "未知歌手" },
                        color = colors.onBackgroundVariant,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "本地聚合歌单",
                    color = colors.onBackground,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                if (activeProvider != null && trackList.isNotEmpty()) {
                    Text(
                        if (showCreateAggregate) "取消" else "新建",
                        color = colors.primary,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = aggregateAddingId == null) {
                                showCreateAggregate = !showCreateAggregate
                                aggregateDraft = ""
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            if (showCreateAggregate && activeProvider != null) {
                BasicTextField(
                    value = aggregateDraft,
                    onValueChange = { aggregateDraft = it.take(40) },
                    singleLine = true,
                    textStyle = TextStyle(color = colors.onSurface, fontSize = 15.sp),
                    cursorBrush = SolidColor(colors.primary),
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { inner ->
                        Box(
                            modifier = Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.surfaceContainerHigh)
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                        ) {
                            if (aggregateDraft.isEmpty()) {
                                Text("输入聚合歌单名称", color = colors.onBackgroundVariant, fontSize = 14.sp)
                            }
                            inner()
                        }
                    },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TeakSlotButton(
                        onClick = {
                            showCreateAggregate = false
                            aggregateDraft = ""
                        },
                        enabled = aggregateAddingId == null,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("取消", fontSize = 14.sp)
                    }
                    TeakSlotButton(
                        onClick = ::createAggregateAndAdd,
                        enabled = aggregateDraft.isNotBlank() && aggregateAddingId == null,
                        modifier = Modifier.weight(1f),
                    ) {
                        if (aggregateAddingId == "new") {
                            TeakLoadingIndicator(size = 16.dp, label = null)
                        } else {
                            AppGlyph(teakIcons.Ok, tint = LocalContentColor.current, size = 16.dp)
                            Spacer(Modifier.width(5.dp))
                            Text("创建并添加", fontSize = 14.sp, maxLines = 1)
                        }
                    }
                }
            }
            if (aggregatePlaylists.isEmpty()) {
                Text(
                    "还没有聚合歌单，可将不同平台的歌曲收藏到同一个本地歌单，或从本地页导入 JSON。",
                    color = colors.onBackgroundVariant,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
            } else {
                aggregatePlaylists.forEach { playlist ->
                    val adding = aggregateAddingId == playlist.id
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (adding) colors.primary.copy(alpha = 0.12f) else colors.surfaceContainer)
                            .clickable(
                                enabled = aggregateAddingId == null && addingId == null && activeProvider != null,
                            ) { addToAggregate(playlist) }
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp))
                                .background(colors.surfaceContainerHigh),
                            contentAlignment = Alignment.Center,
                        ) {
                            AppGlyph(teakIcons.Playlist, tint = colors.primary, size = 20.dp)
                        }
                        Column(Modifier.weight(1f).padding(start = 10.dp)) {
                            Text(
                                playlist.name,
                                color = colors.onBackground,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "${playlist.tracks.size} 首歌曲 · 本地聚合",
                                color = colors.onBackgroundVariant,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                        if (adding) {
                            TeakLoadingIndicator(size = 18.dp, label = null)
                        } else {
                            AppGlyph(teakIcons.Add, tint = colors.primary, size = 18.dp)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "在线歌单",
            color = colors.onBackground,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))

        when {
            activeProvider == null -> PlaylistSheetMessage("当前歌曲暂不支持收藏到在线歌单")
            trackList.isEmpty() -> PlaylistSheetMessage("暂无可收藏的歌曲")
            else -> {
                when (val loaded = result) {
                    null -> Box(
                        modifier = Modifier.fillMaxWidth().height(140.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        TeakLoadingIndicator(label = "正在读取在线歌单…")
                    }
                    PlatformPlaylistsResult.NotConnected -> Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        AppGlyph(teakIcons.Playlist, tint = colors.onBackgroundVariant, size = 38.dp)
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "请先登录${providerLabel(activeProvider)}后收藏到在线歌单",
                            color = colors.onBackgroundVariant,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(14.dp))
                        TeakSlotButton(
                            onClick = {
                                onDismiss()
                                navigateToLogin(context, activeProvider)
                            },
                        ) {
                            AppGlyph(teakIcons.ContactsCircle, tint = LocalContentColor.current, size = 18.dp)
                            Spacer(Modifier.width(6.dp))
                            Text("去登录", fontSize = 14.sp)
                        }
                    }
                    is PlatformPlaylistsResult.Failed -> Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        AppGlyph(teakIcons.Playlist, tint = colors.onBackgroundVariant, size = 38.dp)
                        Spacer(Modifier.height(10.dp))
                        Text(
                            loaded.message,
                            color = colors.onBackgroundVariant,
                            fontSize = 14.sp,
                            lineHeight = 21.sp,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(14.dp))
                        TeakSlotButton(onClick = { refreshToken++ }) {
                            AppGlyph(teakIcons.Refresh, tint = LocalContentColor.current, size = 18.dp)
                            Spacer(Modifier.width(6.dp))
                            Text("重新加载", fontSize = 14.sp)
                        }
                    }
                    is PlatformPlaylistsResult.Available -> {
                        val writablePlaylists = remember(loaded.playlists, activeProvider) {
                            loaded.playlists.filter { writablePlaylist(activeProvider, it) }
                        }
                        if (writablePlaylists.isEmpty()) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                AppGlyph(teakIcons.Playlist, tint = colors.onBackgroundVariant, size = 38.dp)
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    if (loaded.playlists.isEmpty()) "当前账号还没有在线歌单，请先在平台创建歌单。"
                                    else "当前账号没有可直接收藏歌曲的在线歌单（仅支持自建歌单或「我喜欢」）。",
                                    color = colors.onBackgroundVariant,
                                    fontSize = 14.sp,
                                    lineHeight = 21.sp,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(14.dp))
                                TeakSlotButton(onClick = { refreshToken++ }) {
                                    AppGlyph(teakIcons.Refresh, tint = LocalContentColor.current, size = 18.dp)
                                    Spacer(Modifier.width(6.dp))
                                    Text("刷新", fontSize = 14.sp)
                                }
                            }
                        } else {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                writablePlaylists.forEach { playlist ->
                                    val adding = addingId == playlist.id
                                    Row(
                                        modifier = Modifier.fillMaxWidth()
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(
                                                if (adding) colors.primary.copy(alpha = 0.12f)
                                                else colors.surfaceContainer,
                                            )
                                            .clickable(enabled = addingId == null) { addTo(playlist) }
                                            .padding(horizontal = 10.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        if (!playlist.coverUrl.isNullOrBlank()) {
                                            AsyncImage(
                                                model = playlist.coverUrl,
                                                contentDescription = null,
                                                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(11.dp)),
                                                contentScale = ContentScale.Crop,
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier.size(44.dp).clip(RoundedCornerShape(11.dp))
                                                    .background(colors.surfaceContainerHigh),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                AppGlyph(
                                                    teakIcons.Playlist,
                                                    tint = colors.onBackgroundVariant,
                                                    size = 20.dp,
                                                )
                                            }
                                        }
                                        Column(Modifier.weight(1f).padding(start = 11.dp)) {
                                            Text(
                                                playlist.title.ifBlank { "未命名歌单" },
                                                color = colors.onBackground,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                "${categoryLabel(playlist.category)} · ${playlist.trackCount} 首歌曲",
                                                color = colors.onBackgroundVariant,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(top = 2.dp),
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        if (adding) {
                                            TeakLoadingIndicator(size = 18.dp, label = null)
                                        } else {
                                            AppGlyph(
                                                teakIcons.Add,
                                                tint = colors.primary,
                                                size = 18.dp,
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
    }
}

/** Only playlists the provider can actually write to are selectable. */
private fun writablePlaylist(provider: HyperSonaProvider, playlist: PlatformPlaylistSummary): Boolean =
    when (provider) {
        HyperSonaProvider.KUGOU -> !playlist.listId.isNullOrBlank() && playlist.listId != "0"
        HyperSonaProvider.NETEASE ->
            playlist.category == PlatformPlaylistCategory.LIKED ||
                playlist.category == PlatformPlaylistCategory.CREATED
        HyperSonaProvider.QQ ->
            playlist.category == PlatformPlaylistCategory.LIKED || playlist.id.trim() == "201"
    }

@Composable
private fun PlaylistSheetMessage(text: String) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp, horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = MiuixTheme.colorScheme.onBackgroundVariant,
            fontSize = 14.sp,
            lineHeight = 21.sp,
            textAlign = TextAlign.Center,
        )
    }
}

private fun categoryLabel(category: PlatformPlaylistCategory): String = when (category) {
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
