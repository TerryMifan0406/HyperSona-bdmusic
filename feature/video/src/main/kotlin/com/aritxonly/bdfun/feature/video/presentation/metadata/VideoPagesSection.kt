package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.model.video.VideoDetail
import com.aritxonly.bdfun.core.model.video.VideoPage
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.modal.MiuixBottomSheet
import com.aritxonly.teakui.modal.SheetHeight
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 分 P 入口：卡片左上角「分P」，右上角 Miuix 右箭头；点开是整页分 P 列表。
 */
@Composable
internal fun VideoPagesSection(
    detail: VideoDetail,
    currentCid: Long,
    onPage: (VideoPage) -> Unit,
    cover: @Composable (String, Modifier) -> Unit,
    maxBodyHeight: androidx.compose.ui.unit.Dp,
) {
    val tapFeedback = com.aritxonly.teakui.theme.rememberTeakTapFeedback()
    var open by remember { mutableStateOf(false) }
    val colors = MiuixTheme.colorScheme
    val currentPart = detail.pages.firstOrNull { it.cid == currentCid }
        ?.let { it.part.ifBlank { "P${it.page}" } }
        .orEmpty()
    // 必须自己套一层 Column：调用方把本组件放在 Box 里，Row / Spacer / VideoPageStrip
    // 如果直接作为 Box 的三个子项会全部叠在一起，横向分P条会把头部行盖住、点击也落在条上。
    Column(Modifier.fillMaxWidth()) {
        // 裸标题行：不加卡片底色、不留横向内边距，这样「分P」和下面的分P首卡左边缘对齐，
        // 右边箭头也正好压在右边缘。
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(interactionSource = null, indication = null) { tapFeedback(); open = true }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "分P",
                color = colors.onBackground,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.width(6.dp))
            if (currentPart.isNotBlank()) {
                Text(
                    text = "播放中：$currentPart",
                    color = colors.onBackgroundVariant,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.width(6.dp))
            Text(
                text = "共${detail.pages.size}P",
                color = colors.onBackgroundVariant,
                fontSize = 12.sp,
            )
            Spacer(Modifier.width(4.dp))
            AppGlyph(teakIcons.ChevronForward, colors.onBackgroundVariant, size = 17.dp)
        }
        // 原来的横向分 P 卡片保留；上面的行只负责打开完整列表。
        Spacer(Modifier.height(6.dp))
        VideoPageStrip(
            pages = detail.pages,
            currentCid = currentCid,
            onSelect = onPage,
        )
    }
    // 不能再用 if(open) 包住：那样关闭时整棵组合树被直接移除，sheet 自带的收起动画来不及播。
    VideoPagesSheet(
        show = open,
        title = "分P",
        pages = detail.pages,
        currentIndex = detail.pages.indexOfFirst { it.cid == currentCid }.coerceAtLeast(0),
        fallbackCover = detail.cover,
        publishDate = detail.pubdate,
        onDismiss = { open = false },
        onPage = {
            open = false
            onPage(it)
        },
        cover = cover,
        maxBodyHeight = maxBodyHeight,
    )
}

@Composable
internal fun VideoPagesSheet(
    show: Boolean,
    title: String,
    pages: List<VideoPage>,
    currentIndex: Int,
    fallbackCover: String,
    publishDate: Long,
    collectionRow: (@Composable (Int, Boolean, () -> Unit) -> Unit)? = null,
    onDismiss: () -> Unit,
    onPage: (VideoPage) -> Unit,
    cover: @Composable (String, Modifier) -> Unit,
    maxBodyHeight: androidx.compose.ui.unit.Dp,
    startAction: (@Composable () -> Unit)? = null,
) {
    val colors = MiuixTheme.colorScheme
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    androidx.compose.runtime.LaunchedEffect(show, currentIndex) {
        if (show && pages.isNotEmpty()) listState.scrollToItem(currentIndex.coerceIn(0, pages.lastIndex))
    }
    MiuixBottomSheet(
        show = show,
        title = title,
        onDismissRequest = onDismiss,
        sheetHeight = SheetHeight.MEDIUM,
        maxBodyHeight = maxBodyHeight,
        startAction = startAction,
        endAction = {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                PageScrollButton(teakIcons.drawables.ArrowUpToLine, colors.onBackground) { scope.launch { listState.animateScrollToItem(0) } }
                PageScrollButton(teakIcons.drawables.ArrowDownToLine, colors.onBackground) {
                    scope.launch { listState.animateScrollToItem(pages.lastIndex.coerceAtLeast(0)) }
                }
                PageScrollButton(teakIcons.drawables.LocateFixedFilled, colors.onBackground) {
                    scope.launch { listState.animateScrollToItem(currentIndex) }
                }
            }
        },
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(pages, key = { index, _ -> index }) { index, page ->
                if (collectionRow != null) {
                    collectionRow(index, index == currentIndex) { onPage(page) }
                } else VideoPageRow(
                    page = page,
                    index = index,
                    // 每 P 用接口的 first_frame；没给才回退整稿封面（PiliPlus 同规则）。
                    cover = page.firstFrame.ifBlank { fallbackCover },
                    publishDate = publishDate,
                    active = index == currentIndex,
                    onClick = { onPage(page) },
                    coverSlot = cover,
                )
            }
        }
    }
}

@Composable
internal fun PageScrollButton(icon: Int, tint: Color = Color.Black, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            // 合集和分 P 共用 24dp 按钮。
            .size(24.dp)
            .clip(CircleShape)
            .clickable(interactionSource = null, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AppGlyph(icon, tint, size = 15.dp)
    }
}

/** 与相关推荐同构：左边封面，右侧标题 + 发布日期。 */
@Composable
private fun VideoPageRow(
    page: VideoPage,
    index: Int,
    cover: String,
    publishDate: Long,
    active: Boolean,
    onClick: () -> Unit,
    coverSlot: @Composable (String, Modifier) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // 列表本身不再一张张套卡片；只有当前选中的 P 才有一层圆角矩形。
            .then(
                if (active) {
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.primary.copy(alpha = 0.10f))
                } else Modifier,
            )
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        coverSlot(
            cover,
            Modifier
                .width(112.dp)
                .height(63.dp)
                .clip(RoundedCornerShape(8.dp)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = page.part.ifBlank { "P${page.page}" },
                color = if (active) colors.primary else colors.onBackground,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "P${index + 1} · ${formatVideoDate(publishDate)} · ${formatPlayTime(page.duration * 1000L)}",
                color = colors.onBackgroundVariant,
                fontSize = 11.5.sp,
                maxLines = 1,
            )
        }
        if (active) {
            Spacer(Modifier.width(6.dp))
            CollectionPulse(colors.primary)
        }
    }
}

private fun formatVideoDate(seconds: Long): String {
    if (seconds <= 0L) return "未知日期"
    return runCatching {
        com.aritxonly.bdfun.core.common.formatDate(seconds)
    }.getOrDefault("未知日期")
}
