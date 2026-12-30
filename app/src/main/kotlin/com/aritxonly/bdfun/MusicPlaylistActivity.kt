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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.scrollBy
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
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
import androidx.compose.ui.zIndex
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
import com.aritxonly.bdfun.account.PlaylistArrangement
import com.aritxonly.bdfun.account.PlaylistArrangementStore
import com.aritxonly.bdfun.account.PlaylistBatch
import com.aritxonly.bdfun.account.PlaylistSortMode
import com.aritxonly.bdfun.account.PlaylistTrackRemovalResult
import com.aritxonly.bdfun.account.ResolvedPlaylistBatch
import com.aritxonly.bdfun.account.aggregatePlaylistAddedAt
import com.aritxonly.bdfun.account.arrangePlaylistTracks
import com.aritxonly.bdfun.account.ensurePlaylistBatchCustom
import com.aritxonly.bdfun.account.localPlaylistAddedAt
import com.aritxonly.bdfun.account.mergePlaylistBatchWithPrevious
import com.aritxonly.bdfun.account.movePlaylistBatch
import com.aritxonly.bdfun.account.movePlaylistTrackInBatchBy
import com.aritxonly.bdfun.account.playLocalSongs
import com.aritxonly.bdfun.account.reconcilePlaylistArrangement
import com.aritxonly.bdfun.account.renamePlaylistBatch
import com.aritxonly.bdfun.account.resetPlaylistArrangement
import com.aritxonly.bdfun.account.resolvePlaylistBatches
import com.aritxonly.bdfun.account.setPlaylistAllBatchesMode
import com.aritxonly.bdfun.account.setPlaylistBatchMode
import com.aritxonly.bdfun.account.splitPlaylistBatch
import com.aritxonly.bdfun.account.toHyperSonaTrack
import com.aritxonly.bdfun.presentation.common.pullrefresh.HomePullRefreshBox
import com.aritxonly.bdfun.setSessionContent as setContent
import com.aritxonly.bdfun.ui.MusicAddToPlaylistSheet
import com.aritxonly.bdfun.ui.PlaylistBatchHeader
import com.aritxonly.bdfun.ui.PlaylistBatchHeaderActions
import com.aritxonly.bdfun.ui.PlaylistBatchHeaderHeight
import com.aritxonly.bdfun.ui.PlaylistBatchModeSheet
import com.aritxonly.bdfun.ui.PlaylistBatchRail
import com.aritxonly.bdfun.ui.PlaylistBatchRenameSheet
import com.aritxonly.bdfun.ui.PlaylistSortSheet
import com.aritxonly.bdfun.ui.PlaylistSplitPointHeight
import com.aritxonly.bdfun.ui.PlaylistSplitPointRow
import com.aritxonly.bdfun.ui.TeakBareTheme
import com.aritxonly.bdfun.ui.showToast
import com.aritxonly.bdfun.ui.uiLabel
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.LocalContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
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

private data class PlaylistTracksUi(
    val editable: Boolean,
    val showMore: Boolean,
    val editing: Boolean,
    val batchEditing: Boolean,
    val arrangementEnabled: Boolean,
    val selectedIds: Set<String>,
    val openSwipeTrackId: String?,
    val addingSongs: Boolean,
    val providerLabels: Map<String, String>?,
)

private data class PlaylistSectionActions(
    val onPlayAll: () -> Unit,
    val onAddSongs: (() -> Unit)?,
    val onOpenSort: () -> Unit,
)

private data class PlaylistBatchEditorCallbacks(
    val onRename: (String) -> Unit,
    val onEditMode: (String) -> Unit,
    val onMergePrevious: (String) -> Unit,
    val onSelectBatch: (String) -> Unit,
    val onMoveBatchTo: (String, Int) -> Unit,
    val onMoveBatchStep: (String, Int) -> Unit,
    val onMoveTrackBy: (String, String, Int) -> Unit,
    val onBeginTrackDrag: (String) -> Unit,
    val onSplit: (String, Int) -> Unit,
)

private data class PlaylistTrackDrag(
    val batchId: String,
    val onBegin: () -> Unit,
    val onMoveBy: (Int) -> Unit,
)

private fun playlistArrangementStorageKey(request: PlaylistRequest): String = when (request) {
    is PlaylistRequest.Shortcut -> "shortcut:${request.provider.name}:${request.kind.name}"
    is PlaylistRequest.Remote -> listOf(
        "remote",
        request.provider.name,
        request.playlistId,
        request.listId.orEmpty(),
        request.collectionId.orEmpty(),
    ).joinToString(":")
    is PlaylistRequest.Local -> "local:${request.playlistId}"
    is PlaylistRequest.Aggregate -> "aggregate:${request.playlistId}"
}

