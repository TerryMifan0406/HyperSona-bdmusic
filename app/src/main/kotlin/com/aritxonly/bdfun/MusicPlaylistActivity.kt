package com.aritxonly.bdfun

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.aritxonly.bdfun.account.AggregatePlaylist
import com.aritxonly.bdfun.account.AggregatePlaylistStore
import com.aritxonly.bdfun.account.AggregatePlaylistTrack
import com.aritxonly.bdfun.account.DynamicPlaylist
import com.aritxonly.bdfun.account.DynamicPlaylistKind
import com.aritxonly.bdfun.account.DynamicPlaylistResult
import com.aritxonly.bdfun.account.HyperSonaAuthBackend
import com.aritxonly.bdfun.account.HyperSonaProvider
import com.aritxonly.bdfun.account.HyperSonaTrack
import com.aritxonly.bdfun.account.LocalMusicStore
import com.aritxonly.bdfun.account.LocalPlaylist
import com.aritxonly.bdfun.account.LocalSong
import com.aritxonly.bdfun.account.MusicPlayback
import com.aritxonly.bdfun.account.MusicQueueItem
import com.aritxonly.bdfun.account.PlatformPlaylistCategory
import com.aritxonly.bdfun.account.PlatformPlaylistSummary
import com.aritxonly.bdfun.account.PlaylistTrackRemovalResult
import com.aritxonly.bdfun.account.playLocalSongs
import com.aritxonly.bdfun.account.toHyperSonaTrack
import com.aritxonly.bdfun.presentation.common.pullrefresh.HomePullRefreshBox
import com.aritxonly.bdfun.setSessionContent as setContent
import com.aritxonly.bdfun.ui.MusicAddToPlaylistSheet
import com.aritxonly.bdfun.ui.TeakBareTheme
import com.aritxonly.bdfun.ui.showToast
import com.aritxonly.teakui.chrome.TeakLargeTitle
import com.aritxonly.teakui.chrome.TeakLoadingIndicator
import com.aritxonly.teakui.chrome.TeakRootLayerPage
import com.aritxonly.teakui.chrome.TeakTopGlassButton
import com.aritxonly.teakui.chrome.teakGlassGlyphColor
import com.aritxonly.teakui.chrome.teakPageCapture
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.material.LocalTeakBackdrop
import com.aritxonly.teakui.material.TeakGlassSurface
import com.aritxonly.teakui.material.TeakSlotButton
import com.aritxonly.teakui.modal.AlertDialog
import com.aritxonly.teakui.modal.TextButton
import com.aritxonly.teakui.settings.TeakCheckbox
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.LocalContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

private sealed interface PlaylistRequest {
    data class Shortcut(val provider: HyperSonaProvider, val kind: DynamicPlaylistKind) : PlaylistRequest
    data class Remote(
        val provider: HyperSonaProvider,
        val playlistId: String,
        val title: String,
        val coverUrl: String?,
        val listId: String?,
        val collectionId: String?,
        val category: PlatformPlaylistCategory? = null,
    ) : PlaylistRequest
    data class Local(val playlistId: String) : PlaylistRequest
    data class Aggregate(val playlistId: String) : PlaylistRequest
}

private data class PendingTrackDelete(
    val ids: Set<String>,
    val label: String? = null,
)

private data class PlaylistTrackCallbacks(
    val onPlay: (Int) -> Unit,
    val onLongPress: (HyperSonaTrack) -> Unit,
    val onToggleSelect: (HyperSonaTrack) -> Unit,
    val onSwipeDelete: (HyperSonaTrack) -> Unit,
    val onSwipeOpenChange: (String, Boolean) -> Unit,
    val onMore: (HyperSonaTrack) -> Unit,
)

class MusicPlaylistActivity : VendorTransitionActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppGraph.ensure(applicationContext)
        val request = parsePlaylistRequest(intent)
        setContent {
            TeakBareTheme(AppGraph.settings) { _, _ ->
                PlaylistContent(request)
            }
        }
    }

    companion object {
        const val EXTRA_PROVIDER = "music_playlist_provider"
        const val EXTRA_KIND = "music_playlist_kind"
        const val EXTRA_PLAYLIST_ID = "music_playlist_id"
        const val EXTRA_PLAYLIST_TITLE = "music_playlist_title"
        const val EXTRA_PLAYLIST_COVER = "music_playlist_cover"
        const val EXTRA_PLAYLIST_LIST_ID = "music_playlist_list_id"
        const val EXTRA_PLAYLIST_COLLECTION_ID = "music_playlist_collection_id"
        const val EXTRA_PLAYLIST_CATEGORY = "music_playlist_category"
        const val EXTRA_LOCAL_PLAYLIST_ID = "music_local_playlist_id"
        const val EXTRA_AGGREGATE_PLAYLIST_ID = "music_aggregate_playlist_id"

        fun platformIntent(context: Context, provider: HyperSonaProvider, playlist: PlatformPlaylistSummary): Intent =
            Intent(context, MusicPlaylistActivity::class.java).apply {
                putExtra(EXTRA_PROVIDER, provider.name)
                putExtra(EXTRA_PLAYLIST_ID, playlist.id)
                putExtra(EXTRA_PLAYLIST_TITLE, playlist.title)
                putExtra(EXTRA_PLAYLIST_COVER, playlist.coverUrl.orEmpty())
                putExtra(EXTRA_PLAYLIST_LIST_ID, playlist.listId.orEmpty())
                putExtra(EXTRA_PLAYLIST_COLLECTION_ID, playlist.collectionId.orEmpty())
                putExtra(EXTRA_PLAYLIST_CATEGORY, playlist.category.name)
            }

        fun localIntent(context: Context, playlistId: String): Intent =
            Intent(context, MusicPlaylistActivity::class.java).apply {
                putExtra(EXTRA_LOCAL_PLAYLIST_ID, playlistId)
            }

        fun aggregateIntent(context: Context, playlistId: String): Intent =
            Intent(context, MusicPlaylistActivity::class.java).apply {
                putExtra(EXTRA_AGGREGATE_PLAYLIST_ID, playlistId)
            }
    }
}

