package com.aritxonly.bdfun.ui

import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aritxonly.bdfun.MusicPlayerActivity
import com.aritxonly.bdfun.account.HyperSonaTrack
import com.aritxonly.bdfun.account.MusicPlayback
import com.aritxonly.bdfun.account.MusicQueueItem
import com.aritxonly.bdfun.feature.search.application.MusicSearchStateHolder
import com.aritxonly.bdfun.feature.search.application.MusicSearchUiState
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.teakui.material.TeakSlotButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun MusicSearchOverlayContent(
    settings: SettingsBindings,
    submitted: String?,
    query: String,
    holder: MusicSearchStateHolder,
    content: MusicSearchUiState,
    onPickKeyword: (String) -> Unit,
    landingEntry: SearchLandingEntry = SearchLandingEntry(),
) {
    var previous by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(submitted, landingEntry.retainedSubmitted) {
        previous = submitted ?: landingEntry.retainedSubmitted
    }
    val retained = submitted ?: landingEntry.retainedSubmitted
    AnimatedContent(
        targetState = retained,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "music-search-content",
    ) { keyword ->
        if (keyword == null) {
            SearchLanding(
                history = if (settings.showSearchHistory) settings.searchHistory else emptyList(),
                hot = emptyList(), discovery = emptyList(), query = query, suggestions = emptyList(),
                onPickKeyword = onPickKeyword,
                onClearHistory = { settings.clearSearchHistory() },
                resetKey = landingEntry.resetKey,
            )
        } else {
            MusicSearchResults(keyword, content)
        }
    }
}

@Composable
private fun MusicSearchResults(keyword: String, content: MusicSearchUiState) {
    val colors = MiuixTheme.colorScheme
    val context = LocalContext.current
    val playTrack: (Int) -> Unit = { index ->
        val results = content.results
        if (index in results.indices) {
            val queue = results.map { item -> MusicQueueItem(content.provider, item, url = "") }
            MusicPlayback.playQueue(context, queue, index)
            context.startActivity(Intent(context, MusicPlayerActivity::class.java))
        }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Spacer(Modifier.height(HomeTopBarHeight + 8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("${providerLabel(content)} · $keyword", color = colors.onBackground, fontSize = 14.sp)
            Spacer(Modifier.weight(1f))
            if (content.loading) Text("搜索中…", color = colors.onBackgroundVariant, fontSize = 12.sp)
        }
        when {
            content.loading && content.results.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("正在搜索歌曲", color = colors.onBackgroundVariant, fontSize = 13.sp)
            }
            content.error != null && content.results.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(content.error, color = colors.onBackgroundVariant, fontSize = 13.sp)
            }
            content.loadedOnce && content.results.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("没有找到歌曲", color = colors.onBackgroundVariant, fontSize = 13.sp)
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 14.dp, end = 14.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(
                    content.results,
                    key = { index, track -> "$index:${track.id}" },
                ) { index, track ->
                    MusicTrackRow(
                        track = track,
                        onClick = { playTrack(index) },
                    )
                }
            }
        }
    }
}

@Composable
private fun MusicTrackRow(track: HyperSonaTrack, onClick: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(colors.surfaceContainer)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!track.coverUrl.isNullOrBlank()) {
            AsyncImage(track.coverUrl, null, Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
        } else {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).background(colors.surfaceContainerHigh))
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(track.title, color = colors.onBackground, fontSize = 15.sp, maxLines = 1)
            Text(
                listOf(track.artist, track.album).filter(String::isNotBlank).joinToString(" · "),
                color = colors.onBackgroundVariant,
                fontSize = 12.sp,
                maxLines = 1,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

private fun providerLabel(content: MusicSearchUiState): String = when (content.provider.name) {
    "KUGOU" -> "酷狗音乐"
    "NETEASE" -> "网易云音乐"
    else -> "QQ 音乐"
}