/** Daily/radar/ranking/heart-radio are live platform feeds; sorting management does not apply. */
private fun supportsPlaylistArrangement(request: PlaylistRequest): Boolean =
    request !is PlaylistRequest.Shortcut || request.kind == DynamicPlaylistKind.LIKED_SONGS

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
    val arrangementStore = remember { PlaylistArrangementStore(context.applicationContext) }
    val arrangementKey = remember(request) { playlistArrangementStorageKey(request) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val isLocal = request is PlaylistRequest.Local
    val isAggregate = request is PlaylistRequest.Aggregate
    val arrangementEnabled = remember(request) { supportsPlaylistArrangement(request) }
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
    var arrangement by remember(request) { mutableStateOf(PlaylistArrangement()) }
    var sortSheetVisible by remember(request) { mutableStateOf(false) }
    var batchEditing by remember(request) { mutableStateOf(false) }
    var renameBatchId by remember(request) { mutableStateOf<String?>(null) }
    var batchModeTargetId by remember(request) { mutableStateOf<String?>(null) }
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

    fun exitBatchEditing() {
        batchEditing = false
        renameBatchId = null
        batchModeTargetId = null
    }

    fun updateArrangement(next: PlaylistArrangement) {
        arrangement = next
        arrangementStore.save(arrangementKey, next)
    }

    fun reconcileTracks(
        tracks: List<HyperSonaTrack>,
        fallbackAddedAt: Map<String, Long> = emptyMap(),
    ) {
        val stored = arrangementStore.load(arrangementKey)
        val next = reconcilePlaylistArrangement(
            stored = stored,
            tracks = tracks,
            fallbackAddedAt = fallbackAddedAt,
            nowMs = System.currentTimeMillis(),
        )
        if (next != stored) arrangementStore.save(arrangementKey, next)
        arrangement = next
    }

    BackHandler(enabled = editing || batchEditing) {
        if (editing) exitEdit() else exitBatchEditing()
    }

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
        var arrangementTracks: List<HyperSonaTrack>? = null
        var arrangementFallback: Map<String, Long> = emptyMap()
        when (request) {
            is PlaylistRequest.Shortcut -> {
                val loaded = withContext(Dispatchers.IO) {
                    backend?.homePlaylist(request.provider, request.kind)
                        ?: DynamicPlaylistResult.Failed("账号服务暂时不可用")
                }
                result = loaded
                if (loaded is DynamicPlaylistResult.Available) arrangementTracks = loaded.playlist.tracks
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
                if (loaded is DynamicPlaylistResult.Available) arrangementTracks = loaded.playlist.tracks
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
                    val addedAt = if (playlist == null) emptyMap() else localPlaylistAddedAt(playlist, songs)
                    Triple(playlist, songs, addedAt)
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
                if (playlist != null) {
                    arrangementTracks = songs.map { it.toHyperSonaTrack() }
                    arrangementFallback = loaded.third
                }
            }
            is PlaylistRequest.Aggregate -> {
                val loaded = withContext(Dispatchers.IO) {
                    val playlist = aggregateStore.playlist(request.playlistId)
                    val tracks = playlist?.tracks.orEmpty()
                    val addedAt = if (playlist == null) emptyMap() else aggregatePlaylistAddedAt(playlist, tracks)
                    Triple(playlist, tracks, addedAt)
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
                if (playlist != null) {
                    arrangementTracks = tracks.map { it.track }
                    arrangementFallback = loaded.third
                }
            }
        }
        val tracksForArrangement = arrangementTracks
        if (arrangementEnabled && tracksForArrangement != null) {
            val next = withContext(Dispatchers.IO) {
                val stored = arrangementStore.load(arrangementKey)
                val reconciled = reconcilePlaylistArrangement(
                    stored = stored,
                    tracks = tracksForArrangement,
                    fallbackAddedAt = arrangementFallback,
                    nowMs = System.currentTimeMillis(),
                )
                if (reconciled != stored) arrangementStore.save(arrangementKey, reconciled)
                reconciled
            }
            arrangement = next
        } else if (!arrangementEnabled) {
            arrangement = PlaylistArrangement()
            withContext(Dispatchers.IO) { arrangementStore.delete(arrangementKey) }
        }
        loading = false
    }

    val sourceTracks = when {
        isLocal -> localSongs.map { it.toHyperSonaTrack() }
        isAggregate -> aggregateTracks.map { it.track }
        else -> (result as? DynamicPlaylistResult.Available)?.playlist?.tracks.orEmpty()
    }
    val displayedTracks = remember(sourceTracks, arrangement, arrangementEnabled) {
        if (arrangementEnabled) arrangePlaylistTracks(sourceTracks, arrangement) else sourceTracks
    }
    val orderedLocalSongs = remember(displayedTracks, localSongs) {
        val byId = localSongs.associateBy { it.id }
        displayedTracks.mapNotNull { byId[it.id] }
    }
    val orderedAggregateTracks = remember(displayedTracks, aggregateTracks) {
        val byId = aggregateTracks.associateBy { it.track.id }
        displayedTracks.mapNotNull { byId[it.id] }
    }
    val aggregateProviderLabels = remember(isAggregate, displayedTracks, aggregateTracks) {
        if (!isAggregate) return@remember null
        val byId = aggregateTracks.associateBy { it.track.id }
        displayedTracks.associate { track ->
            track.id to providerLabel(byId[track.id]?.provider ?: HyperSonaProvider.KUGOU)
        }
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
        if (orderedLocalSongs.isEmpty()) return
        scope.launch {
            val ok = playLocalSongs(context, orderedLocalSongs, startIndex)
            if (ok) context.startActivity(Intent(context, MusicPlayerActivity::class.java))
            else context.showToast("无法播放本地歌曲")
        }
    }

    fun playAggregateTracks(startIndex: Int) {
        if (orderedAggregateTracks.isEmpty()) return
        val queue = orderedAggregateTracks.map { entry -> MusicQueueItem(entry.provider, entry.track, url = "") }
        val requestedKey = orderedAggregateTracks.getOrNull(startIndex)?.key
        val queueIndex = orderedAggregateTracks.indexOfFirst { it.key == requestedKey }.coerceAtLeast(0)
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
                    reconcileTracks(
                        songs.map { it.toHyperSonaTrack() },
                        playlist?.let { localPlaylistAddedAt(it, songs) }.orEmpty(),
                    )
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
                    reconcileTracks(
                        tracks.map { it.track },
                        playlist?.let { aggregatePlaylistAddedAt(it, tracks) }.orEmpty(),
                    )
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
                            reconcileTracks(remaining)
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
        batchEditing -> "分批管理 · 拖动排序"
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
                            val ok = when (request) {
                                is PlaylistRequest.Aggregate -> aggregateStore.deletePlaylist(request.playlistId)
                                is PlaylistRequest.Local -> localStore.deletePlaylist(request.playlistId)
                                else -> false
                            }
                            if (ok) arrangementStore.delete(arrangementKey)
                            ok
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
                        when {
                            editing -> exitEdit()
                            batchEditing -> exitBatchEditing()
                            else -> (context as? android.app.Activity)?.finish()
                        }
                    },
                    modifier = Modifier.semantics {
                        contentDescription = when {
                            editing -> "退出编辑"
                            batchEditing -> "退出分批管理"
                            else -> "返回歌单列表"
                        }
                    },
                ) {
                    AppGlyph(
                        if (editing || batchEditing) teakIcons.Close else teakIcons.ChevronBackward,
                        teakGlassGlyphColor(),
                        size = 20.dp,
                    )
                }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    TeakLargeTitle(pageTitle)
                    AnimatedContent(
                        targetState = pageSubtitle,
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                        label = "playlist_subtitle",
                    ) { subtitle ->
                        Text(subtitle, color = MiuixTheme.colorScheme.onBackgroundVariant, fontSize = 12.sp)
                    }
                }
                if (editing || batchEditing) {
                    TeakSlotButton(
                        onClick = { if (editing) exitEdit() else exitBatchEditing() },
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
                if (!editing && !batchEditing && (isLocal || isAggregate)) {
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
                        val callbacks = PlaylistTrackCallbacks(
                            onPlay = { index ->
                                when {
                                    isAggregate -> playAggregateTracks(index)
                                    isLocal -> playLocalTracks(index)
                                    else -> playRemoteTracks(displayedTracks, index)
                                }
                            },
                            onLongPress = { track ->
                                if (batchEditing) {
                                    // Batch editing owns row gestures; long press is ignored there.
                                } else if (canEdit) {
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
                            playlist = loaded.playlist.copy(tracks = displayedTracks),
                            coverUrl = firstCover,
                            ui = PlaylistTracksUi(
                                editable = canEdit,
                                showMore = canShare,
                                editing = editing,
                                batchEditing = batchEditing && arrangementEnabled,
                                arrangementEnabled = arrangementEnabled,
                                selectedIds = selectedSongIds,
                                openSwipeTrackId = openSwipeTrackId,
                                addingSongs = loading,
                                providerLabels = aggregateProviderLabels,
                            ),
                            arrangement = arrangement,
                            callbacks = callbacks,
                            sectionActions = PlaylistSectionActions(
                                onPlayAll = {
                                    when {
                                        isAggregate -> playAggregateTracks(0)
                                        isLocal -> playLocalTracks(0)
                                        else -> playRemoteTracks(displayedTracks, 0)
                                    }
                                },
                                onAddSongs = if (isLocal) ({ localPicker.launch(arrayOf("audio/*")) }) else null,
                                onOpenSort = { sortSheetVisible = true },
                            ),
                            batchActions = PlaylistBatchEditorCallbacks(
                                onRename = { renameBatchId = it },
                                onEditMode = { batchModeTargetId = it },
                                onMergePrevious = { batchId ->
                                    updateArrangement(mergePlaylistBatchWithPrevious(arrangement, batchId, sourceTracks))
                                },
                                onSelectBatch = { batchId ->
                                    val keys = arrangement.batches
                                        .firstOrNull { it.id == batchId }
                                        ?.trackKeys
                                        .orEmpty()
                                        .toSet()
                                    val selected = sourceTracks
                                        .filter { it.id in keys }
                                        .mapTo(mutableSetOf()) { it.id }
                                    batchEditing = false
                                    renameBatchId = null
                                    batchModeTargetId = null
                                    sortSheetVisible = false
                                    editing = true
                                    selectedSongIds = selected
                                    openSwipeTrackId = null
                                    pendingDelete = null
                                },
                                onMoveBatchTo = { batchId, targetIndex ->
                                    val index = arrangement.batches.indexOfFirst { it.id == batchId }
                                    if (index >= 0 && targetIndex in arrangement.batches.indices && index != targetIndex) {
                                        updateArrangement(movePlaylistBatch(arrangement, index, targetIndex))
                                    }
                                },
                                onMoveBatchStep = { batchId, direction ->
                                    val index = arrangement.batches.indexOfFirst { it.id == batchId }
                                    val target = index + direction
                                    if (index >= 0 && target in arrangement.batches.indices) {
                                        updateArrangement(movePlaylistBatch(arrangement, index, target))
                                    }
                                },
                                onMoveTrackBy = { batchId, trackId, direction ->
                                    updateArrangement(
                                        movePlaylistTrackInBatchBy(arrangement, batchId, trackId, direction, sourceTracks),
                                    )
                                },
                                onBeginTrackDrag = { batchId ->
                                    updateArrangement(ensurePlaylistBatchCustom(arrangement, batchId, sourceTracks))
                                },
                                onSplit = { batchId, boundary ->
                                    updateArrangement(splitPlaylistBatch(arrangement, batchId, boundary, sourceTracks))
                                },
                            ),
                        )
                    }
                }
            }
        }
        }
        }

                val editableTracks = displayedTracks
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
                        onSelectAll = {
                            selectedSongIds = editableTracks.mapTo(mutableSetOf()) { it.id }
                        },
                        onSelectNone = { selectedSongIds = emptySet() },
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
                PlaylistSortSheet(
                    visible = sortSheetVisible,
                    arrangement = arrangement,
                    trackCount = sourceTracks.size,
                    onDismiss = { sortSheetVisible = false },
                    onSelectAllMode = { mode ->
                        updateArrangement(setPlaylistAllBatchesMode(arrangement, mode, sourceTracks))
                    },
                    onEnterBatchEditing = {
                        sortSheetVisible = false
                        exitEdit()
                        batchEditing = true
                    },
                    onReset = {
                        updateArrangement(resetPlaylistArrangement(sourceTracks, arrangement))
                        context.showToast("已恢复默认排序与分批")
                    },
                )
                val batchModeTarget = arrangement.batches.firstOrNull { it.id == batchModeTargetId }
                PlaylistBatchModeSheet(
                    visible = batchModeTarget != null,
                    batchName = batchModeTarget?.name.orEmpty(),
                    selectedMode = batchModeTarget?.mode ?: PlaylistSortMode.CUSTOM,
                    onDismiss = { batchModeTargetId = null },
                    onSelect = { mode ->
                        batchModeTargetId?.let { id ->
                            updateArrangement(setPlaylistBatchMode(arrangement, id, mode, sourceTracks))
                            batchModeTargetId = null
                        }
                    },
                )
                val renameTarget = arrangement.batches.firstOrNull { it.id == renameBatchId }
                PlaylistBatchRenameSheet(
                    visible = renameTarget != null,
                    initialName = renameTarget?.name.orEmpty(),
                    onDismiss = { renameBatchId = null },
                    onSave = { name ->
                        renameBatchId?.let { id ->
                            updateArrangement(renamePlaylistBatch(arrangement, id, name))
                            renameBatchId = null
                        }
                    },
                )
            }
        }
    }

