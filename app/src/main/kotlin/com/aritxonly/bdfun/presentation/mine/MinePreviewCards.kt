package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.teakContainerShape
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.theme.TeakUiStyle

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import com.aritxonly.bdfun.presentation.common.FullBleedRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import com.aritxonly.teakui.icons.AppGlyph
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aritxonly.bdfun.feature.mine.application.*
import com.aritxonly.bdfun.feature.library.application.historyProgress
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun MinePreviewCard(kind: MinePreviewKind, section: MinePreviewSection, navigation: MineNavigation,
    prepareQueue: (List<com.aritxonly.bdfun.core.model.video.VideoItem>, String) -> Unit, retry: () -> Unit) {
    val openAll = when (kind) {
        MinePreviewKind.History -> navigation.onOpenHistory
        MinePreviewKind.Favorites -> navigation.onOpenLibrary
        MinePreviewKind.WatchLater -> navigation.onOpenWatchLater
    }
    val title = when (kind) {
        MinePreviewKind.History -> "历史记录"
        MinePreviewKind.Favorites -> "我的收藏"
        MinePreviewKind.WatchLater -> "稍后再看"
    }

    Column(verticalArrangement = Arrangement.spacedBy(TeakUiStyle.design.itemSpacing(12.dp, 6.dp))) {
        MinePreviewHeader(title, openAll)
        Column(
            Modifier.fillMaxWidth().clip(TeakUiStyle.design.cardShape(teakContainerShape(22.dp)))
                .background(MiuixTheme.colorScheme.surfaceContainer).padding(16.dp),
        ) {
            MinePreviewBody(kind, section, navigation, openAll, prepareQueue, retry)
        }
    }
}

@Composable
internal fun MinePreviewHeader(title: String, onClick: () -> Unit) {
    val color = MiuixTheme.colorScheme.onBackgroundVariant
    Row(
        Modifier.fillMaxWidth().clickable(interactionSource = null, indication = null, onClick = onClick)
            .padding(horizontal = if (TeakUiStyle.isClassic) 16.dp else 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), fontSize = 12.sp, color = color)
        Text("查看全部", fontSize = 12.sp, color = color)
        Spacer(Modifier.width(4.dp))
        AppGlyph(teakIcons.ChevronForward, color, size = 14.dp)
    }
}

@Composable
private fun MinePreviewBody(kind: MinePreviewKind, section: MinePreviewSection, navigation: MineNavigation,
    openAll: () -> Unit, prepareQueue: (List<com.aritxonly.bdfun.core.model.video.VideoItem>, String) -> Unit,
    retry: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val videoWidth = ((maxWidth - 12.dp).coerceAtLeast(0.dp) / 2).coerceAtMost(180.dp)
        val density = LocalDensity.current
        val textHeight = with(density) { 18.sp.toDp() * 2 + 16.sp.toDp() }
        val folderRow = maxOf(55.dp, with(density) { 20.sp.toDp() + 16.sp.toDp() } + 6.dp)
        val bodyHeight = if (kind == MinePreviewKind.Favorites) folderRow * 2 + 14.dp
            else videoWidth / (16f / 9f) + textHeight + 12.dp
        // 固定的是与实际内容相同的预留高度；字体缩放和窗口宽度仍参与尺寸计算。
        Box(Modifier.fillMaxWidth().height(bodyHeight), contentAlignment = Alignment.Center) {
            when {
                !section.loaded && section.error != null -> Text("加载失败，点击重试",
                    Modifier.clickable(onClick = retry).padding(12.dp),
                    color = MiuixTheme.colorScheme.primary, fontSize = 13.sp)
                !section.loaded -> MiuixLoadingRow(verticalPadding = 0.dp)
                kind == MinePreviewKind.Favorites -> Column(Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)) { MineFolderPreviews(section, openAll, minOf(96.dp, videoWidth * 0.52f)) }
                section.entries.isEmpty() -> MinePreviewMessage(
                    if (kind == MinePreviewKind.History) "还没有观看记录" else "还没有待看视频")
                else -> MineVideoPreviews(section, kind == MinePreviewKind.History, navigation, prepareQueue, videoWidth)
            }
        }
    }
}

@Composable
private fun MineFolderPreviews(section: MinePreviewSection, openAll: () -> Unit, coverWidth: Dp) {
    if (section.folders.isEmpty()) MinePreviewMessage("还没有收藏夹")
    section.folders.chunked(2).forEach { folders ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            folders.forEach { folder ->
                Row(Modifier.weight(1f).reuseMediaCardLayer().clickable(interactionSource = null, indication = null, onClick = openAll),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AsyncImage(rememberImageRequest(folder.cover), null, contentScale = ContentScale.Crop,
                        modifier = Modifier.width(coverWidth).aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp))
                            .background(MiuixTheme.colorScheme.surfaceContainerHigh))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(folder.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onBackground)
                        Text(
                            "共 ${folder.count} 视频", maxLines = 1,
                            color = MiuixTheme.colorScheme.onBackgroundVariant, fontSize = 10.sp,
                        )
                    }
                }
            }
            if (folders.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun MineVideoPreviews(section: MinePreviewSection, history: Boolean, navigation: MineNavigation,
    prepareQueue: (List<com.aritxonly.bdfun.core.model.video.VideoItem>, String) -> Unit, width: Dp) {
    // 卡片里的顺序就是连播顺序：点开任意一条都先把整卡塞进播放队列。
    val videos = androidx.compose.runtime.remember(section.entries, history) {
        section.entries.map { it.mineVideo(history) }
    }
    FullBleedRow(sidePadding = 16.dp, modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        itemsIndexed(section.entries, key = { index, entry -> "${entry.bvid}-$index" }) { index, entry ->
            val video = videos.getOrNull(index) ?: entry.mineVideo(history)
            Column(Modifier.width(width).reuseMediaCardLayer().clickable(interactionSource = null, indication = null) {
                prepareQueue(videos, video.bvid)
                navigation.onOpenVideo(video)
            },
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp))
                    .background(MiuixTheme.colorScheme.surfaceContainerHigh)) {
                    AsyncImage(rememberImageRequest(entry.cover), null, contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize())
                    VideoChargeBadge(video.isCharge)
                    val progress = if (history) entry.historyProgress() else null
                    if (progress != null || entry.duration > 0) {
                        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(30.dp)
                            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)))))
                        Text(progress?.label ?: formatDuration(entry.duration), color = Color.White,
                            fontSize = 10.sp, lineHeight = 11.sp,
                            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 5.dp, bottom = 4.dp))
                    }
                    progress?.fraction?.let { fraction ->
                        HistoryCoverProgress(fraction, Modifier.align(Alignment.BottomStart))
                    }
                }
                Text(entry.title, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 12.sp, lineHeight = 18.sp,
                    color = MiuixTheme.colorScheme.onBackground)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    VideoOwnerBadges(video)
                    Text(entry.author, minLines = 1, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        fontSize = 11.sp, lineHeight = 16.sp, color = MiuixTheme.colorScheme.onBackgroundVariant)
                }
            }
        }
    }
}

@Composable
private fun MinePreviewMessage(message: String) {
    Text(message, Modifier.padding(vertical = 14.dp), fontSize = 13.sp,
        color = MiuixTheme.colorScheme.onBackgroundVariant)
}
