package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aritxonly.bdfun.data.SearchUser
import com.aritxonly.bdfun.data.VideoItem
import com.aritxonly.teakui.settings.TeakCheckbox
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun SearchUserRow(user: SearchUser, onClick: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .reuseMediaCardLayer()
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            // 网格自身左右各 12dp，这里只补 4dp，头像距屏幕边缘 16dp（与消息页会话列表一致）。
            .padding(horizontal = 4.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 外圈 52dp、头像 48dp：圆形裁剪与描边都留出 2dp 余量，头像不会被切掉一圈。
        Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
            AsyncImage(
                model = rememberImageRequest(user.face),
                contentDescription = user.name,
                // 搜索用户头像按完整图片显示；Crop 会把非 1:1 头像的上下或左右切掉。
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceContainerHigh),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = user.name,
                color = colors.onBackground,
                fontSize = 14.sp,
                fontWeight = FontWeight.Normal,
                lineHeight = 17.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                com.aritxonly.bdfun.design.UserStatValue(formatCount(user.fans), com.aritxonly.bdfun.design.UserStatKind.Fans, colors.onBackgroundVariant, 11.sp, lineHeight = 13.sp)
                com.aritxonly.bdfun.design.UserStatValue(formatCount(user.videos), com.aritxonly.bdfun.design.UserStatKind.Videos, colors.onBackgroundVariant, 11.sp, lineHeight = 13.sp)
            }
            run {
                Text(
                    text = user.sign.ifBlank { "这个人很神秘，什么都没有写" },
                    color = colors.onBackgroundVariant,
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        SearchFollowButton(user)
    }
}

internal data class SearchCoverOptions(
    val onColor: ((Color) -> Unit)? = null,
    val history: com.aritxonly.bdfun.feature.library.application.HistoryProgress? = null,
    val viewedAt: Long = 0L,
    val isSubmission: Boolean = false,
)

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun SearchResultRow(
    video: VideoItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** 收藏/历史/稍后再看复用这一行时，长按弹同款操作面板。 */
    onLongClick: (() -> Unit)? = null,
    /** 长按/省略号共用：传入整行窗口坐标，下拉菜单据此定位。 */
    onLongPressRect: ((Rect) -> Unit)? = null,
    onMoreClick: ((Rect) -> Unit)? = null,
    /** 省略号形变菜单：每行独立锚点，点击后由页面决定菜单内容。 */
    morphState: com.aritxonly.teakui.navigation.TeakMorphMenuState? = null,
    onMorphOpen: (() -> Unit)? = null,
    /** 批量管理：null 表示不显示勾选，true/false 表示已选/未选。 */
    selection: Boolean? = null,
    /** 播放量那一行是否带上发布时间。 */
    showDate: Boolean = true,
    /** 非空时用它顶掉底部的 UP 行（个人主页投稿页显示发布时间用）。 */
    metaLabel: String? = null,
    /** 封面加载完成后回调它的平均色：删除爆炸的碎屑颜色跟着封面走。 */
    coverOptions: SearchCoverOptions = SearchCoverOptions(),
) {
    val coverWidth = 150.dp
    val coverHeight = coverWidth * 9f / 16f
    val view = LocalView.current
    val bounds = remember(view) { CardBoundsHolder(view) }
    val morph = rememberSearchRowMorph(video, morphState, onMorphOpen, onLongPressRect)
    // 指针位置每帧都会变，用普通数组记录；菜单锚点同时换算到屏幕坐标。
    val pressPosition = remember { FloatArray(2) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .onPlaced(bounds::attach)
            .reuseMediaCardLayer()
            .then(if (morph.longPress == null) Modifier else Modifier.pointerInput(video.bvid) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.pressed } ?: continue
                        pressPosition[0] = change.position.x
                        pressPosition[1] = change.position.y
                    }
                }
            })
            .searchRowClicks(onClick, onLongClick, morph.longPress, bounds, pressPosition)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        SearchVideoCover(video, coverWidth, coverHeight, coverOptions.onColor, coverOptions.history, coverOptions.isSubmission)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f).heightIn(min = coverHeight)) {
            SearchResultInfo(
                video, showDate, metaLabel, Modifier.fillMaxWidth().heightIn(min = coverHeight),
                coverOptions.viewedAt, onMoreClick != null || morph.state != null, coverOptions.isSubmission,
            )
            if (onMoreClick != null || morph.state != null) {
                VideoCardMoreButton(
                    onClick = { onMoreClick?.invoke(bounds.value) },
                    modifier = Modifier.align(Alignment.BottomEnd),
                    morphState = morph.state,
                    onMorphTrigger = morph.open,
                    morphAutoOpen = false,
                )
            }
        }
        // 批量管理勾选直接复用 Miuix 的 Checkbox（和选收藏夹的面板同款）。
        if (selection != null) {
            TeakCheckbox(
                state = if (selection) ToggleableState.On else ToggleableState.Off,
                onClick = null,
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .padding(start = 8.dp)
                    .clearAndSetSemantics {},
            )
        }
    }
}

