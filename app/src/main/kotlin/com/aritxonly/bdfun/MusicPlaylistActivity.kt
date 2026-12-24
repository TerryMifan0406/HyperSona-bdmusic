package com.aritxonly.bdfun

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aritxonly.bdfun.account.DynamicPlaylist
import com.aritxonly.bdfun.account.DynamicPlaylistKind
import com.aritxonly.bdfun.account.DynamicPlaylistResult
import com.aritxonly.bdfun.account.HyperSonaAuthBackend
import com.aritxonly.bdfun.account.HyperSonaProvider
import com.aritxonly.bdfun.account.HyperSonaTrack
import com.aritxonly.bdfun.account.MusicPlayback
import com.aritxonly.bdfun.account.MusicQueueItem
import com.aritxonly.bdfun.presentation.common.pullrefresh.HomePullRefreshBox
import com.aritxonly.bdfun.setSessionContent as setContent
import com.aritxonly.bdfun.ui.TeakBareTheme
import com.aritxonly.teakui.chrome.TeakLargeTitle
import com.aritxonly.teakui.chrome.TeakTopGlassButton
import com.aritxonly.teakui.chrome.teakGlassGlyphColor
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.material.TeakSlotButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.theme.MiuixTheme

class MusicPlaylistActivity : VendorTransitionActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppGraph.ensure(applicationContext)
        val provider = runCatching {
            HyperSonaProvider.valueOf(intent.getStringExtra(EXTRA_PROVIDER).orEmpty())
        }.getOrDefault(HyperSonaProvider.KUGOU)
        val kind = runCatching {
            DynamicPlaylistKind.valueOf(intent.getStringExtra(EXTRA_KIND).orEmpty())
        }.getOrDefault(DynamicPlaylistKind.DAILY_RECOMMENDATION)
        setContent {
            TeakBareTheme(AppGraph.settings) { _, _ ->
                PlaylistContent(provider, kind)
            }
        }
    }

    companion object {
        const val EXTRA_PROVIDER = "music_playlist_provider"
        const val EXTRA_KIND = "music_playlist_kind"
    }
}

@Composable
private fun PlaylistContent(provider: HyperSonaProvider, kind: DynamicPlaylistKind) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val backend = remember { runCatching { HyperSonaAuthBackend.get(context.applicationContext) }.getOrNull() }
    val scope = rememberCoroutineScope()
    var result by remember(provider, kind) { mutableStateOf<DynamicPlaylistResult?>(null) }
    var loading by remember { mutableStateOf(false) }

    fun refresh() {
        if (loading) return
        scope.launch {
            loading = true
            result = withContext(Dispatchers.IO) {
                backend?.homePlaylist(provider, kind)
                    ?: DynamicPlaylistResult.Failed("账号服务暂时不可用")
            }
            loading = false
        }
    }

    LaunchedEffect(provider, kind) { refresh() }
    val pageTitle = playlistTitle(kind)

    fun playTracks(tracks: List<HyperSonaTrack>, startIndex: Int) {
        if (tracks.isEmpty()) return
        scope.launch {
            loading = true
            val quality = com.aritxonly.bdfun.account.MusicQualitySettings.defaultQuality(context, provider)
            val queue = coroutineScope {
                tracks.map { track -> async(Dispatchers.IO) {
                    backend?.resolvePlayback(provider, track, quality)?.url?.let { url -> MusicQueueItem(provider, track, url) }
                } }.awaitAll().filterNotNull()
            }
            loading = false
            if (queue.isEmpty()) {
                android.widget.Toast.makeText(context, "暂时无法获取歌单的播放地址", android.widget.Toast.LENGTH_SHORT).show()
            } else {
                val requested = tracks.getOrNull(startIndex)
                val queueIndex = queue.indexOfFirst { it.track.id == requested?.id }.coerceAtLeast(0)
                MusicPlayback.playQueue(context, queue, queueIndex)
            }
        }
    }

    Box(Modifier.fillMaxSize().background(MiuixTheme.colorScheme.background)) {
        val firstCover = (result as? DynamicPlaylistResult.Available)?.playlist?.tracks?.firstOrNull()?.coverUrl
        if (!firstCover.isNullOrBlank()) {
            AsyncImage(
                model = firstCover,
                contentDescription = null,
                modifier = Modifier.fillMaxSize().blur(42.dp),
                contentScale = ContentScale.Crop,
            )
            Box(Modifier.fillMaxSize().background(MiuixTheme.colorScheme.background.copy(alpha = 0.76f)))
        }
      Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TeakTopGlassButton(
                onClick = { (context as? android.app.Activity)?.finish() },
                modifier = Modifier.semantics { contentDescription = "返回歌单列表" },
            ) { AppGlyph(teakIcons.ChevronBackward, teakGlassGlyphColor(), size = 20.dp) }
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                TeakLargeTitle(pageTitle)
                Text(providerLabel(provider), color = MiuixTheme.colorScheme.onBackgroundVariant, fontSize = 12.sp)
            }
        }

        HomePullRefreshBox(
            refreshing = loading,
            topPadding = 8.dp,
            scrollToTop = {},
            onRefresh = ::refresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            when (val loaded = result) {
                null -> PlaylistStatus("正在读取歌单…")
                DynamicPlaylistResult.NotConnected -> PlaylistStatus("请先登录${providerLabel(provider)}账号")
                DynamicPlaylistResult.NotImplemented -> PlaylistStatus("此平台暂未提供该歌单接口")
                is DynamicPlaylistResult.Failed -> PlaylistFailure(loaded.message, ::refresh)
                is DynamicPlaylistResult.Available -> PlaylistTracks(
                    playlist = loaded.playlist,
                    onPlayAll = { playTracks(loaded.playlist.tracks, 0) },
                    onTrackClick = { index -> playTracks(loaded.playlist.tracks, index) },
                )
            }
        }
      }
    }
}

