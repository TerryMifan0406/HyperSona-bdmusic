package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aritxonly.bdfun.core.model.video.VideoChapter
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.icons.LucideIcons
import com.aritxonly.teakui.modal.MiuixBottomSheet
import com.aritxonly.teakui.modal.SheetHeight
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun InlineChaptersSheet(
    show: Boolean, chapters: List<VideoChapter>, positionMs: Long, alwaysVisible: Boolean,
    onAlwaysVisibleChanged: (Boolean) -> Unit, maxBodyHeight: Dp?, onDismiss: () -> Unit,
    onSelect: (Long) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val active = chapters.chapterAt(positionMs)
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(show) {
        if (show) chapters.indexOf(active).takeIf { it >= 0 }?.let { listState.scrollToItem(it) }
    }
    MiuixBottomSheet(show = show, title = "章节", onDismissRequest = onDismiss,
        sheetHeight = SheetHeight.MEDIUM, maxBodyHeight = maxBodyHeight,
        startAction = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("章节进度条常显", color = colors.onBackground, fontSize = 12.sp)
                Spacer(Modifier.width(4.dp))
                Switch(checked = alwaysVisible, onCheckedChange = onAlwaysVisibleChanged,
                    modifier = Modifier.graphicsLayer { scaleX = 0.82f; scaleY = 0.82f })
            }
        },
        endAction = {
            if (chapters.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                PageScrollButton(LucideIcons.ArrowUpToLine, colors.onBackground) { scope.launch { listState.animateScrollToItem(0) } }
                PageScrollButton(LucideIcons.ArrowDownToLine, colors.onBackground) {
                    scope.launch { listState.animateScrollToItem(chapters.lastIndex) }
                }
                PageScrollButton(LucideIcons.LocateFixedFilled, colors.onBackground) {
                    scope.launch { listState.animateScrollToItem(chapters.indexOf(active).coerceAtLeast(0)) }
                }
            }
        }) { padding ->
        LazyColumn(state = listState, modifier = Modifier.fillMaxWidth(), contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(chapters, key = { index, _ -> index }) { index, chapter ->
                val selected = chapter == active
                Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(if (selected) colors.primary.copy(alpha = 0.10f) else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable(interactionSource = null, indication = null) { onSelect(chapter.startMs) }
                    .padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    AsyncImage(model = chapter.imageUrl, contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.width(112.dp).height(63.dp).clip(RoundedCornerShape(8.dp))
                            .background(colors.surfaceContainerHigh))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(chapter.title.ifBlank { "第 ${index + 1} 章" },
                            color = if (selected) colors.primary else colors.onBackground,
                            fontSize = 13.5.sp, fontWeight = FontWeight.Medium, maxLines = 2,
                            overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(4.dp))
                        Text("${formatPlayTime(chapter.startMs)} – ${formatPlayTime(chapter.endMs)}",
                            color = colors.onBackgroundVariant, fontSize = 11.5.sp, maxLines = 1)
                    }
                    if (selected) AppGlyph(LucideIcons.CirclePlay, colors.primary, size = 16.dp, contentDescription = "播放中")
                }
            }
        }
    }
}