@Composable
private fun PlaylistTracks(
    playlist: DynamicPlaylist,
    coverUrl: String?,
    ui: PlaylistTracksUi,
    arrangement: PlaylistArrangement,
    callbacks: PlaylistTrackCallbacks,
    sectionActions: PlaylistSectionActions,
    batchActions: PlaylistBatchEditorCallbacks,
) {
    val tracks = playlist.tracks
    val batches = remember(tracks, arrangement) { resolvePlaylistBatches(tracks, arrangement) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val gapPx = with(density) { 8.dp.toPx() }
    val songHeightPx = with(density) { 66.dp.toPx() }
    val headerHeightPx = with(density) { PlaylistBatchHeaderHeight.toPx() }
    val splitHeightPx = with(density) { PlaylistSplitPointHeight.toPx() }
    val edgeZonePx = with(density) { 48.dp.toPx() }
    val minScrollStepPx = with(density) { 8.dp.toPx() }
    val maxScrollStepPx = with(density) { 22.dp.toPx() }
    var draggingBatchId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var dragPointerRootY by remember { mutableFloatStateOf(0f) }
    var dragTargetIndex by remember { mutableIntStateOf(0) }
    var railSelectedBatchId by remember { mutableStateOf<String?>(null) }
    var railFrozenDistances by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var listTopRoot by remember { mutableFloatStateOf(0f) }
    var listHeightPx by remember { mutableFloatStateOf(0f) }
    var autoScrollJob by remember { mutableStateOf<Job?>(null) }

    DisposableEffect(Unit) {
        onDispose { autoScrollJob?.cancel() }
    }

    fun batchContentHeight(entry: ResolvedPlaylistBatch): Float {
        val count = entry.tracks.size
        val splitCount = (count - 1).coerceAtLeast(0)
        val itemCount = 1 + count + splitCount
        return headerHeightPx + count * songHeightPx + splitCount * splitHeightPx + (itemCount - 1) * gapPx
    }

    fun dropTargetIndex(
        entries: List<ResolvedPlaylistBatch>,
        fromIndex: Int,
        offset: Float,
    ): Int {
        if (entries.isEmpty()) return 0
        val heights = entries.map(::batchContentHeight)
        var startOffset = 0f
        for (index in 0 until fromIndex) startOffset += heights[index] + gapPx
        var cursor = 0f
        var target = 0
        val visualTop = startOffset + offset
        entries.forEachIndexed { index, _ ->
            if (index != fromIndex) {
                val center = cursor + heights[index] / 2f
                if (center < visualTop) target++
                cursor += heights[index] + gapPx
            }
        }
        return target.coerceIn(0, entries.size - 1)
    }

    fun updateDragTarget(newTarget: Int) {
        val previous = dragTargetIndex
        if (newTarget == previous) return
        dragTargetIndex = newTarget
        val steps = abs(newTarget - previous).coerceIn(1, 4)
        repeat(steps) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    fun refreshDragTarget() {
        val draggedId = draggingBatchId ?: return
        val entries = resolvePlaylistBatches(playlist.tracks, arrangement)
        val fromIndex = entries.indexOfFirst { it.batch.id == draggedId }
        if (fromIndex >= 0) updateDragTarget(dropTargetIndex(entries, fromIndex, dragOffset))
    }

    fun startAutoScroll() {
        autoScrollJob?.cancel()
        autoScrollJob = scope.launch {
            while (isActive && draggingBatchId != null) {
                val pointer = dragPointerRootY
                val overTop = (listTopRoot + edgeZonePx) - pointer
                val overBottom = pointer - (listTopRoot + listHeightPx - edgeZonePx)
                val step = when {
                    overTop > 0f -> -minOf(maxScrollStepPx, minScrollStepPx + overTop * 0.25f)
                    overBottom > 0f -> minOf(maxScrollStepPx, minScrollStepPx + overBottom * 0.25f)
                    else -> 0f
                }
                if (step != 0f) {
                    val consumed = listState.scrollBy(step)
                    if (consumed != 0f) {
                        dragOffset += consumed
                        refreshDragTarget()
                    }
                }
                withFrameNanos { }
            }
        }
    }

    fun startBatchDrag(batchId: String, pointerRootY: Float) {
        railSelectedBatchId = null
        railFrozenDistances = emptyMap()
        val entries = resolvePlaylistBatches(playlist.tracks, arrangement)
        dragTargetIndex = entries.indexOfFirst { it.batch.id == batchId }.coerceAtLeast(0)
        draggingBatchId = batchId
        dragOffset = 0f
        dragPointerRootY = pointerRootY
        startAutoScroll()
    }

    fun updateBatchDrag(deltaY: Float) {
        if (draggingBatchId == null) return
        dragOffset += deltaY
        dragPointerRootY += deltaY
        refreshDragTarget()
    }

    fun finishBatchDrag() {
        val draggedId = draggingBatchId
        autoScrollJob?.cancel()
        autoScrollJob = null
        if (draggedId != null) {
            val entries = resolvePlaylistBatches(playlist.tracks, arrangement)
            val fromIndex = entries.indexOfFirst { it.batch.id == draggedId }
            if (fromIndex >= 0) {
                val targetIndex = dropTargetIndex(entries, fromIndex, dragOffset)
                if (targetIndex != fromIndex) {
                    batchActions.onMoveBatchTo(draggedId, targetIndex)
                }
            }
        }
        draggingBatchId = null
        dragOffset = 0f
        dragPointerRootY = 0f
        dragTargetIndex = 0
    }

    val headerShown = ui.batchEditing || batches.size > 1
    val batchHeaderItemIndices = remember(batches, ui.batchEditing) {
        buildList {
            if (headerShown) {
                var cursor = 2
                batches.forEach { entry ->
                    add(cursor)
                    cursor += 1
                    cursor += entry.tracks.size
                    if (ui.batchEditing) cursor += (entry.tracks.size - 1).coerceAtLeast(0)
                }
            }
        }
    }
    val scrollActiveIndex = if (batchHeaderItemIndices.isEmpty()) {
        0
    } else {
        val first = listState.firstVisibleItemIndex
        batchHeaderItemIndices.indexOfLast { it <= first }.coerceAtLeast(0)
    }
    val railBaseActiveIndex = if (draggingBatchId != null) dragTargetIndex else scrollActiveIndex
    val railSelectedIndex = railSelectedBatchId?.let { id ->
        batches.indexOfFirst { it.batch.id == id }.takeIf { it >= 0 }
    }
    val railLengthIndex = railSelectedIndex ?: railBaseActiveIndex
    val railSelectedName = railSelectedBatchId?.let { id ->
        batches.firstOrNull { it.batch.id == id }?.batch?.name
    }
    val railLabelName = railSelectedName ?: draggingBatchId?.let { id ->
        batches.firstOrNull { it.batch.id == id }?.batch?.name
    }
    val railFrozen = if (railSelectedBatchId != null) railFrozenDistances else null
    val showRail = ui.arrangementEnabled && tracks.isNotEmpty() && (ui.batchEditing || batches.size > 1)
    val contentEndPadding by animateDpAsState(
        targetValue = if (showRail) 46.dp else 16.dp,
        animationSpec = tween(220),
        label = "playlist_content_end",
    )
    val bottomPadding by animateDpAsState(
        targetValue = if (ui.editing || ui.batchEditing) 136.dp else 30.dp,
        animationSpec = tween(220),
        label = "playlist_bottom_padding",
    )
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().onGloballyPositioned { coordinates ->
                listTopRoot = coordinates.positionInRoot().y
                listHeightPx = coordinates.size.height.toFloat()
            },
            contentPadding = PaddingValues(
                start = 16.dp,
                end = contentEndPadding,
                top = 4.dp,
                bottom = bottomPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "playlist_header") {
                PlaylistHeader(
                    playlist = playlist,
                    coverUrl = coverUrl,
                    onPlayAll = sectionActions.onPlayAll,
                    onAddSongs = sectionActions.onAddSongs,
                    addingSongs = ui.addingSongs,
                    editing = ui.editing,
                    batchEditing = ui.batchEditing,
                )
            }
            if (tracks.isEmpty()) {
                item(key = "playlist_empty") {
                    PlaylistStatus(if (sectionActions.onAddSongs != null) "歌单暂无歌曲，点击「添加歌曲」从系统文件选择器导入" else "歌单暂无歌曲")
                }
            } else {
                item(key = "track_section") {
                    PlaylistTracksSectionHeader(
                        ui = ui,
                        arrangement = arrangement,
                        batchCount = batches.size,
                        trackCount = tracks.size,
                        onOpenSort = sectionActions.onOpenSort,
                    )
                }
                batches.forEachIndexed { batchIndex, resolved ->
                    val dragged = draggingBatchId == resolved.batch.id
                    if (ui.batchEditing || batches.size > 1) {
                        item(key = "batch_header_${resolved.batch.id}") {
                            PlaylistBatchHeader(
                                batch = resolved.batch,
                                batchIndex = batchIndex,
                                trackCount = resolved.tracks.size,
                                actions = PlaylistBatchHeaderActions(
                                    onRename = { batchActions.onRename(resolved.batch.id) },
                                    onEditMode = { batchActions.onEditMode(resolved.batch.id) },
                                    onMergePrevious = { batchActions.onMergePrevious(resolved.batch.id) },
                                    onSelectAll = { batchActions.onSelectBatch(resolved.batch.id) },
                                    onDragStart = { pointerRootY -> startBatchDrag(resolved.batch.id, pointerRootY) },
                                    onDrag = { deltaY -> updateBatchDrag(deltaY) },
                                    onDragEnd = { finishBatchDrag() },
                                ),
                                managing = ui.batchEditing,
                                dragging = dragged,
                                selectable = ui.editable,
                                modifier = Modifier.animateItem(
                                    fadeInSpec = tween(200),
                                    placementSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                    fadeOutSpec = tween(160),
                                ).graphicsLayer {
                                    translationY = if (draggingBatchId == resolved.batch.id) dragOffset else 0f
                                }.zIndex(if (dragged) 1f else 0f),
                            )
                        }
                    }
                    resolved.tracks.forEachIndexed { trackIndex, track ->
                        val globalIndex = resolved.startIndex + trackIndex
                        val selected = ui.editing && track.id in ui.selectedIds
                        item(key = "track:${resolved.batch.id}:${track.id}") {
                            PlaylistTrackRow(
                                index = globalIndex + 1,
                                track = track,
                                editable = ui.editable && !ui.batchEditing,
                                editing = ui.editing,
                                selected = selected,
                                swipeOpen = !ui.batchEditing && ui.openSwipeTrackId == track.id,
                                showMore = ui.showMore && !ui.editing && !ui.batchEditing,
                                providerLabel = ui.providerLabels?.get(track.id),
                                drag = if (ui.batchEditing) {
                                    PlaylistTrackDrag(
                                        batchId = resolved.batch.id,
                                        onBegin = { batchActions.onBeginTrackDrag(resolved.batch.id) },
                                        onMoveBy = { direction ->
                                            batchActions.onMoveTrackBy(resolved.batch.id, track.id, direction)
                                        },
                                    )
                                } else null,
                                modifier = Modifier.animateItem(
                                    fadeInSpec = tween(200),
                                    placementSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                    fadeOutSpec = tween(160),
                                ).graphicsLayer {
                                    translationY = if (draggingBatchId == resolved.batch.id) dragOffset else 0f
                                }.zIndex(if (dragged) 1f else 0f),
                                onClick = {
                                    if (ui.openSwipeTrackId != null && !ui.batchEditing) {
                                        callbacks.onSwipeOpenChange(ui.openSwipeTrackId, false)
                                        return@PlaylistTrackRow
                                    }
                                    when {
                                        ui.editing -> callbacks.onToggleSelect(track)
                                        ui.batchEditing -> Unit
                                        else -> callbacks.onPlay(globalIndex)
                                    }
                                },
                                onLongClick = { if (!ui.batchEditing) callbacks.onLongPress(track) },
                                onSwipeOpenChange = { open -> callbacks.onSwipeOpenChange(track.id, open) },
                                onDeleteClick = { callbacks.onSwipeDelete(track) },
                                onMoreClick = { callbacks.onMore(track) },
                            )
                        }
                        if (ui.batchEditing && trackIndex < resolved.tracks.lastIndex) {
                            item(key = "split:${resolved.batch.id}:$trackIndex") {
                                PlaylistSplitPointRow(
                                    onClick = { batchActions.onSplit(resolved.batch.id, trackIndex + 1) },
                                    modifier = Modifier.animateItem(
                                        fadeInSpec = tween(180),
                                        placementSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                        fadeOutSpec = tween(140),
                                    ).graphicsLayer {
                                        translationY = if (draggingBatchId == resolved.batch.id) dragOffset else 0f
                                    }.zIndex(if (dragged) 1f else 0f),
                                )
                            }
                        }
                    }
                }
            }
        }
        if (showRail) {
            PlaylistBatchRail(
                batchIds = batches.map { it.batch.id },
                activeIndex = railLengthIndex,
                selectedBatchId = railSelectedBatchId,
                frozenDistances = railFrozen,
                labelName = railLabelName,
                onJump = { index ->
                    railSelectedBatchId = null
                    railFrozenDistances = emptyMap()
                    val target = batchHeaderItemIndices.getOrNull(index)
                    if (target != null) {
                        scope.launch { listState.animateScrollToItem(target) }
                    }
                },
                onSwipeSelect = { index ->
                    batches.getOrNull(index)?.let { entry ->
                        railFrozenDistances = batches.mapIndexed { i, item ->
                            item.batch.id to abs(i - index)
                        }.toMap()
                        railSelectedBatchId = entry.batch.id
                    }
                },
                onSelectedDragStep = { direction ->
                    railSelectedBatchId?.let { id ->
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        batchActions.onMoveBatchStep(id, direction)
                    }
                },
                onSelectedTap = {
                    railSelectedBatchId = null
                    railFrozenDistances = emptyMap()
                },
                modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(240.dp).padding(end = 4.dp),
            )
        }
    }
}