@Composable
private fun PlaylistTracks(playlist: DynamicPlaylist, onPlayAll: () -> Unit, onTrackClick: (Int) -> Unit) {
    val tracks = playlist.tracks
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 30.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "playlist_header") { PlaylistHeader(playlist, onPlayAll) }
        if (tracks.isEmpty()) {
            item(key = "playlist_empty") {
                PlaylistStatus("歌单暂无歌曲")
            }
        } else {
            item(key = "track_section") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 8.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("歌曲", color = MiuixTheme.colorScheme.onBackground, fontSize = 16.sp)
                    Spacer(Modifier.weight(1f))
                    Text("${tracks.size} 首", color = MiuixTheme.colorScheme.onBackgroundVariant, fontSize = 12.sp)
                }
            }
            itemsIndexed(tracks, key = { index, track -> "$index:${track.id}" }) { index, track ->
                PlaylistTrackRow(index + 1, track, onClick = { onTrackClick(index) })
            }
        }
    }
}

@Composable
private fun PlaylistHeader(playlist: DynamicPlaylist, onPlayAll: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(MiuixTheme.colorScheme.surfaceContainer).padding(14.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        val cover = playlist.tracks.firstOrNull()?.coverUrl
        if (!cover.isNullOrBlank()) {
            AsyncImage(
                model = cover,
                contentDescription = "${playlist.title}封面",
                modifier = Modifier.size(104.dp).clip(RoundedCornerShape(18.dp)),
                contentScale = ContentScale.Crop,
            )
        } else {
            Box(
                Modifier.size(104.dp).clip(RoundedCornerShape(18.dp))
                    .background(MiuixTheme.colorScheme.surfaceContainerHigh),
            )
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(
                playlist.title,
                color = MiuixTheme.colorScheme.onBackground,
                fontSize = 18.sp,
                maxLines = 2,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "${playlist.tracks.size} 首歌曲",
                color = MiuixTheme.colorScheme.onBackgroundVariant,
                fontSize = 12.sp,
            )
        }
      }
      Spacer(Modifier.height(12.dp))
      TeakSlotButton(onClick = onPlayAll, enabled = playlist.tracks.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
          AppGlyph(teakIcons.Play, MiuixTheme.colorScheme.onBackground, size = 18.dp)
          Spacer(Modifier.width(8.dp))
          Text("播放全部")
      }
    }
}

@Composable
private fun PlaylistTrackRow(index: Int, track: HyperSonaTrack, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(MiuixTheme.colorScheme.surfaceContainer).clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            index.toString().padStart(2, '0'),
            color = MiuixTheme.colorScheme.onBackgroundVariant,
            fontSize = 12.sp,
            modifier = Modifier.size(width = 30.dp, height = 42.dp).wrapContentHeight(Alignment.CenterVertically),
        )
        if (!track.coverUrl.isNullOrBlank()) {
            AsyncImage(
                model = track.coverUrl,
                contentDescription = null,
                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)),
                contentScale = ContentScale.Crop,
            )
        } else {
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(12.dp))
                    .background(MiuixTheme.colorScheme.surfaceContainerHigh),
            )
        }
        Column(Modifier.weight(1f).padding(start = 11.dp)) {
            Text(track.title, color = MiuixTheme.colorScheme.onBackground, fontSize = 14.sp, maxLines = 1)
            Text(
                listOf(track.artist, track.album).filter(String::isNotBlank).joinToString(" · ").ifBlank { "未知歌手" },
                color = MiuixTheme.colorScheme.onBackgroundVariant,
                fontSize = 12.sp,
                maxLines = 1,
                modifier = Modifier.padding(top = 3.dp),
            )
        }
    }
}

@Composable
private fun PlaylistStatus(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, color = MiuixTheme.colorScheme.onBackgroundVariant, fontSize = 14.sp)
    }
}

@Composable
private fun PlaylistFailure(message: String, onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(message, color = MiuixTheme.colorScheme.onBackgroundVariant, fontSize = 14.sp)
        Spacer(Modifier.height(14.dp))
        TeakSlotButton(onClick = onRetry) { Text("重新加载") }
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
