package com.aritxonly.bdfun.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.aritxonly.bdfun.MusicPlayerActivity
import com.aritxonly.bdfun.MusicPlaylistActivity
import com.aritxonly.bdfun.account.AggregateImportResult
import com.aritxonly.bdfun.account.AggregatePlaylist
import com.aritxonly.bdfun.account.AggregatePlaylistStore
import com.aritxonly.bdfun.account.LocalMusicStore
import com.aritxonly.bdfun.account.LocalPlaylist
import com.aritxonly.bdfun.account.LocalSong
import com.aritxonly.bdfun.account.playLocalSongs
import com.aritxonly.bdfun.account.toHyperSonaTrack
import com.aritxonly.teakui.chrome.TeakPageScrollState
import com.aritxonly.teakui.chrome.TrackTeakPageScroll
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.material.TeakSlotButton
import com.aritxonly.teakui.modal.TeakOverlaySheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.LocalContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Local tab: device songs, user-created local playlists and system file picker import. */
@Composable
internal fun LocalMusicTab(
    topBarHeight: Dp,
    homePageScrollState: TeakPageScrollState,
) {
    val context = LocalContext.current
    val store = remember { LocalMusicStore(context.applicationContext) }
    val aggregateStore = remember { AggregatePlaylistStore(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var allSongs by remember { mutableStateOf<List<LocalSong>>(emptyList()) }
    var playlists by remember { mutableStateOf<List<LocalPlaylist>>(emptyList()) }
    var aggregatePlaylists by remember { mutableStateOf<List<AggregatePlaylist>>(emptyList()) }
    var scanning by remember { mutableStateOf(false) }
    var refreshToken by remember { mutableIntStateOf(0) }
    var resumeToken by remember { mutableIntStateOf(0) }
    var hasAudioPermission by remember {
        mutableStateOf(hasReadAudioPermission(context))
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeToken++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasAudioPermission = granted
        refreshToken++
        if (!granted) context.showToast("未授权读取本地音频，可继续使用「添加歌曲」导入文件")
    }
    val songPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val imported = withContext(Dispatchers.IO) { store.importAudioUris(uris) }
                refreshToken++
                context.showToast(if (imported.isEmpty()) "没有可导入的音频文件" else "已添加 ${imported.size} 首歌曲")
            }
        }
    }
    val aggregateImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val outcome = withContext(Dispatchers.IO) {
                    val text = runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                            val builder = StringBuilder()
                            val buffer = CharArray(4096)
                            var total = 0
                            while (true) {
                                val read = reader.read(buffer)
                                if (read <= 0) break
                                total += read
                                if (total > 5 * 1024 * 1024) return@runCatching null
                                builder.append(buffer, 0, read)
                            }
                            builder.toString()
                        }
                    }.getOrNull()
                    if (text == null) AggregateImportResult.Failure("无法读取所选 JSON 文件或文件过大")
                    else aggregateStore.importJson(text)
                }
                when (outcome) {
                    is AggregateImportResult.Success -> {
                        refreshToken++
                        val skipped = if (outcome.skippedTracks > 0) "，跳过 ${outcome.skippedTracks} 条无效或重复项" else ""
                        context.showToast("已导入聚合歌单「${outcome.playlist.name}」${outcome.importedTracks} 首歌曲$skipped")
                    }
                    is AggregateImportResult.Failure -> context.showToast(outcome.message)
                }
            }
        }
    }
    LaunchedEffect(refreshToken, resumeToken) {
        val granted = hasReadAudioPermission(context)
        hasAudioPermission = granted
        scanning = true
        val loaded = withContext(Dispatchers.IO) {
            val songs = store.loadAllSongs()
            val lists = store.playlists()
            val aggregateLists = aggregateStore.playlists()
            Triple(songs, lists, aggregateLists)
        }
        allSongs = loaded.first
        playlists = loaded.second
        aggregatePlaylists = loaded.third
        scanning = false
    }
    val songById = remember(allSongs) { allSongs.associateBy { it.id } }
    var showCreateSheet by remember { mutableStateOf(false) }
    var playlistDraft by remember { mutableStateOf("") }
    var showCreateAggregateSheet by remember { mutableStateOf(false) }
    var aggregateDraft by remember { mutableStateOf("") }
    var pendingDeletePlaylist by remember { mutableStateOf<PendingPlaylistDelete?>(null) }
    var addTarget by remember { mutableStateOf<LocalSong?>(null) }

    fun playSongAt(songs: List<LocalSong>, index: Int) {
        if (songs.isEmpty()) return
        scope.launch {
            val ok = playLocalSongs(context, songs, index)
            if (ok) context.startActivity(Intent(context, MusicPlayerActivity::class.java))
            else context.showToast("无法播放本地歌曲")
        }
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
            bottom = 140.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "local-header", span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.fillMaxWidth()) {
                Text("本地音乐", color = colors.onBackground, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    text = "${allSongs.size} 首本地歌曲 · ${playlists.size} 个自建歌单 · ${aggregatePlaylists.size} 个聚合歌单",
                    color = colors.onBackgroundVariant,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
        }
        item(key = "local-actions", span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TeakSlotButton(
                    onClick = {
                        playlistDraft = ""
                        showCreateSheet = true
                    },
                    minHeight = 42.dp,
                    insideMargin = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    AppGlyph(teakIcons.Playlist, tint = LocalContentColor.current, size = 18.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("新建歌单", fontSize = 14.sp, maxLines = 1)
                }
                TeakSlotButton(
                    onClick = { songPicker.launch(arrayOf("audio/*")) },
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    minHeight = 42.dp,
                    insideMargin = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    AppGlyph(teakIcons.Add, tint = LocalContentColor.current, size = 18.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("添加歌曲", fontSize = 14.sp, maxLines = 1)
                }
            }
        }
        item(key = "aggregate-playlist-header", span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "聚合歌单",
                    modifier = Modifier.weight(1f),
                    color = colors.onBackground,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                if (aggregatePlaylists.isNotEmpty()) {
                    Text("${aggregatePlaylists.size} 个 · 长按删除", color = colors.onBackgroundVariant, fontSize = 12.sp)
                }
            }
        }
        item(key = "aggregate-playlist-actions", span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TeakSlotButton(
                    onClick = {
                        aggregateDraft = ""
                        showCreateAggregateSheet = true
                    },
                    minHeight = 42.dp,
                    insideMargin = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    AppGlyph(teakIcons.Playlist, tint = LocalContentColor.current, size = 18.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("新建聚合歌单", fontSize = 14.sp, maxLines = 1)
                }
                TeakSlotButton(
                    onClick = { aggregateImportLauncher.launch(arrayOf("*/*")) },
                    minHeight = 42.dp,
                    insideMargin = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    AppGlyph(teakIcons.Add, tint = LocalContentColor.current, size = 18.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("导入 JSON", fontSize = 14.sp, maxLines = 1)
                }
            }
        }
        if (aggregatePlaylists.isEmpty()) {
            item(key = "aggregate-playlist-empty", span = { GridItemSpan(maxLineSpan) }) {
                LocalHintCard("还没有聚合歌单：可把网易云、酷狗、QQ 音乐的歌曲收藏到同一个本地歌单，或从 JSON 文件导入。")
            }
        } else {
            items(items = aggregatePlaylists, key = { it.id }) { playlist ->
                MusicPlaylistCard(
                    title = playlist.name,
                    subtitle = "${playlist.tracks.size} 首歌曲 · 聚合",
                    coverUrl = playlist.tracks.firstOrNull()?.track?.coverUrl,
                    badge = "聚合歌单",
                    intentFactory = { current -> MusicPlaylistActivity.aggregateIntent(current, playlist.id) },
                    onLongClick = { pendingDeletePlaylist = PendingPlaylistDelete(playlist.id, playlist.name, aggregate = true) },
                )
            }
        }
        item(key = "local-playlist-header", span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "自建歌单",
                    modifier = Modifier.weight(1f),
                    color = colors.onBackground,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                if (playlists.isNotEmpty()) {
                    Text("${playlists.size} 个 · 长按删除", color = colors.onBackgroundVariant, fontSize = 12.sp)
                }
            }
        }
        if (playlists.isEmpty()) {
            item(key = "local-playlist-empty", span = { GridItemSpan(maxLineSpan) }) {
                LocalHintCard("还没有自建歌单，点击上方「新建歌单」开始整理本地音乐。")
            }
        } else {
            items(items = playlists, key = { it.id }) { playlist ->
                val songs = remember(playlist.songIds, songById) {
                    playlist.songIds.mapNotNull(songById::get)
                }
                MusicPlaylistCard(
                    title = playlist.name,
                    subtitle = "${songs.size} 首歌曲",
                    coverUrl = songs.firstOrNull()?.toHyperSonaTrack()?.coverUrl,
                    badge = "本地歌单",
                    intentFactory = { current -> MusicPlaylistActivity.localIntent(current, playlist.id) },
                    onLongClick = { pendingDeletePlaylist = PendingPlaylistDelete(playlist.id, playlist.name, aggregate = false) },
                )
            }
        }
        item(key = "local-song-header", span = { GridItemSpan(maxLineSpan) }) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "本地歌曲",
                    modifier = Modifier.weight(1f),
                    color = colors.onBackground,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                if (!hasAudioPermission) {
                    TeakSlotButton(
                        onClick = { permissionLauncher.launch(Manifest.permission.READ_MEDIA_AUDIO) },
                        minWidth = 1.dp,
                        minHeight = 34.dp,
                        insideMargin = PaddingValues(horizontal = 11.dp, vertical = 6.dp),
                    ) {
                        AppGlyph(teakIcons.Refresh, tint = LocalContentColor.current, size = 15.dp)
                        Spacer(Modifier.width(5.dp))
                        Text("获取本地歌曲", fontSize = 12.sp, maxLines = 1)
                    }
                } else {
                    TeakSlotButton(
                        onClick = { refreshToken++ },
                        enabled = !scanning,
                        minWidth = 1.dp,
                        minHeight = 34.dp,
                        insideMargin = PaddingValues(horizontal = 11.dp, vertical = 6.dp),
                    ) {
                        AppGlyph(teakIcons.Refresh, tint = LocalContentColor.current, size = 15.dp)
                        Spacer(Modifier.width(5.dp))
                        Text(if (scanning) "扫描中…" else "刷新", fontSize = 12.sp, maxLines = 1)
                    }
                }
            }
        }
        if (allSongs.isEmpty()) {
            item(key = "local-song-empty", span = { GridItemSpan(maxLineSpan) }) {
                val message = when {
                    scanning -> "正在扫描本地歌曲…"
                    !hasAudioPermission -> "点击「获取本地歌曲」授权读取设备音频，或点击「添加歌曲」从系统文件选择器导入。"
                    else -> "还没有本地歌曲，点击「添加歌曲」从系统文件选择器导入。"
                }
                LocalHintCard(message)
            }
        } else {
            items(
                count = allSongs.size,
                key = { index -> allSongs[index].id },
                span = { GridItemSpan(maxLineSpan) },
            ) { index ->
                val song = allSongs[index]
                LocalSongRow(
                    song = song,
                    onClick = { playSongAt(allSongs, index) },
                    onAddToPlaylist = { addTarget = song },
                )
            }
        }
    }

    TeakOverlaySheet(
        visible = showCreateSheet,
        title = "新建歌单",
        onDismiss = { showCreateSheet = false },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
        ) {
            Text("歌单名称", color = colors.onBackground, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(8.dp))
            BasicTextField(
                value = playlistDraft,
                onValueChange = { playlistDraft = it.take(40) },
                singleLine = true,
                textStyle = TextStyle(color = colors.onSurface, fontSize = 16.sp),
                cursorBrush = SolidColor(colors.primary),
                modifier = Modifier.fillMaxWidth(),
                decorationBox = { inner ->
                    Box(
                        modifier = Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.surfaceContainerHigh)
                            .padding(horizontal = 14.dp, vertical = 13.dp),
                    ) {
                        if (playlistDraft.isEmpty()) {
                            Text("输入歌单名称", color = colors.onSurfaceVariantSummary, fontSize = 16.sp)
                        }
                        inner()
                    }
                },
            )
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TeakSlotButton(
                    onClick = { showCreateSheet = false },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("取消", fontSize = 15.sp)
                }
                TeakSlotButton(
                    onClick = {
                        val created = store.createPlaylist(playlistDraft)
                        if (created != null) {
                            showCreateSheet = false
                            playlistDraft = ""
                            refreshToken++
                            context.showToast("已新建歌单「${created.name}」")
                        }
                    },
                    enabled = playlistDraft.isNotBlank(),
                    modifier = Modifier.weight(1f),
                ) {
                    AppGlyph(teakIcons.Ok, tint = LocalContentColor.current, size = 17.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("创建", fontSize = 15.sp)
                }
            }
        }
    }

    TeakOverlaySheet(
        visible = showCreateAggregateSheet,
        title = "新建聚合歌单",
        onDismiss = { showCreateAggregateSheet = false },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
        ) {
            Text("歌单名称", color = colors.onBackground, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(8.dp))
            BasicTextField(
                value = aggregateDraft,
                onValueChange = { aggregateDraft = it.take(40) },
                singleLine = true,
                textStyle = TextStyle(color = colors.onSurface, fontSize = 16.sp),
                cursorBrush = SolidColor(colors.primary),
                modifier = Modifier.fillMaxWidth(),
                decorationBox = { inner ->
                    Box(
                        modifier = Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.surfaceContainerHigh)
                            .padding(horizontal = 14.dp, vertical = 13.dp),
                    ) {
                        if (aggregateDraft.isEmpty()) {
                            Text("输入歌单名称", color = colors.onSurfaceVariantSummary, fontSize = 16.sp)
                        }
                        inner()
                    }
                },
            )
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TeakSlotButton(
                    onClick = { showCreateAggregateSheet = false },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("取消", fontSize = 15.sp)
                }
                TeakSlotButton(
                    onClick = {
                        val created = aggregateStore.createPlaylist(aggregateDraft)
                        if (created != null) {
                            showCreateAggregateSheet = false
                            aggregateDraft = ""
                            refreshToken++
                            context.showToast("已新建聚合歌单「${created.name}」")
                        }
                    },
                    enabled = aggregateDraft.isNotBlank(),
                    modifier = Modifier.weight(1f),
                ) {
                    AppGlyph(teakIcons.Ok, tint = LocalContentColor.current, size = 17.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("创建", fontSize = 15.sp)
                }
            }
        }
    }

    val deleteTarget = pendingDeletePlaylist
    TeakOverlaySheet(
        visible = deleteTarget != null,
        title = "删除歌单",
        onDismiss = { pendingDeletePlaylist = null },
    ) {
        if (deleteTarget != null) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            ) {
                Text(
                    "确定删除「${deleteTarget.name}」吗？",
                    color = colors.onBackground,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    if (deleteTarget.aggregate) "聚合歌单及本地曲目记录会被删除，不影响任何平台账号里的在线歌单。"
                    else "仅删除本地歌单，本地音频文件不会被删除。",
                    color = colors.onBackgroundVariant,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TeakSlotButton(
                        onClick = { pendingDeletePlaylist = null },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("取消", fontSize = 15.sp)
                    }
                    TeakSlotButton(
                        onClick = {
                            val target = pendingDeletePlaylist ?: return@TeakSlotButton
                            pendingDeletePlaylist = null
                            scope.launch {
                                val removed = withContext(Dispatchers.IO) {
                                    if (target.aggregate) aggregateStore.deletePlaylist(target.id)
                                    else store.deletePlaylist(target.id)
                                }
                                refreshToken++
                                context.showToast(if (removed) "已删除歌单「${target.name}」" else "歌单不存在或已删除")
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        AppGlyph(teakIcons.Delete, tint = LocalContentColor.current, size = 17.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("删除", fontSize = 15.sp)
                    }
                }
            }
        }
    }

    val songToAdd = addTarget
    TeakOverlaySheet(
        visible = songToAdd != null,
        title = "添加到歌单",
        onDismiss = { addTarget = null },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
        ) {
            if (playlists.isEmpty()) {
                Text(
                    text = "还没有自建歌单，请先在本地页点击「新建歌单」。",
                    color = colors.onBackgroundVariant,
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                )
            } else {
                playlists.forEach { playlist ->
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                val pending = songToAdd ?: return@clickable
                                store.addSongsToPlaylist(playlist.id, listOf(pending.id))
                                addTarget = null
                                refreshToken++
                                context.showToast("已添加到「${playlist.name}」")
                            }
                            .padding(horizontal = 10.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppGlyph(teakIcons.Playlist, tint = colors.onBackgroundVariant, size = 22.dp)
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(playlist.name, color = colors.onBackground, fontSize = 15.sp,
                                fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${playlist.songIds.size} 首歌曲", color = colors.onBackgroundVariant,
                                fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
                        }
                        AppGlyph(teakIcons.ChevronForward, tint = colors.onBackgroundVariant, size = 18.dp)
                    }
                }
            }
        }
    }
}