private fun parsePlaylistRequest(intent: Intent): PlaylistRequest {
    val aggregateId = intent.getStringExtra(MusicPlaylistActivity.EXTRA_AGGREGATE_PLAYLIST_ID)
        ?.takeIf(String::isNotBlank)
    if (aggregateId != null) return PlaylistRequest.Aggregate(aggregateId)
    val localId = intent.getStringExtra(MusicPlaylistActivity.EXTRA_LOCAL_PLAYLIST_ID)
        ?.takeIf(String::isNotBlank)
    if (localId != null) return PlaylistRequest.Local(localId)
    val provider = runCatching {
        HyperSonaProvider.valueOf(intent.getStringExtra(MusicPlaylistActivity.EXTRA_PROVIDER).orEmpty())
    }.getOrDefault(HyperSonaProvider.KUGOU)
    val playlistId = intent.getStringExtra(MusicPlaylistActivity.EXTRA_PLAYLIST_ID)
        ?.takeIf(String::isNotBlank)
    if (playlistId != null) {
        val category = runCatching {
            PlatformPlaylistCategory.valueOf(
                intent.getStringExtra(MusicPlaylistActivity.EXTRA_PLAYLIST_CATEGORY).orEmpty(),
            )
        }.getOrNull()
        return PlaylistRequest.Remote(
            provider = provider,
            playlistId = playlistId,
            title = intent.getStringExtra(MusicPlaylistActivity.EXTRA_PLAYLIST_TITLE).orEmpty(),
            coverUrl = intent.getStringExtra(MusicPlaylistActivity.EXTRA_PLAYLIST_COVER)?.takeIf(String::isNotBlank),
            listId = intent.getStringExtra(MusicPlaylistActivity.EXTRA_PLAYLIST_LIST_ID)?.takeIf(String::isNotBlank),
            collectionId = intent.getStringExtra(MusicPlaylistActivity.EXTRA_PLAYLIST_COLLECTION_ID)?.takeIf(String::isNotBlank),
            category = category,
        )
    }
    val kind = runCatching {
        DynamicPlaylistKind.valueOf(intent.getStringExtra(MusicPlaylistActivity.EXTRA_KIND).orEmpty())
    }.getOrDefault(DynamicPlaylistKind.DAILY_RECOMMENDATION)
    return PlaylistRequest.Shortcut(provider, kind)
}

private fun isRemotePlaylistWritable(request: PlaylistRequest.Remote): Boolean = when (request.provider) {
    HyperSonaProvider.KUGOU -> !request.listId.isNullOrBlank()
    HyperSonaProvider.NETEASE -> request.category != PlatformPlaylistCategory.COLLECTED
    HyperSonaProvider.QQ -> request.category == PlatformPlaylistCategory.LIKED || request.playlistId.trim() == "201"
}

