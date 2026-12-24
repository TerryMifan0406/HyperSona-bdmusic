package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.aritxonly.teakui.navigation.TeakBatchAction
import com.aritxonly.teakui.navigation.TeakBatchActionBar
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.teakui.settings.TeakSettingsPage
import com.aritxonly.teakui.motion.TeakParticleBurstLayer
import com.aritxonly.teakui.motion.TeakParticleRemovalSync
import com.aritxonly.teakui.motion.rememberTeakParticleBurstState
import com.aritxonly.teakui.motion.teakParticleAnchor
import com.aritxonly.teakui.chrome.TeakTopGlassButton
import com.aritxonly.teakui.navigation.TeakMorphMenuAnchor
import com.aritxonly.teakui.navigation.TeakMorphMenuHost
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.aritxonly.teakui.TeakMenuItem

import com.aritxonly.bdfun.core.application.DownloadQueueStateHolder
import com.aritxonly.bdfun.core.model.video.VideoItem
import kotlinx.coroutines.launch

@Composable
internal fun CacheScreen(queue: DownloadQueueStateHolder, batch: CacheBatchState, onOpen: (VideoItem) -> Unit) {
    val colors = MiuixTheme.colorScheme
    val context = LocalContext.current
    val entries by queue.state.collectAsState()
    val scope = rememberCoroutineScope()
    BackHandler(enabled = batch.visible) { batch.cancel() }

    val list = rememberLazyListState()
    RegisterScrollTop(list, "cache")
    val particle = rememberTeakParticleBurstState()
    CacheBatchBindings(batch, entries, particle, scope, queue)
    // 只对「删掉了一项」炸：首次加载/整批刷新时只重置基线。
    TeakParticleRemovalSync(
        state = particle,
        generation = null,
        keys = entries.map { it.id },
    )
    Box(Modifier.fillMaxSize()) {
        TeakSettingsPage(
            title = "离线缓存",
            subtitle = entries.takeIf { it.isNotEmpty() }?.let {
                "共 ${it.size} 个 · ${formatCacheSize(it.sumOf { entry -> entry.totalBytes })}"
            },
            listState = list,
        ) {
            items(entries, key = { it.id }) { entry ->
                val oneTake = rememberOneTakeAnchor()
                val cacheRadiusPx = with(LocalDensity.current) { 10.dp.toPx() }
                val playable = remember(entry.id, entry.coverPath, entry.videoPath, entry.audioPath) {
                    queue.video(entry)
                }
                CacheRow(
                    entry = entry,
                    selection = if (batch.visible) entry.id in batch.selected else null,
                    onSelect = { batch.selected = if (entry.id in batch.selected) batch.selected - entry.id else batch.selected + entry.id },
                    video = playable,
                    modifier = Modifier.animateItem().then(oneTake.modifier)
                        .teakParticleAnchor(particle, entry.id, colors.surfaceContainerHigh),
                    onOpen = {
                        oneTake.open(
                            context = context,
                            video = playable,
                            radiusPx = cacheRadiusPx,
                        ) { onOpen(playable) }
                    },
                    onDelete = {
                        // 先声明是手动删除，列表随后自动扣掉这一项时才炸粒子。
                        particle.expectRemoval(listOf(entry.id))
                        // 删除会在后台递归删文件；界面这边先给提示，列表随后自动更新。
                        scope.launch { queue.delete(entry.id) }
                        context.showToast("已删除缓存")
                    },
                )
            }
        }
        if (entries.isEmpty()) CacheEmptyState()
        TeakParticleBurstLayer(particle)

    }
}

@Composable
private fun CacheEmptyState() {
    val colors = MiuixTheme.colorScheme
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "还没有缓存的视频",
                color = colors.onBackground,
                fontSize = 16.sp,
                fontWeight = FontWeight.Normal,
            )
            Text(
                text = "在播放器「更多」中选择「缓存」即可下载",
                modifier = Modifier.padding(top = 6.dp),
                color = colors.onBackgroundVariant,
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
internal fun CacheTopActions() {
    TeakMorphMenuAnchor(LocalPageChromeState.current.moreMenu) { onClick ->
        TeakTopGlassButton(onClick = onClick) { LibraryThreeDotsGlyph() }
    }
}

@Composable
internal fun CachePageMenu(onBatch: () -> Unit) {
    val chrome = LocalPageChromeState.current
    TeakMorphMenuHost(chrome.moreMenu) { dismiss ->
        TeakMenuItem(text = "回到顶部", onClick = { dismiss { chrome.action?.invoke() } })
        TeakMenuItem(text = "批量管理", onClick = { dismiss { onBatch() } })
    }
}

internal class CacheBatchState {
    var visible by mutableStateOf(false)
    var selected by mutableStateOf(setOf<String>())
    var all: () -> Unit = {}
    var delete: () -> Unit = {}
    fun cancel() { selected = emptySet(); visible = false }
}

@Composable
internal fun CacheBatchOverlay(batch: CacheBatchState) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
        TeakBatchActionBar(
            visible = batch.visible, selectedCount = batch.selected.size,
            actions = listOf(
                TeakBatchAction("all", "全选"),
                TeakBatchAction("delete", "删除", enabled = batch.selected.isNotEmpty(), danger = true),
                TeakBatchAction("cancel", "取消"),
            ),
            onAction = { action ->
                when (action.key) {
                    "all" -> batch.all()
                    "delete" -> batch.delete()
                    "cancel" -> batch.cancel()
                }
            },
            modifier = Modifier.navigationBarsPadding().padding(end = 16.dp, bottom = 14.dp),
        )
    }
}

@Composable
private fun CacheBatchBindings(
    batch: CacheBatchState,
    entries: List<com.aritxonly.bdfun.core.model.cache.CachedVideo>,
    particle: com.aritxonly.teakui.motion.TeakParticleBurstState,
    scope: kotlinx.coroutines.CoroutineScope,
    queue: DownloadQueueStateHolder,
) {
    androidx.compose.runtime.SideEffect {
        batch.all = { batch.selected = entries.map { it.id }.toSet() }
        batch.delete = {
            val ids = batch.selected.intersect(entries.map { it.id }.toSet())
            particle.expectRemoval(ids.toList())
            scope.launch { ids.forEach { queue.delete(it) } }
            batch.cancel()
        }
    }
}