private data class PendingPlaylistDelete(val id: String, val name: String, val aggregate: Boolean)

@Composable
private fun LocalHintCard(message: String) {
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(colors.surfaceContainer.copy(alpha = 0.86f))
            .padding(horizontal = 16.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppGlyph(teakIcons.Playlist, tint = colors.onBackgroundVariant, size = 26.dp)
        Spacer(Modifier.width(12.dp))
        Text(message, color = colors.onBackgroundVariant, fontSize = 13.sp, lineHeight = 19.sp)
    }
}

@Composable
private fun LocalSongRow(song: LocalSong, onClick: () -> Unit, onAddToPlaylist: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surfaceContainer.copy(alpha = 0.90f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val coverUrl = song.toHyperSonaTrack().coverUrl
        if (!coverUrl.isNullOrBlank()) {
            AsyncImage(
                model = coverUrl,
                contentDescription = null,
                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)),
                contentScale = ContentScale.Crop,
            )
        } else {
            Box(
                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(colors.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                AppGlyph(teakIcons.Play, tint = colors.onBackgroundVariant, size = 20.dp)
            }
        }
        Column(Modifier.weight(1f).padding(start = 11.dp)) {
            Text(
                text = song.title,
                color = colors.onBackground,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = song.artist.ifBlank { "未知歌手" } +
                    if (song.durationMs > 0) " · ${formatLocalDuration(song.durationMs)}" else "",
                color = colors.onBackgroundVariant,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 3.dp),
            )
        }
        Box(
            modifier = Modifier.size(38.dp).clip(CircleShape).clickable(onClick = onAddToPlaylist),
            contentAlignment = Alignment.Center,
        ) {
            AppGlyph(teakIcons.Add, tint = colors.onBackgroundVariant, size = 20.dp)
        }
    }
}

private fun hasReadAudioPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED

private fun formatLocalDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "$minutes:${seconds.toString().padStart(2, '0')}"
}