@Composable
private fun PlaylistContent(request: PlaylistRequest) {
    val context = LocalContext.current
    val backend = remember { runCatching { HyperSonaAuthBackend.get(context.applicationContext) }.getOrNull() }
    val localStore = remember { LocalMusicStore(context.applicationContext) }
    val aggregateStore = remember { AggregatePlaylistStore(context.applicationContext) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val isLocal = request is PlaylistRequest.Local
    val isAggregate = request is PlaylistRequest.Aggregate
    val canEdit = isLocal || isAggregate || (request is PlaylistRequest.Remote && isRemotePlaylistWritable(request))
    val provider = when (request) {
        is PlaylistRequest.Shortcut -> request.provider
        is PlaylistRequest.Remote -> request.provider
        is PlaylistRequest.Local -> null
        is PlaylistRequest.Aggregate -> null
    }
    val canShare = provider != null
    var result by remember(request) { mutableStateOf<DynamicPlaylistResult?>(null) }
    var localPlaylist by remember(request) { mutableStateOf<LocalPlaylist?>(null) }
    var localSongs by remember(request) { mutableStateOf<List<LocalSong>>(emptyList()) }
    var aggregatePlaylist by remember(request) { mutableStateOf<AggregatePlaylist?>(null) }
    var aggregateTracks by remember(request) { mutableStateOf<List<AggregatePlaylistTrack>>(emptyList()) }
    var loading by remember(request) { mutableStateOf(false) }
    var trigger by remember(request) { mutableIntStateOf(0) }
    var editing by remember(request) { mutableStateOf(false) }
    var selectedSongIds by remember(request) { mutableStateOf<Set<String>>(emptySet()) }
    var openSwipeTrackId by remember(request) { mutableStateOf<String?>(null) }
    var pendingDelete by remember(request) { mutableStateOf<PendingTrackDelete?>(null) }
    var addToPlaylistTracks by remember(request) { mutableStateOf<List<HyperSonaTrack>?>(null) }
    var confirmDeletePlaylist by remember(request) { mutableStateOf(false) }
    var deletingPlaylist by remember(request) { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, request) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) trigger++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val localPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val local = request as? PlaylistRequest.Local ?: return@rememberLauncherForActivityResult
        if (uris.isNotEmpty()) {
            scope.launch {
                val imported = withContext(Dispatchers.IO) {
                    val added = localStore.importAudioUris(uris)
                    if (added.isNotEmpty()) localStore.addSongsToPlaylist(local.playlistId, added.map { it.id })
                    added.size
                }
                context.showToast(if (imported == 0) "没有可导入的音频文件" else "已添加 $imported 首歌曲")
                trigger++
            }
        }
    }
    val aggregateExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val aggregate = request as? PlaylistRequest.Aggregate ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                val json = aggregateStore.exportJson(aggregate.playlistId) ?: return@withContext false
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        stream.write(json.toByteArray(Charsets.UTF_8))
                    } != null
                }.getOrDefault(false)
            }
            context.showToast(if (ok) "已导出聚合歌单 JSON" else "导出失败，无法写入所选文件")
        }
    }

    fun exitEdit() {
        editing = false
        selectedSongIds = emptySet()
        pendingDelete = null
        openSwipeTrackId = null
    }

    BackHandler(enabled = editing) { exitEdit() }

    fun aggregateResult(playlist: AggregatePlaylist?): DynamicPlaylistResult =
        if (playlist == null) {
            DynamicPlaylistResult.Failed("歌单不存在或已被删除")
        } else {
            DynamicPlaylistResult.Available(
                DynamicPlaylist(
                    id = "aggregate:${playlist.id}",
                    title = playlist.name,
                    tracks = playlist.tracks.map { it.track },
                ),
            )
        }

    LaunchedEffect(request, trigger) {
        loading = true
        when (request) {
            is PlaylistRequest.Shortcut -> {
                result = withContext(Dispatchers.IO) {
                    backend?.homePlaylist(request.provider, request.kind)
                        ?: DynamicPlaylistResult.Failed("账号服务暂时不可用")
                }
            }
            is PlaylistRequest.Remote -> {
                val loaded = withContext(Dispatchers.IO) {
                    backend?.platformPlaylistTracks(
                        provider = request.provider,
                        playlistId = request.playlistId,
                        listId = request.listId,
                        collectionId = request.collectionId,
                        title = request.title,
                    ) ?: DynamicPlaylistResult.Failed("账号服务暂时不可用")
                }
                result = loaded
                if (editing) {
                    (loaded as? DynamicPlaylistResult.Available)?.let { available ->
                        val validIds = available.playlist.tracks.mapTo(mutableSetOf()) { it.id }
                        selectedSongIds = selectedSongIds.filterTo(mutableSetOf()) { it in validIds }
                        if (available.playlist.tracks.isEmpty()) {
                            editing = false
                            selectedSongIds = emptySet()
                            pendingDelete = null
                        }
                    }
                }
            }
            is PlaylistRequest.Local -> {
                val loaded = withContext(Dispatchers.IO) {
                    val playlist = localStore.playlists().firstOrNull { it.id == request.playlistId }
                    val songs = playlist?.let { localStore.localSongsForPlaylist(it) }.orEmpty()
                    playlist to songs
                }
                val playlist = loaded.first
                val songs = loaded.second
                localPlaylist = playlist
                localSongs = songs
                if (editing) {
                    val validIds = songs.mapTo(mutableSetOf()) { it.id }
                    selectedSongIds = selectedSongIds.filterTo(mutableSetOf()) { it in validIds }
                    if (songs.isEmpty()) {
                        editing = false
                        selectedSongIds = emptySet()
                        pendingDelete = null
                    }
                }
                result = if (playlist == null) {
                    DynamicPlaylistResult.Failed("歌单不存在或已被删除")
                } else {
                    DynamicPlaylistResult.Available(
                        DynamicPlaylist(
                            id = "local:${playlist.id}",
                            title = playlist.name,
                            tracks = songs.map { it.toHyperSonaTrack() },
                        ),
                    )
                }
            }
            is PlaylistRequest.Aggregate -> {
                val loaded = withContext(Dispatchers.IO) {
                    val playlist = aggregateStore.playlist(request.playlistId)
                    playlist to playlist?.tracks.orEmpty()
                }
                val playlist = loaded.first
                val tracks = loaded.second
                aggregatePlaylist = playlist
                aggregateTracks = tracks
                if (editing) {
                    val validIds = tracks.mapTo(mutableSetOf()) { it.track.id }
                    selectedSongIds = selectedSongIds.filterTo(mutableSetOf()) { it in validIds }
                    if (tracks.isEmpty()) {
                        editing = false
                        selectedSongIds = emptySet()
                        pendingDelete = null
                    }
                }
                result = aggregateResult(playlist)
            }
        }
        loading = false
    }

    fun playRemoteTracks(tracks: List<HyperSonaTrack>, startIndex: Int) {
        val remoteProvider = provider ?: return
        if (tracks.isEmpty()) return
        val queue = tracks.map { track -> MusicQueueItem(remoteProvider, track, url = "") }
        val requested = tracks.getOrNull(startIndex)
        val queueIndex = queue.indexOfFirst { it.track.id == requested?.id }.coerceAtLeast(0)
        MusicPlayback.playQueue(context, queue, queueIndex)
        context.startActivity(Intent(context, MusicPlayerActivity::class.java))
    }

    fun playLocalTracks(startIndex: Int) {
        if (localSongs.isEmpty()) return
        scope.launch {
            val ok = playLocalSongs(context, localSongs, startIndex)
            if (ok) context.startActivity(Intent(context, MusicPlayerActivity::class.java))
            else context.showToast("无法播放本地歌曲")
        }
    }

    fun playAggregateTracks(startIndex: Int) {
        if (aggregateTracks.isEmpty()) return
        val queue = aggregateTracks.map { entry -> MusicQueueItem(entry.provider, entry.track, url = "") }
        val requestedKey = aggregateTracks.getOrNull(startIndex)?.key
        val queueIndex = aggregateTracks.indexOfFirst { it.key == requestedKey }.coerceAtLeast(0)
        MusicPlayback.playQueue(context, queue, queueIndex)
        context.startActivity(Intent(context, MusicPlayerActivity::class.java))
    }

    fun requestDeleteSingle(track: HyperSonaTrack) {
        openSwipeTrackId = null
        pendingDelete = PendingTrackDelete(ids = setOf(track.id), label = track.title)
    }

    fun requestDeleteSelected() {
        if (selectedSongIds.isEmpty()) return
        openSwipeTrackId = null
        val allTracks = (result as? DynamicPlaylistResult.Available)?.playlist?.tracks.orEmpty()
        val label = selectedSongIds.singleOrNull()?.let { id ->
            allTracks.firstOrNull { it.id == id }?.title ?: localSongs.firstOrNull { it.id == id }?.title
        }
        pendingDelete = PendingTrackDelete(ids = selectedSongIds.toSet(), label = label)
    }

    fun confirmDelete() {
        val pending = pendingDelete ?: return
        pendingDelete = null
        openSwipeTrackId = null
        scope.launch {
            when (val activeRequest = request) {
                is PlaylistRequest.Local -> {
                    val snapshot = withContext(Dispatchers.IO) {
                        val before = localStore.playlists().firstOrNull { it.id == activeRequest.playlistId }
                        val removedIds = before?.songIds?.filterTo(mutableSetOf()) { it in pending.ids }.orEmpty()
                        val updated = localStore.removeSongsFromPlaylist(activeRequest.playlistId, removedIds)
                        val songs = updated?.let { localStore.localSongsForPlaylist(it) }.orEmpty()
                        Triple(updated, songs, removedIds.size)
                    }
                    val playlist = snapshot.first
                    val songs = snapshot.second
                    val removedCount = snapshot.third
                    localPlaylist = playlist
                    localSongs = songs
                    selectedSongIds = selectedSongIds - pending.ids
                    result = if (playlist == null) {
                        DynamicPlaylistResult.Failed("歌单不存在或已被删除")
                    } else {
                        DynamicPlaylistResult.Available(
                            DynamicPlaylist(
                                id = "local:${playlist.id}",
                                title = playlist.name,
                                tracks = songs.map { it.toHyperSonaTrack() },
                            ),
                        )
                    }
                    if (songs.isEmpty()) {
                        editing = false
                        selectedSongIds = emptySet()
                        pendingDelete = null
                    }
                    context.showToast(
                        if (removedCount > 0) "已从歌单移除 $removedCount 首歌曲" else "歌曲已不在歌单中",
                    )
                }
                is PlaylistRequest.Aggregate -> {
                    val snapshot = withContext(Dispatchers.IO) {
                        val before = aggregateStore.playlist(activeRequest.playlistId)
                        val keys = before?.tracks
                            ?.filter { it.track.id in pending.ids }
                            ?.map { it.key }
                            .orEmpty()
                        val updated = aggregateStore.removeTracks(activeRequest.playlistId, keys)
                        Triple(updated, updated?.tracks.orEmpty(), keys.size)
                    }
                    val playlist = snapshot.first
                    val tracks = snapshot.second
                    val removedCount = snapshot.third
                    aggregatePlaylist = playlist
                    aggregateTracks = tracks
                    selectedSongIds = selectedSongIds - pending.ids
                    result = aggregateResult(playlist)
                    if (tracks.isEmpty()) {
                        editing = false
                        selectedSongIds = emptySet()
                        pendingDelete = null
                    }
                    context.showToast(
                        if (removedCount > 0) "已从聚合歌单移除 $removedCount 首歌曲" else "歌曲已不在歌单中",
                    )
                }
                is PlaylistRequest.Remote -> {
                    val loaded = result as? DynamicPlaylistResult.Available
                    val currentTracks = loaded?.playlist?.tracks.orEmpty()
                    val targets = currentTracks.filter { it.id in pending.ids }
                    if (targets.isEmpty()) {
                        context.showToast("歌曲已不在歌单中")
                        return@launch
                    }
                    val summary = PlatformPlaylistSummary(
                        id = activeRequest.playlistId,
                        title = loaded?.playlist?.title.orEmpty().ifBlank { activeRequest.title },
                        coverUrl = activeRequest.coverUrl,
                        trackCount = currentTracks.size,
                        category = activeRequest.category ?: PlatformPlaylistCategory.OTHER,
                        listId = activeRequest.listId,
                        collectionId = activeRequest.collectionId,
                    )
                    val outcome = withContext(Dispatchers.IO) {
                        backend?.removeTracksFromPlaylist(activeRequest.provider, targets, summary)
                            ?: PlaylistTrackRemovalResult(errorMessage = "账号服务暂时不可用")
                    }
                    if (outcome.removedIds.isNotEmpty()) {
                        val current = result as? DynamicPlaylistResult.Available
                        if (current != null) {
                            val remaining = current.playlist.tracks.filterNot { it.id in outcome.removedIds }
                            result = DynamicPlaylistResult.Available(
                                current.playlist.copy(tracks = remaining),
                            )
                            selectedSongIds = selectedSongIds - outcome.removedIds
                            if (remaining.isEmpty()) {
                                editing = false
                                selectedSongIds = emptySet()
                                pendingDelete = null
                            }
                        }
                    }
                    when {
                        outcome.notConnected -> context.showToast(
                            "请先登录${providerLabel(activeRequest.provider)}账号",
                        )
                        outcome.errorMessage != null -> {
                            val removedCount = outcome.removedIds.size
                            context.showToast(
                                if (removedCount > 0) "已删除 $removedCount 首，其余失败：${outcome.errorMessage}"
                                else outcome.errorMessage,
                            )
                        }
                        else -> context.showToast("已从歌单删除 ${outcome.removedIds.size} 首歌曲")
                    }
                }
                is PlaylistRequest.Shortcut -> Unit
            }
        }
    }

    val pageTitle = when (request) {
        is PlaylistRequest.Shortcut -> playlistTitle(request.kind)
        is PlaylistRequest.Remote -> request.title.ifBlank {
            (result as? DynamicPlaylistResult.Available)?.playlist?.title.orEmpty().ifBlank { "歌单" }
        }
        is PlaylistRequest.Local -> localPlaylist?.name ?: "本地歌单"
        is PlaylistRequest.Aggregate -> aggregatePlaylist?.name ?: "聚合歌单"
    }
    val pageSubtitle = when {
        editing -> "已选 ${selectedSongIds.size} 首"
        request is PlaylistRequest.Shortcut -> providerLabel(request.provider)
        request is PlaylistRequest.Remote -> providerLabel(request.provider)
        request is PlaylistRequest.Aggregate -> "本地聚合歌单 · ${aggregateTracks.size} 首"
        else -> "本地歌单"
    }
    val aggregateExportName = ((aggregatePlaylist?.name ?: "聚合歌单")
        .replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifBlank { "聚合歌单" }) + ".json"

    val deleteTarget = pendingDelete
    val backgroundColor = MiuixTheme.colorScheme.background
    val backdrop = rememberLayerBackdrop {
        drawRect(backgroundColor)
        drawContent()
    }
    val firstCover = (result as? DynamicPlaylistResult.Available)?.playlist?.tracks?.firstOrNull()?.coverUrl
        ?: when (request) {
            is PlaylistRequest.Remote -> request.coverUrl
            is PlaylistRequest.Local -> localSongs.firstOrNull()?.toHyperSonaTrack()?.coverUrl
            is PlaylistRequest.Aggregate -> aggregateTracks.firstOrNull()?.track?.coverUrl
            else -> null
        }
    CompositionLocalProvider(LocalTeakBackdrop provides backdrop) {
            Box(Modifier.fillMaxSize().background(backgroundColor)) {
    AlertDialog(
        show = deleteTarget != null,
        onDismissRequest = {
            pendingDelete = null
            openSwipeTrackId = null
        },
        miuixTitle = if ((deleteTarget?.ids?.size ?: 0) > 1) "删除所选歌曲？" else "删除歌曲？",
        miuixSummary = deleteTarget?.let { target ->
            val playlistName = when (request) {
                is PlaylistRequest.Local -> localPlaylist?.name
                is PlaylistRequest.Remote -> request.title
                is PlaylistRequest.Aggregate -> aggregatePlaylist?.name
                is PlaylistRequest.Shortcut -> null
            }?.takeIf { it.isNotBlank() } ?: "当前歌单"
            val tail = when {
                isAggregate -> "不会影响平台原歌单。"
                isLocal -> "本地文件不会被删除。"
                else -> "此操作会同步到${provider?.let(::providerLabel).orEmpty()}账号。"
            }
            if (target.ids.size > 1) {
                "将从「$playlistName」移除 ${target.ids.size} 首歌曲，$tail"
            } else {
                val title = target.label?.takeIf { it.isNotBlank() } ?: "这首歌曲"
                "将从「$playlistName」移除「$title」，$tail"
            }
        }.orEmpty(),
        confirmButton = {
            TextButton(
                onClick = { confirmDelete() },
                enabled = deleteTarget != null,
                miuixText = "删除",
                destructive = true,
            ) { Text("删除") }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    pendingDelete = null
                    openSwipeTrackId = null
                },
                miuixText = "取消",
            ) { Text("取消") }
        },
    )

    val confirmDeletePlaylistName = when (request) {
        is PlaylistRequest.Aggregate -> aggregatePlaylist?.name
        is PlaylistRequest.Local -> localPlaylist?.name
        else -> null
    }?.takeIf { it.isNotBlank() } ?: "当前歌单"
    AlertDialog(
        show = confirmDeletePlaylist,
        onDismissRequest = { if (!deletingPlaylist) confirmDeletePlaylist = false },
        miuixTitle = "删除歌单？",
        miuixSummary = "确定删除「$confirmDeletePlaylistName」？" + if (isAggregate) {
            "聚合歌单及本地曲目记录会被删除，不影响任何平台账号中的在线歌单。"
        } else {
            "仅删除本地歌单，本地音频文件不会被删除。"
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (deletingPlaylist) return@TextButton
                    deletingPlaylist = true
                    scope.launch {
                        val removed = withContext(Dispatchers.IO) {
                            when (request) {
                                is PlaylistRequest.Aggregate -> aggregateStore.deletePlaylist(request.playlistId)
                                is PlaylistRequest.Local -> localStore.deletePlaylist(request.playlistId)
                                else -> false
                            }
                        }
                        deletingPlaylist = false
                        confirmDeletePlaylist = false
                        context.showToast(if (removed) "已删除歌单" else "歌单不存在或已删除")
                        (context as? android.app.Activity)?.finish()
                    }
                },
                enabled = !deletingPlaylist,
                miuixText = "删除",
                destructive = true,
            ) { Text("删除") }
        },
        dismissButton = {
            TextButton(
                onClick = { if (!deletingPlaylist) confirmDeletePlaylist = false },
                miuixText = "取消",
            ) { Text("取消") }
        },
    )

    if (!firstCover.isNullOrBlank()) {
        // Keep the full-screen blur outside the recorded backdrop layer: nested RenderEffect
        // blur + GraphicsLayer capture crashes some MediaTek/Dimensity GPU drivers.
        AsyncImage(
            model = firstCover,
            contentDescription = null,
            modifier = Modifier.fillMaxSize().blur(42.dp),
            contentScale = ContentScale.Crop,
        )
        Box(Modifier.fillMaxSize().background(MiuixTheme.colorScheme.background.copy(alpha = 0.76f)))
    }

    CompositionLocalProvider(LocalTeakBackdrop provides null) {
    Box(Modifier.fillMaxSize().layerBackdrop(backdrop)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TeakTopGlassButton(
                    onClick = {
                        if (editing) exitEdit() else (context as? android.app.Activity)?.finish()
                    },
                    modifier = Modifier.semantics {
                        contentDescription = if (editing) "退出编辑" else "返回歌单列表"
                    },
                ) {
                    AppGlyph(
                        if (editing) teakIcons.Close else teakIcons.ChevronBackward,
                        teakGlassGlyphColor(),
                        size = 20.dp,
                    )
                }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    TeakLargeTitle(pageTitle)
                    Text(pageSubtitle, color = MiuixTheme.colorScheme.onBackgroundVariant, fontSize = 12.sp)
                }
                if (editing) {
                    TeakSlotButton(
                        onClick = ::exitEdit,
                        minWidth = 1.dp,
                        minHeight = 36.dp,
                        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        AppGlyph(teakIcons.Ok, tint = LocalContentColor.current, size = 16.dp)
                        Spacer(Modifier.width(5.dp))
                        Text("完成", fontSize = 13.sp)
                    }
                } else if (request is PlaylistRequest.Aggregate && aggregatePlaylist != null) {
                    TeakSlotButton(
                        onClick = { aggregateExportLauncher.launch(aggregateExportName) },
                        minWidth = 1.dp,
                        minHeight = 36.dp,
                        insideMargin = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
                    ) {
                        AppGlyph(teakIcons.Download, tint = LocalContentColor.current, size = 16.dp)
                        Spacer(Modifier.width(5.dp))
                        Text("导出 JSON", fontSize = 13.sp, maxLines = 1)
                    }
                }
                if (!editing && (isLocal || isAggregate)) {
                    TeakTopGlassButton(
                        onClick = { confirmDeletePlaylist = true },
                        modifier = Modifier.semantics { contentDescription = "删除歌单" },
                    ) {
                        AppGlyph(teakIcons.Delete, teakGlassGlyphColor(), size = 20.dp)
                    }
                }
            }

            HomePullRefreshBox(
                refreshing = loading,
                topPadding = 8.dp,
                scrollToTop = {},
                onRefresh = { trigger++ },
                modifier = Modifier.fillMaxSize(),
            ) {
                when (val loaded = result) {
                    null -> PlaylistLoading()
                    DynamicPlaylistResult.NotConnected -> PlaylistLoginPrompt(
                        provider = provider,
                        onLogin = { provider?.let { navigateToLogin(context, it) } },
                        onRetry = { trigger++ },
                    )
                    DynamicPlaylistResult.NotImplemented -> PlaylistStatus("此平台暂未提供该歌单接口")
                    is DynamicPlaylistResult.Failed -> PlaylistFailure(loaded.message) { trigger++ }
                    is DynamicPlaylistResult.Available -> {
                        val tracks = loaded.playlist.tracks
                        val callbacks = PlaylistTrackCallbacks(
                            onPlay = { index ->
                                when {
                                    isAggregate -> playAggregateTracks(index)
                                    isLocal -> playLocalTracks(index)
                                    else -> playRemoteTracks(tracks, index)
                                }
                            },
                            onLongPress = { track ->
                                if (canEdit) {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    editing = true
                                    selectedSongIds = selectedSongIds + track.id
                                    openSwipeTrackId = null
                                } else if (canShare) {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    addToPlaylistTracks = listOf(track)
                                }
                            },
                            onToggleSelect = { track ->
                                if (editing) {
                                    selectedSongIds = if (track.id in selectedSongIds) {
                                        selectedSongIds - track.id
                                    } else {
                                        selectedSongIds + track.id
                                    }
                                }
                            },
                            onSwipeDelete = { track -> requestDeleteSingle(track) },
                            onSwipeOpenChange = { trackId, open ->
                                openSwipeTrackId = if (open) trackId else openSwipeTrackId.takeUnless { it == trackId }
                            },
                            onMore = { track ->
                                if (canShare) addToPlaylistTracks = listOf(track)
                            },
                        )
                        PlaylistTracks(
                            playlist = loaded.playlist,
                            coverUrl = firstCover,
                            editable = canEdit,
                            showMore = canShare,
                            editing = editing,
                            selectedIds = selectedSongIds,
                            openSwipeTrackId = openSwipeTrackId,
                            callbacks = callbacks,
                            onPlayAll = {
                                when {
                                    isAggregate -> playAggregateTracks(0)
                                    isLocal -> playLocalTracks(0)
                                    else -> playRemoteTracks(tracks, 0)
                                }
                            },
                            onAddSongs = if (isLocal) ({ localPicker.launch(arrayOf("audio/*")) }) else null,
                            addingSongs = loading,
                            providerLabels = if (isAggregate) aggregateTracks.map { providerLabel(it.provider) } else null,
                        )
                    }
                }
            }
        }
        }
        }

                val editableTracks = if (isLocal) {
                    localSongs.map { it.toHyperSonaTrack() }
                } else {
                    (result as? DynamicPlaylistResult.Available)?.playlist?.tracks.orEmpty()
                }
                val allSelected = editableTracks.isNotEmpty() && selectedSongIds.size >= editableTracks.size
                AnimatedVisibility(
                    visible = canEdit && editing,
                    enter = slideInVertically(animationSpec = tween(220)) { height -> height } + fadeIn(tween(180)),
                    exit = slideOutVertically(animationSpec = tween(180)) { height -> height } + fadeOut(tween(120)),
                    modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                        .padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                ) {
                    PlaylistEditBar(
                        selectedCount = selectedSongIds.size,
                        totalCount = editableTracks.size,
                        allSelected = allSelected,
                        showFavorite = canShare && !isLocal,
                        onToggleSelectAll = {
                            selectedSongIds = if (allSelected) emptySet() else editableTracks.mapTo(mutableSetOf()) { it.id }
                        },
                        onFavorite = {
                            val targets = editableTracks.filter { it.id in selectedSongIds }
                            if (targets.isNotEmpty()) addToPlaylistTracks = targets
                        },
                        onDelete = ::requestDeleteSelected,
                    )
                }

                MusicAddToPlaylistSheet(
                    visible = addToPlaylistTracks != null,
                    provider = provider,
                    tracks = addToPlaylistTracks,
                    onDismiss = { addToPlaylistTracks = null },
                )
            }
        }
    }

