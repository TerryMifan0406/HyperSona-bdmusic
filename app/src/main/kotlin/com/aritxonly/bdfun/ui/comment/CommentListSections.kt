package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.teakContainerShape
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.bdfun.data.CommentItem
import com.aritxonly.teakui.theme.TeakUiStyle
import com.kyant.shapes.Capsule
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun CommentListTitle(bare: Boolean, title: String, total: Int) {
    val colors = MiuixTheme.colorScheme
    if (!bare) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.size(40.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (total > 0) "评论 $total" else "评论",
                    color = colors.onBackground,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = title,
                    color = colors.onBackgroundVariant,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

internal fun commentListHorizontalPadding(flatList: Boolean) = when {
    flatList -> if (TeakUiStyle.isClassic) 10.dp else 4.dp
    TeakUiStyle.isClassic -> 2.dp
    else -> 12.dp
}

@Composable
internal fun CommentSortRow(
    total: Int?,
    sortHot: Boolean,
    onSort: () -> Unit,
    flatList: Boolean,
    compactSpacing: Boolean = false,
    repliesCollapsed: Boolean = false,
    onToggleReplies: (() -> Unit)? = null,
) {
    val colors = MiuixTheme.colorScheme
    // 外层列表留白因样式而异。平铺时两侧文字都从列表容器边缘留 24dp。
    val rowPadding = if (flatList) 16.dp - commentListHorizontalPadding(true) else 4.dp
    Row(
        modifier = Modifier.fillMaxWidth().padding(
            horizontal = rowPadding,
        ).padding(
            top = if (compactSpacing) 0.dp else 2.dp,
            bottom = if (compactSpacing) 4.dp else 8.dp,
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (total != null) {
            Text(
                text = "共 ${formatCount(total.toLong())} 条评论",
                color = colors.onBackgroundVariant,
                fontSize = 11.sp,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
        if (onToggleReplies != null) {
            CommentSortControl(if (repliesCollapsed) "折叠回复" else "展开回复", onToggleReplies, repliesCollapsed)
        }
        Spacer(Modifier.weight(1f))
        CommentSortControl(if (sortHot) "按热度" else "按时间", onSort)
    }
}

@Composable
private fun CommentSortControl(text: String, onClick: () -> Unit, repliesCollapsed: Boolean? = null) {
    val haptics = rememberTeakHaptics()
    val icon = when (repliesCollapsed) {
        null -> teakIcons.drawables.Filter
        false -> teakIcons.drawables.ArchiveArrowDown
        true -> teakIcons.drawables.ArchiveArrowUp
    }
    Row(
        modifier = Modifier.clip(Capsule())
            .clickable(interactionSource = null, indication = null, onClick = { haptics.tap(); onClick() })
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val tint = MiuixTheme.colorScheme.onBackgroundVariant
        AppGlyph(icon, tint, size = 11.dp)
        Spacer(Modifier.size(3.dp))
        Text(text = text, color = tint, fontSize = 11.sp)
    }
}

@Composable
internal fun CommentCardRow(item: CommentItem, disliked: Boolean, actions: CommentListViewActions) {
                        CommentRow(
                            // 不再在这里读全局点赞表，否则点一个赞会让整屏评论行重组。
                            // 每行自己在 CommentRow 里用 derivedStateOf 只订阅自己的值。
                            item = item,
                            disliked = disliked,
                            actions = CommentRowActions(
                                onLike = { actions.onLike(item) },
                                onDislike = { actions.onDislike(item) },
                                onReply = { actions.onReply(item) },
                                onLongPress = { bounds, state ->
                                    actions.onMenu(item, state, androidx.compose.ui.geometry.Offset(bounds.left, bounds.top))
                                },
                                onMore = { _, state ->
                                    actions.onMenu(item, state, null)
                                },
                                onOpenReplies = { actions.onOpenReplies(item, 0L) },
                                // 点折叠回复：不弹回复框，直接展开回复页并定位、闪灰。
                                onReplyToReply = { reply -> actions.onOpenReplies(item, reply.rpid) },
                                onLongPressReply = { reply, bounds, state ->
                                    actions.onMenu(reply, state, androidx.compose.ui.geometry.Offset(bounds.left, bounds.top))
                                },
                                onPreviewLike = { reply -> actions.onLike(reply) },
                                onSeek = actions.onSeek,
                                repliesCollapsed = actions.repliesCollapsed(),
                            ),
                        )
}

@Composable
internal fun CommentListCard(
    index: Int, lastIndex: Int, item: CommentItem, state: CommentListViewState, actions: CommentListViewActions,
    flatList: Boolean = false,
) {
    val colors = MiuixTheme.colorScheme
    val end = state.end
    val disliked = state.disliked
                    val isFirst = index == 0
                    val isLast = index == lastIndex && end
                    val shape = teakContainerShape(16.dp, roundTop = isFirst, roundBottom = isLast)
                    val classicComment = com.aritxonly.teakui.theme.TeakUiStyle.isClassic
                    val baseColor = if (flatList) {
                        androidx.compose.ui.graphics.Color.Transparent
                    } else {
                        colors.surfaceContainer
                    }
                    val flashShape = if (flatList || classicComment) {
                        androidx.compose.ui.graphics.RectangleShape
                    } else {
                        shape
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (flatList) {
                                    Modifier.background(baseColor)
                                } else if (classicComment) {
                                    Modifier.drawBehind {
                                        val y = size.height - 1.dp.toPx() / 2f
                                        drawLine(
                                            color = colors.onBackground.copy(alpha = 0.10f),
                                            start = androidx.compose.ui.geometry.Offset(0f, y),
                                            end = androidx.compose.ui.geometry.Offset(size.width, y),
                                            strokeWidth = 1.dp.toPx(),
                                        )
                                    }
                                } else {
                                    Modifier.clip(shape).background(baseColor)
                                },
                            )
                            .commentFlash(item.rpid, flashShape),
                    ) {
                        CommentCardRow(item, disliked[item.rpid] == true, actions)
                    }
}

internal fun androidx.compose.foundation.lazy.LazyListScope.commentSkeletonItems() {
    // 统一改用 Miuix 加载动画。评论区上方已经有 tab/播放器偏移，不能再按整窗高度居中，
    // 固定一块偏上的区域即可，否则图标会落到屏幕下半部分。
    item(key = "comment-loading") {
        androidx.compose.foundation.layout.Box(
            modifier = androidx.compose.ui.Modifier
                .fillMaxWidth()
                .height(180.dp),
            contentAlignment = androidx.compose.ui.Alignment.Center,
        ) {
            com.aritxonly.teakui.chrome.TeakLoadingIndicator(label = "正在加载…")
        }
    }
}

internal fun androidx.compose.foundation.lazy.LazyListScope.commentListFooter(
    state: CommentListViewState, showLoading: Boolean, textColor: androidx.compose.ui.graphics.Color,
) {
    val loadingMore = state.loadingMore
    val comments = state.comments
    val loading = state.loading
    val error = state.error
    if (loadingMore && showLoading) {
        item(key = "loading-more") {
            Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                com.aritxonly.teakui.chrome.TeakLoadingIndicator(label = "正在加载…")
            }
        }
    }

    if (comments.isEmpty() && !loading && error == null) {
        item(key = "empty") {
            Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 60.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "还没有评论",
                    color = textColor,
                    fontSize = 13.sp,
                )
            }
        }
    }

    error?.let { message ->
        item(key = "error") {
            Text(
                text = message,
                modifier = Modifier.padding(vertical = 20.dp, horizontal = 4.dp),
                color = textColor,
                fontSize = 13.sp,
            )
        }
    }
}