/** 标题、时间和底部作者信息。 */
@Composable
private fun SearchResultInfo(
    video: VideoItem,
    showDate: Boolean = true,
    metaLabel: String? = null,
    modifier: Modifier = Modifier,
    viewedAt: Long = 0L,
    hasMore: Boolean = false,
    isSubmission: Boolean = false,
) {
    val colors = MiuixTheme.colorScheme
    Column(modifier = modifier, verticalArrangement = Arrangement.SpaceBetween) {
        Column {
            Text(
                text = video.title,
                color = colors.onBackground,
                fontSize = 13.sp,
                lineHeight = 17.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val timestamp = if (viewedAt > 0L) viewedAt else video.pubdate
            val label = metaLabel ?: if ((showDate || viewedAt > 0L) && timestamp > 0L)
                if (viewedAt > 0L) com.aritxonly.bdfun.core.common.formatViewedAt(timestamp)
                else com.aritxonly.bdfun.core.common.formatVideoPublishTime(timestamp) else ""
            if (label.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(label, color = colors.onBackgroundVariant, fontSize = 10.sp, maxLines = 1)
            }
        }
        if (isSubmission) {
            SpaceVideoStats(video, hasMore)
        } else if (metaLabel.isNullOrBlank() && video.ownerName.isNotBlank()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(end = if (hasMore) 24.dp else 0.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                UpBadge()
                Spacer(Modifier.width(5.dp))
                Text(video.ownerName, color = colors.onBackgroundVariant, fontSize = 11.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun SearchVideoCover(
    video: VideoItem,
    coverWidth: androidx.compose.ui.unit.Dp,
    coverHeight: androidx.compose.ui.unit.Dp,
    onCoverColor: ((Color) -> Unit)? = null,
    historyProgress: com.aritxonly.bdfun.feature.library.application.HistoryProgress? = null,
    isSubmission: Boolean = false,
) {
    val colors = MiuixTheme.colorScheme
    Box(
        modifier = Modifier
            .width(coverWidth)
            .height(coverHeight)
            .clip(ContinuousCornerShape(10.dp))
            .background(colors.surfaceContainerHigh),
    ) {
        AsyncImage(
            model = rememberImageRequest(video.cover, readablePixels = onCoverColor != null),
            contentDescription = video.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            onSuccess = { state ->
                onCoverColor?.let { report ->
                    // Coil 2 的 Success 只给 Drawable，这里取底下的 Bitmap 抽平均色。
                    val bitmap = (state.result.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
                    if (bitmap != null) coverAverageColor(bitmap)?.let(report)
                }
            },
        )
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(30.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f))))
        )
        if (historyProgress == null && !isSubmission) GridCoverMetrics(video, reserveMeta = false, scale = 0.85f)
        val time = historyProgress?.label ?: if (isSubmission && video.duration > 0) formatDuration(video.duration) else null
        if (time != null) {
            Text(
                text = time,
                color = Color.White,
                fontSize = 10.sp,
                lineHeight = 11.sp,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 5.dp, bottom = 4.dp),
            )
        }
        VideoChargeBadge(video.isCharge)
        historyProgress?.fraction?.let { fraction ->
            HistoryCoverProgress(fraction, Modifier.align(Alignment.BottomStart))
        }
    }
}

private class SearchRowMorph(
    val state: com.aritxonly.teakui.navigation.TeakMorphMenuState?,
    val open: (() -> Unit)?,
    val longPress: ((Rect) -> Unit)?,
)

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun Modifier.searchRowClicks(
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    longPress: ((Rect) -> Unit)?,
    bounds: CardBoundsHolder,
    press: FloatArray,
): Modifier = if (onLongClick == null && longPress == null) {
    clickable(interactionSource = null, indication = null, onClick = onClick)
} else {
    combinedClickable(
        interactionSource = null,
        indication = null,
        onClick = onClick,
        onLongClick = {
            if (longPress != null) {
                val point = bounds.value.topLeft + Offset(press[0], press[1])
                longPress(Rect(point, point))
            } else onLongClick?.invoke()
        },
    )
}

/** 解析这一行的形变锚点：显式接线优先，否则复用页面提供的本地菜单。 */
@Composable
private fun rememberSearchRowMorph(
    video: com.aritxonly.bdfun.data.VideoItem,
    state: com.aritxonly.teakui.navigation.TeakMorphMenuState?,
    open: (() -> Unit)?,
    longPress: ((Rect) -> Unit)?,
): SearchRowMorph {
    val local = LocalVideoCardMorphMenu.current
    val moreState = state ?: if (local != null) {
        remember(video.bvid) { com.aritxonly.teakui.navigation.TeakMorphMenuState() }
    } else null
    val pointState = if (local != null && state == null) {
        remember(video.bvid) { com.aritxonly.teakui.navigation.TeakMorphMenuState() }
    } else null
    val resolvedLongPress = longPress ?: if (local != null && pointState != null) {
        { rect: Rect -> local.show(video, pointState, Offset(rect.left, rect.top)) }
    } else null
    val resolvedOpen = open ?: if (local != null && moreState != null) {
        { local.show(video, moreState, null) }
    } else null
    return SearchRowMorph(moreState, resolvedOpen, resolvedLongPress)
}