@Composable
private fun PlaylistTracks(
    playlist: DynamicPlaylist,
    coverUrl: String?,
    editable: Boolean,
    showMore: Boolean,
    editing: Boolean,
    selectedIds: Set<String>,
    openSwipeTrackId: String?,
    callbacks: PlaylistTrackCallbacks,
    onPlayAll: () -> Unit,
    onAddSongs: (() -> Unit)? = null,
    addingSongs: Boolean = false,
    providerLabels: List<String>? = null,
) {
    val tracks = playlist.tracks
    val trackKeys = remember(tracks) {
        val seen = mutableMapOf<String, Int>()
        tracks.map { track ->
            val count = seen.getOrDefault(track.id, 0)
            seen[track.id] = count + 1
            if (count == 0) track.id else "${track.id}#$count"
        }
    }
    val bottomPadding by animateDpAsState(
        targetValue = if (editing) 112.dp else 30.dp,
        animationSpec = tween(220),
        label = "playlist_bottom_padding",
    )
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "playlist_header") {
            PlaylistHeader(playlist, coverUrl, onPlayAll, onAddSongs, addingSongs, editing)
        }
        if (tracks.isEmpty()) {
            item(key = "playlist_empty") {
                PlaylistStatus(if (onAddSongs != null) "歌单暂无歌曲，点击「添加歌曲」从系统文件选择器导入" else "歌单暂无歌曲")
            }
        } else {
            item(key = "track_section") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 8.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (editing && editable) "编辑歌曲" else "歌曲",
                        color = MiuixTheme.colorScheme.onBackground,
                        fontSize = 16.sp,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        if (editing && editable) "已选 ${selectedIds.size}/${tracks.size}" else "${tracks.size} 首",
                        color = MiuixTheme.colorScheme.onBackgroundVariant,
                        fontSize = 12.sp,
                    )
                }
            }
            itemsIndexed(
                items = tracks,
                key = { index, _ -> trackKeys.getOrElse(index) { index.toString() } },
            ) { index, track ->
                val selected = editing && track.id in selectedIds
                PlaylistTrackRow(
                    index = index + 1,
                    track = track,
                    editable = editable,
                    editing = editing,
                    selected = selected,
                    swipeOpen = openSwipeTrackId == track.id,
                    showMore = showMore && !editing,
                    providerLabel = providerLabels?.getOrNull(index),
                    modifier = Modifier.animateItem(
                        fadeInSpec = tween(200),
                        placementSpec = spring(stiffness = Spring.StiffnessMediumLow),
                        fadeOutSpec = tween(160),
                    ),
                    onClick = {
                        if (openSwipeTrackId != null) {
                            callbacks.onSwipeOpenChange(openSwipeTrackId, false)
                            return@PlaylistTrackRow
                        }
                        if (editing) callbacks.onToggleSelect(track) else callbacks.onPlay(index)
                    },
                    onLongClick = { callbacks.onLongPress(track) },
                    onSwipeOpenChange = { open -> callbacks.onSwipeOpenChange(track.id, open) },
                    onDeleteClick = { callbacks.onSwipeDelete(track) },
                    onMoreClick = { callbacks.onMore(track) },
                )
            }
        }
    }
}