@Composable
private fun PlaylistTracksSectionHeader(
    ui: PlaylistTracksUi,
    arrangement: PlaylistArrangement,
    batchCount: Int,
    trackCount: Int,
    onOpenSort: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                when {
                    ui.batchEditing -> "分批管理"
                    ui.editing && ui.editable -> "编辑歌曲"
                    else -> "歌曲"
                },
                color = colors.onBackground,
                fontSize = 16.sp,
            )
            if (ui.batchEditing) {
                Text(
                    "长按分割线拖整批 · 左滑右侧长杠选中后拖动插入 · 点「+」分段",
                    color = colors.onBackgroundVariant,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 2.dp),
                )
            } else if (ui.arrangementEnabled) {
                val modes = arrangement.batches.map { it.mode }.distinct()
                val modeSummary = when {
                    modes.size == 1 && modes.singleOrNull() != null -> modes.single().uiLabel()
                    modes.size > 1 -> "混合排序"
                    else -> PlaylistSortMode.CUSTOM.uiLabel()
                }
                Text(
                    "$trackCount 首 · ${batchCount.coerceAtLeast(1)} 批 · $modeSummary",
                    color = colors.onBackgroundVariant,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        if (!ui.editing && !ui.batchEditing) {
            if (ui.arrangementEnabled) {
                TeakSlotButton(
                    onClick = onOpenSort,
                    minWidth = 1.dp,
                    minHeight = 32.dp,
                    insideMargin = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    AppGlyph(teakIcons.Tune, tint = LocalContentColor.current, size = 14.dp)
                    Spacer(Modifier.width(5.dp))
                    Text("排序与分批", fontSize = 12.sp)
                }
            } else {
                Text(
                    "$trackCount 首",
                    color = colors.onBackgroundVariant,
                    fontSize = 12.sp,
                )
            }
        } else {
            AnimatedContent(
                targetState = if (ui.batchEditing) trackCount else ui.selectedIds.size,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                label = "playlist_section_count",
            ) { count ->
                Text(
                    if (ui.batchEditing) "$count 首" else "已选 $count/$trackCount",
                    color = colors.onBackgroundVariant,
                    fontSize = 12.sp,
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
    batchEditing: Boolean,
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
        val headerState = when {
            batchEditing -> 2
            editing -> 1
            else -> 0
        }
        AnimatedContent(
            targetState = headerState,
            transitionSpec = {
                (fadeIn(tween(180)) + slideInHorizontally { width -> width / 6 }) togetherWith
                    (fadeOut(tween(120)) + slideOutHorizontally { width -> -width / 6 })
            },
            label = "playlist_header_actions",
        ) { state ->
            when (state) {
                2 -> PlaylistHeaderHint(
                    icon = teakIcons.More,
                    text = "长按分割线拖整批 · 左滑右侧长杠选中后拖动插入 · 点「+」分段",
                )
                1 -> PlaylistHeaderHint(
                    icon = if (onAddSongs != null) teakIcons.Delete else teakIcons.Playlist,
                    text = if (onAddSongs != null) "点击歌曲勾选 · 左滑单曲删除" else "点击歌曲勾选 · 左滑删除 · 底部收藏/删除",
                )
                else -> if (onAddSongs != null) {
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
                } else {
                    TeakSlotButton(
                        onClick = onPlayAll,
                        enabled = playlist.tracks.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        AppGlyph(teakIcons.Play, tint = LocalContentColor.current, size = 18.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("播放全部", fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistHeaderHint(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().height(42.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        AppGlyph(icon, tint = colors.onBackgroundVariant, size = 16.dp)
        Spacer(Modifier.width(6.dp))
        Text(text, color = colors.onBackgroundVariant, fontSize = 12.sp, maxLines = 2)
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
    drag: PlaylistTrackDrag? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onSwipeOpenChange: (Boolean) -> Unit,
    onDeleteClick: () -> Unit,
    onMoreClick: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val dragThresholdPx = with(density) { 68.dp.toPx() }
    val latestDrag by rememberUpdatedState(drag)
    var dragOffset by remember(track.id) { mutableFloatStateOf(0f) }
    var dragAccumulated by remember(track.id) { mutableFloatStateOf(0f) }
    var dragging by remember(track.id) { mutableStateOf(false) }
    val selectedColor = lerp(colors.surfaceContainer, colors.primary, 0.12f)
    val draggingColor = lerp(colors.surfaceContainer, colors.primary, 0.08f)
    val background by animateColorAsState(
        targetValue = when {
            selected -> selectedColor
            dragging -> draggingColor
            else -> colors.surfaceContainer
        },
        animationSpec = tween(180),
        label = "playlist_row_selection",
    )
    val rowContent: @Composable (Modifier) -> Unit = { rowModifier ->
        Row(
            modifier = rowModifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .background(background)
                .combinedClickable(
                    enabled = drag == null,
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
            if (drag != null) {
                Box(
                    modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp))
                        .semantics { contentDescription = "拖动歌曲 ${track.title}" }
                        .pointerInput(drag.batchId, track.id) {
                            detectDragGestures(
                                onDragStart = {
                                    dragging = true
                                    dragAccumulated = 0f
                                    dragOffset = 0f
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    latestDrag?.onBegin?.invoke()
                                },
                                onDragEnd = {
                                    dragging = false
                                    dragAccumulated = 0f
                                    dragOffset = 0f
                                },
                                onDragCancel = {
                                    dragging = false
                                    dragAccumulated = 0f
                                    dragOffset = 0f
                                },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    dragAccumulated += dragAmount.y
                                    while (dragAccumulated > dragThresholdPx) {
                                        latestDrag?.onMoveBy?.invoke(1)
                                        dragAccumulated -= dragThresholdPx
                                    }
                                    while (dragAccumulated < -dragThresholdPx) {
                                        latestDrag?.onMoveBy?.invoke(-1)
                                        dragAccumulated += dragThresholdPx
                                    }
                                    dragOffset = dragAccumulated
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    AppGlyph(
                        teakIcons.More,
                        tint = if (dragging) colors.primary else colors.onBackgroundVariant,
                        size = 20.dp,
                    )
                }
            } else if (showMore) {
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
    val dragModifier = if (drag != null) {
        modifier.graphicsLayer { translationY = dragOffset }
    } else {
        modifier
    }
    if (editable) {
        SwipeRevealTrackRow(
            open = swipeOpen,
            modifier = dragModifier,
            onOpenChange = onSwipeOpenChange,
            onDeleteClick = onDeleteClick,
            content = rowContent,
        )
    } else {
        Box(dragModifier) { rowContent(Modifier) }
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
    onSelectAll: () -> Unit,
    onSelectNone: () -> Unit,
    onFavorite: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    TeakGlassSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TeakSlotButton(
                    onClick = onSelectAll,
                    enabled = totalCount > 0 && !allSelected,
                    minWidth = 1.dp,
                    minHeight = 36.dp,
                    insideMargin = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    AppGlyph(teakIcons.Ok, tint = LocalContentColor.current, size = 15.dp)
                    Spacer(Modifier.width(5.dp))
                    Text("全选", fontSize = 13.sp)
                }
                Spacer(Modifier.width(8.dp))
                TeakSlotButton(
                    onClick = onSelectNone,
                    enabled = selectedCount > 0,
                    minWidth = 1.dp,
                    minHeight = 36.dp,
                    insideMargin = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    AppGlyph(teakIcons.Close, tint = LocalContentColor.current, size = 14.dp)
                    Spacer(Modifier.width(5.dp))
                    Text("全不选", fontSize = 13.sp)
                }
                Spacer(Modifier.weight(1f))
                AnimatedContent(
                    targetState = selectedCount,
                    transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
                    label = "playlist_selected_count",
                ) { count ->
                    Text("已选 $count 首", color = colors.onBackgroundVariant, fontSize = 13.sp)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (showFavorite) {
                    TeakSlotButton(
                        onClick = onFavorite,
                        enabled = selectedCount > 0,
                        modifier = Modifier.weight(1f),
                        minHeight = 40.dp,
                        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        AppGlyph(teakIcons.Playlist, tint = LocalContentColor.current, size = 17.dp)
                        Spacer(Modifier.width(5.dp))
                        Text("收藏", fontSize = 14.sp, maxLines = 1)
                    }
                }
                TeakSlotButton(
                    onClick = onDelete,
                    enabled = selectedCount > 0,
                    modifier = if (showFavorite) Modifier.weight(1f) else Modifier.fillMaxWidth(),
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