@Composable
private fun PlaylistHeader(
    playlist: DynamicPlaylist,
    coverUrl: String?,
    onPlayAll: () -> Unit,
    onAddSongs: (() -> Unit)?,
    addingSongs: Boolean,
    editing: Boolean,
) {
    val colors = MiuixTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(colors.surfaceContainer).padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val cover = coverUrl?.takeIf(String::isNotBlank) ?: playlist.tracks.firstOrNull()?.coverUrl
            if (!cover.isNullOrBlank()) {
                AsyncImage(
                    model = cover,
                    contentDescription = "${playlist.title}封面",
                    modifier = Modifier.size(104.dp).clip(RoundedCornerShape(18.dp)),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Box(
                    modifier = Modifier.size(104.dp).clip(RoundedCornerShape(18.dp))
                        .background(colors.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    AppGlyph(teakIcons.Playlist, tint = colors.onBackgroundVariant, size = 36.dp)
                }
            }
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text(
                    playlist.title,
                    color = colors.onBackground,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "${playlist.tracks.size} 首歌曲",
                    color = colors.onBackgroundVariant,
                    fontSize = 12.sp,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        if (onAddSongs != null) {
            AnimatedContent(
                targetState = editing,
                transitionSpec = {
                    (fadeIn(tween(180)) + slideInHorizontally { width -> width / 6 }) togetherWith
                        (fadeOut(tween(120)) + slideOutHorizontally { width -> -width / 6 })
                },
                label = "playlist_header_actions",
            ) { isEditing ->
                if (isEditing) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(42.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        AppGlyph(teakIcons.Delete, tint = colors.onBackgroundVariant, size = 16.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("点击歌曲勾选 · 左滑单曲删除", color = colors.onBackgroundVariant, fontSize = 12.sp)
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TeakSlotButton(
                            onClick = onPlayAll,
                            enabled = playlist.tracks.isNotEmpty(),
                            modifier = Modifier.weight(1f),
                        ) {
                            AppGlyph(teakIcons.Play, tint = LocalContentColor.current, size = 18.dp)
                            Spacer(Modifier.width(6.dp))
                            Text("播放全部", fontSize = 14.sp, maxLines = 1)
                        }
                        TeakSlotButton(
                            onClick = onAddSongs,
                            enabled = !addingSongs,
                            modifier = Modifier.weight(1f),
                        ) {
                            AppGlyph(teakIcons.Add, tint = LocalContentColor.current, size = 18.dp)
                            Spacer(Modifier.width(6.dp))
                            Text("添加歌曲", fontSize = 14.sp, maxLines = 1)
                        }
                    }
                }
            }
        } else {
            AnimatedContent(
                targetState = editing,
                transitionSpec = {
                    (fadeIn(tween(180)) + slideInHorizontally { width -> width / 6 }) togetherWith
                        (fadeOut(tween(120)) + slideOutHorizontally { width -> -width / 6 })
                },
                label = "playlist_header_remote_actions",
            ) { isEditing ->
                if (isEditing) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(42.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        AppGlyph(teakIcons.Playlist, tint = colors.onBackgroundVariant, size = 16.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("点击歌曲勾选 · 左滑删除 · 底部收藏/删除", color = colors.onBackgroundVariant, fontSize = 12.sp)
                    }
                } else {
                    TeakSlotButton(onClick = onPlayAll, enabled = playlist.tracks.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                        AppGlyph(teakIcons.Play, tint = LocalContentColor.current, size = 18.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("播放全部", fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlaylistTrackRow(
    index: Int,
    track: HyperSonaTrack,
    editable: Boolean,
    editing: Boolean,
    selected: Boolean,
    swipeOpen: Boolean,
    showMore: Boolean,
    providerLabel: String? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onSwipeOpenChange: (Boolean) -> Unit,
    onDeleteClick: () -> Unit,
    onMoreClick: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val selectedColor = lerp(colors.surfaceContainer, colors.primary, 0.12f)
    val background by animateColorAsState(
        targetValue = if (selected) selectedColor else colors.surfaceContainer,
        animationSpec = tween(180),
        label = "playlist_row_selection",
    )
    val rowContent: @Composable (Modifier) -> Unit = { rowModifier ->
        Row(
            modifier = rowModifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .background(background)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = onLongClick,
                )
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedContent(
                targetState = editing && editable,
                transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
                label = "playlist_row_leading",
            ) { showCheckbox ->
                if (showCheckbox) {
                    TeakCheckbox(
                        state = if (selected) ToggleableState.On else ToggleableState.Off,
                        onClick = null,
                        modifier = Modifier.width(34.dp),
                    )
                } else {
                    Text(
                        index.toString().padStart(2, '0'),
                        color = colors.onBackgroundVariant,
                        fontSize = 12.sp,
                        modifier = Modifier.width(34.dp),
                    )
                }
            }
            if (!track.coverUrl.isNullOrBlank()) {
                AsyncImage(
                    model = track.coverUrl,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Box(
                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    AppGlyph(teakIcons.Play, tint = colors.onBackgroundVariant, size = 20.dp)
                }
            }
            Column(Modifier.weight(1f).padding(start = 11.dp)) {
                Text(
                    track.title,
                    color = colors.onBackground,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOfNotNull(providerLabel, track.artist, track.album)
                        .filter(String::isNotBlank).joinToString(" · ").ifBlank { "未知歌手" },
                    color = colors.onBackgroundVariant,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
            if (showMore) {
                Box(
                    modifier = Modifier.size(36.dp).clip(CircleShape)
                        .clickable(onClick = onMoreClick),
                    contentAlignment = Alignment.Center,
                ) {
                    AppGlyph(teakIcons.More, tint = colors.onBackgroundVariant, size = 20.dp)
                }
            }
        }
    }
    if (editable) {
        SwipeRevealTrackRow(
            open = swipeOpen,
            modifier = modifier,
            onOpenChange = onSwipeOpenChange,
            onDeleteClick = onDeleteClick,
            content = rowContent,
        )
    } else {
        Box(modifier) { rowContent(Modifier) }
    }
}

@Composable
private fun SwipeRevealTrackRow(
    open: Boolean,
    onOpenChange: (Boolean) -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (Modifier) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val density = LocalDensity.current
    val actionWidth = 84.dp
    val actionWidthPx = with(density) { actionWidth.toPx() }
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val snapSpec = spring<Float>(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)
    LaunchedEffect(open) {
        val target = if (open) -actionWidthPx else 0f
        if (offset.value != target) offset.animateTo(target, snapSpec)
    }
    Box(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))) {
        Box(
            modifier = Modifier.matchParentSize().background(colors.error),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Column(
                modifier = Modifier.width(actionWidth).fillMaxHeight()
                    .clickable(enabled = open) { onDeleteClick() },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                AppGlyph(teakIcons.Delete, tint = colors.onError, size = 20.dp)
                Spacer(Modifier.height(3.dp))
                Text("删除", color = colors.onError, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }
        val dragState = rememberDraggableState { delta ->
            scope.launch {
                offset.snapTo((offset.value + delta).coerceIn(-actionWidthPx, 0f))
            }
        }
        Box(
            modifier = Modifier.fillMaxWidth()
                .offset { IntOffset(offset.value.roundToInt(), 0) }
                .draggable(
                    state = dragState,
                    orientation = Orientation.Horizontal,
                    onDragStopped = { velocity ->
                        val shouldOpen = offset.value < -actionWidthPx * 0.42f || velocity < -1400f
                        onOpenChange(shouldOpen)
                        scope.launch {
                            offset.animateTo(if (shouldOpen) -actionWidthPx else 0f, snapSpec)
                        }
                    },
                ),
        ) {
            content(Modifier)
        }
    }
}

@Composable
private fun PlaylistEditBar(
    selectedCount: Int,
    totalCount: Int,
    allSelected: Boolean,
    showFavorite: Boolean,
    onToggleSelectAll: () -> Unit,
    onFavorite: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    TeakGlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.clip(RoundedCornerShape(16.dp))
                    .clickable(enabled = totalCount > 0, onClick = onToggleSelectAll)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TeakCheckbox(
                    state = if (allSelected) ToggleableState.On else ToggleableState.Off,
                    onClick = null,
                )
                Spacer(Modifier.width(4.dp))
                Text("全选", color = colors.onBackground, fontSize = 13.sp)
            }
            Spacer(Modifier.weight(1f))
            Text("已选 $selectedCount 首", color = colors.onBackgroundVariant, fontSize = 13.sp)
            Spacer(Modifier.width(8.dp))
            if (showFavorite) {
                TeakSlotButton(
                    onClick = onFavorite,
                    enabled = selectedCount > 0,
                    minWidth = 1.dp,
                    minHeight = 40.dp,
                    insideMargin = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    AppGlyph(teakIcons.Playlist, tint = LocalContentColor.current, size = 17.dp)
                    Spacer(Modifier.width(5.dp))
                    Text("收藏", fontSize = 14.sp, maxLines = 1)
                }
                Spacer(Modifier.width(8.dp))
            }
            TeakSlotButton(
                onClick = onDelete,
                enabled = selectedCount > 0,
                minWidth = 1.dp,
                minHeight = 40.dp,
                insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                colors = ButtonDefaults.buttonColors(
                    color = colors.error,
                    disabledColor = colors.error.copy(alpha = 0.35f),
                    contentColor = colors.onError,
                    disabledContentColor = colors.onError.copy(alpha = 0.6f),
                ),
            ) {
                AppGlyph(teakIcons.Delete, tint = LocalContentColor.current, size = 17.dp)
                Spacer(Modifier.width(6.dp))
                Text("删除", fontSize = 14.sp, maxLines = 1)
            }
        }
    }
}

@Composable
private fun PlaylistLoading() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        TeakLoadingIndicator(label = "正在读取歌单…")
    }
}

@Composable
private fun PlaylistStatus(text: String) {
    Box(Modifier.fillMaxSize().padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
        Text(
            text = text,
            color = MiuixTheme.colorScheme.onBackgroundVariant,
            fontSize = 14.sp,
            lineHeight = 21.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
private fun PlaylistFailure(message: String, onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AppGlyph(teakIcons.Playlist, tint = MiuixTheme.colorScheme.onBackgroundVariant, size = 40.dp)
        Spacer(Modifier.height(10.dp))
        Text(
            message,
            color = MiuixTheme.colorScheme.onBackgroundVariant,
            fontSize = 14.sp,
            lineHeight = 21.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.height(14.dp))
        TeakSlotButton(onClick = onRetry) {
            AppGlyph(teakIcons.Refresh, tint = LocalContentColor.current, size = 18.dp)
            Spacer(Modifier.width(6.dp))
            Text("重新加载", fontSize = 14.sp)
        }
    }
}

@Composable
private fun PlaylistLoginPrompt(provider: HyperSonaProvider?, onLogin: () -> Unit, onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AppGlyph(teakIcons.Playlist, tint = MiuixTheme.colorScheme.onBackgroundVariant, size = 40.dp)
        Spacer(Modifier.height(10.dp))
        Text(
            text = "请先登录${provider?.let(::providerLabel).orEmpty()}账号",
            color = MiuixTheme.colorScheme.onBackgroundVariant,
            fontSize = 14.sp,
            lineHeight = 21.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (provider != null) {
                TeakSlotButton(onClick = onLogin) {
                    AppGlyph(teakIcons.ContactsCircle, tint = LocalContentColor.current, size = 18.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("去登录", fontSize = 14.sp)
                }
            }
            TeakSlotButton(onClick = onRetry) {
                AppGlyph(teakIcons.Refresh, tint = LocalContentColor.current, size = 18.dp)
                Spacer(Modifier.width(6.dp))
                Text("刷新", fontSize = 14.sp)
            }
        }
    }
}

private fun playlistTitle(kind: DynamicPlaylistKind): String = when (kind) {
    DynamicPlaylistKind.RANKING -> "排行榜"
    DynamicPlaylistKind.RADAR_RECOMMENDATION -> "雷达推荐"
    DynamicPlaylistKind.DAILY_RECOMMENDATION -> "每日推荐"
    DynamicPlaylistKind.LIKED_SONGS -> "我喜欢"
    DynamicPlaylistKind.HEART_RADIO -> "红心电台"
}

private fun providerLabel(provider: HyperSonaProvider): String = when (provider) {
    HyperSonaProvider.KUGOU -> "酷狗音乐"
    HyperSonaProvider.NETEASE -> "网易云音乐"
    HyperSonaProvider.QQ -> "QQ音乐"
}
