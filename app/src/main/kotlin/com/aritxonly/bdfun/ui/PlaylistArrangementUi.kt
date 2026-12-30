package com.aritxonly.bdfun.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.animateBounds
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt
import com.aritxonly.bdfun.account.PlaylistArrangement
import com.aritxonly.bdfun.account.PlaylistBatch
import com.aritxonly.bdfun.account.PlaylistSortMode
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.material.TeakSlotButton
import com.aritxonly.teakui.modal.TeakActionSheet
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.LocalContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal fun PlaylistSortMode.uiLabel(): String = when (this) {
    PlaylistSortMode.CUSTOM -> "自定义顺序"
    PlaylistSortMode.ALPHABETICAL_ASC -> "首字母 A → Z"
    PlaylistSortMode.ALPHABETICAL_DESC -> "首字母 Z → A"
    PlaylistSortMode.ADDED_ASC -> "添加时间 早 → 晚"
    PlaylistSortMode.ADDED_DESC -> "添加时间 晚 → 早"
}

internal fun PlaylistSortMode.uiDescription(): String = when (this) {
    PlaylistSortMode.CUSTOM -> "按手动拖动设置的顺序排列"
    PlaylistSortMode.ALPHABETICAL_ASC -> "按歌曲名首字母从 A 到 Z"
    PlaylistSortMode.ALPHABETICAL_DESC -> "按歌曲名首字母从 Z 到 A"
    PlaylistSortMode.ADDED_ASC -> "按加入歌单的时间从早到晚"
    PlaylistSortMode.ADDED_DESC -> "按加入歌单的时间从晚到早"
}

@Composable
internal fun playlistSortModeIcon(mode: PlaylistSortMode): ImageVector = when (mode) {
    PlaylistSortMode.CUSTOM -> teakIcons.More
    PlaylistSortMode.ALPHABETICAL_ASC -> teakIcons.Filter
    PlaylistSortMode.ALPHABETICAL_DESC -> teakIcons.Filter
    PlaylistSortMode.ADDED_ASC -> teakIcons.Recent
    PlaylistSortMode.ADDED_DESC -> teakIcons.Recent
}

@Composable
private fun SortModeOptionRow(
    mode: PlaylistSortMode,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val background by animateColorAsState(
        targetValue = if (selected) lerp(colors.surfaceContainer, colors.primary, 0.14f) else colors.surfaceContainer,
        animationSpec = tween(220),
        label = "playlist_sort_option_bg",
    )
    Row(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(background)
            .clickable(onClick = onSelect)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppGlyph(
            playlistSortModeIcon(mode),
            tint = if (selected) colors.primary else colors.onBackgroundVariant,
            size = 19.dp,
        )
        Column(Modifier.weight(1f).padding(start = 11.dp)) {
            Text(
                mode.uiLabel(),
                color = if (selected) colors.primary else colors.onBackground,
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            )
            Text(
                mode.uiDescription(),
                color = colors.onBackgroundVariant,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        AnimatedVisibility(
            visible = selected,
            enter = fadeIn(tween(180)) + scaleIn(tween(200), initialScale = 0.7f),
            exit = fadeOut(tween(120)) + scaleOut(tween(140), targetScale = 0.7f),
        ) {
            AppGlyph(teakIcons.Ok, tint = colors.primary, size = 18.dp)
        }
    }
}

@Composable
private fun SortModeOptions(
    selected: PlaylistSortMode?,
    onSelect: (PlaylistSortMode) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        PlaylistSortMode.entries.forEach { mode ->
            SortModeOptionRow(
                mode = mode,
                selected = mode == selected,
                onSelect = { onSelect(mode) },
            )
        }
    }
}

@Composable
internal fun PlaylistSortSheet(
    visible: Boolean,
    arrangement: PlaylistArrangement,
    trackCount: Int,
    onDismiss: () -> Unit,
    onSelectAllMode: (PlaylistSortMode) -> Unit,
    onEnterBatchEditing: () -> Unit,
    onReset: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val commonMode = arrangement.batches.map { it.mode }.distinct().singleOrNull()
    TeakActionSheet(visible = visible, onDismiss = onDismiss, title = "排序与分批") {
        Text(
            "共 $trackCount 首歌曲 · ${arrangement.batches.size.coerceAtLeast(1)} 个批次",
            color = colors.onBackgroundVariant,
            fontSize = 12.sp,
        )
        Spacer(Modifier.height(12.dp))
        Text("整单排序", color = colors.onBackground, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Text(
            if (commonMode == null) "不同批次排序不同，选择后将统一应用到全部批次"
            else "应用到歌单内全部批次，每批也可单独修改",
            color = colors.onBackgroundVariant,
            fontSize = 11.sp,
            modifier = Modifier.padding(top = 3.dp, bottom = 9.dp),
        )
        SortModeOptions(selected = commonMode, onSelect = onSelectAllMode)
        Spacer(Modifier.height(16.dp))
        TeakSlotButton(
            onClick = onEnterBatchEditing,
            modifier = Modifier.fillMaxWidth(),
            minHeight = 46.dp,
        ) {
            AppGlyph(teakIcons.Playlist, tint = LocalContentColor.current, size = 18.dp)
            Spacer(Modifier.width(7.dp))
            Text("进入分批管理", fontSize = 14.sp)
        }
        Spacer(Modifier.height(8.dp))
        TeakSlotButton(
            onClick = onReset,
            modifier = Modifier.fillMaxWidth(),
            minHeight = 44.dp,
        ) {
            AppGlyph(teakIcons.Reset, tint = LocalContentColor.current, size = 17.dp)
            Spacer(Modifier.width(7.dp))
            Text("恢复默认排序与分批", fontSize = 14.sp)
        }
    }
}

@Composable
internal fun PlaylistBatchModeSheet(
    visible: Boolean,
    batchName: String,
    selectedMode: PlaylistSortMode,
    onDismiss: () -> Unit,
    onSelect: (PlaylistSortMode) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    TeakActionSheet(visible = visible, onDismiss = onDismiss, title = "批次排序") {
        Text(
            "批次「$batchName」",
            color = colors.onBackgroundVariant,
            fontSize = 12.sp,
            modifier = Modifier.padding(bottom = 10.dp),
        )
        SortModeOptions(selected = selectedMode, onSelect = onSelect)
    }
}

@Composable
internal fun PlaylistBatchRenameSheet(
    visible: Boolean,
    initialName: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    var draft by remember(visible, initialName) { mutableStateOf(initialName) }
    TeakActionSheet(visible = visible, onDismiss = onDismiss, title = "重命名批次") {
        BasicTextField(
            value = draft,
            onValueChange = { draft = it.take(40) },
            singleLine = true,
            textStyle = TextStyle(color = colors.onSurface, fontSize = 15.sp),
            cursorBrush = SolidColor(colors.primary),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                Box(
                    modifier = Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surfaceContainerHigh)
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                ) {
                    if (draft.isEmpty()) {
                        Text("输入批次名称", color = colors.onBackgroundVariant, fontSize = 14.sp)
                    }
                    inner()
                }
            },
        )
        Spacer(Modifier.height(14.dp))
        TeakSlotButton(
            onClick = { onSave(draft) },
            enabled = draft.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
            minHeight = 46.dp,
        ) {
            AppGlyph(teakIcons.Ok, tint = LocalContentColor.current, size = 17.dp)
            Spacer(Modifier.width(6.dp))
            Text("保存名称", fontSize = 14.sp)
        }
    }
}

internal val PlaylistBatchHeaderHeight = 30.dp
internal val PlaylistSplitPointHeight = 26.dp

internal data class PlaylistBatchHeaderActions(
    val onRename: () -> Unit,
    val onEditMode: () -> Unit,
    val onMergePrevious: () -> Unit,
    val onSelectAll: () -> Unit,
    val onDragStart: (Float) -> Unit,
    val onDrag: (Float) -> Unit,
    val onDragEnd: () -> Unit,
)

@Composable
internal fun PlaylistBatchHeader(
    batch: PlaylistBatch,
    batchIndex: Int,
    trackCount: Int,
    actions: PlaylistBatchHeaderActions,
    managing: Boolean,
    dragging: Boolean = false,
    selectable: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    val lineColor by animateColorAsState(
        targetValue = if (managing && dragging) colors.primary else colors.outline.copy(alpha = 0.45f),
        animationSpec = tween(160),
        label = "playlist_batch_line",
    )
    if (!managing) {
        Row(
            modifier = modifier.fillMaxWidth().height(PlaylistBatchHeaderHeight).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "${batchIndex + 1}. ${batch.name}",
                color = colors.onBackground,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                "· ${batch.mode.uiLabel()} · $trackCount 首",
                color = colors.onBackgroundVariant,
                fontSize = 10.sp,
                maxLines = 1,
            )
            if (selectable) {
                Spacer(Modifier.width(6.dp))
                Text(
                    "全选",
                    color = colors.primary,
                    fontSize = 10.sp,
                    maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(4.dp))
                        .clickable(onClick = actions.onSelectAll)
                        .padding(vertical = 4.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f).height(1.dp).background(lineColor))
        }
        return
    }
    val haptics = LocalHapticFeedback.current
    val latestActions by rememberUpdatedState(actions)
    var lineTopRoot by remember(batch.id) { mutableFloatStateOf(0f) }
    Row(
        modifier = modifier.fillMaxWidth().height(PlaylistBatchHeaderHeight).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "${batchIndex + 1}. ${batch.name}",
            color = if (dragging) colors.primary else colors.onBackground,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
                .clip(RoundedCornerShape(4.dp))
                .clickable(onClick = actions.onRename)
                .padding(vertical = 4.dp),
        )
        Spacer(Modifier.width(4.dp))
        Text(
            "· ${batch.mode.uiLabel()}",
            color = if (dragging) colors.primary else colors.onBackgroundVariant,
            fontSize = 10.sp,
            maxLines = 1,
            modifier = Modifier.clip(RoundedCornerShape(4.dp))
                .clickable(onClick = actions.onEditMode)
                .padding(vertical = 4.dp),
        )
        if (batchIndex > 0) {
            Spacer(Modifier.width(4.dp))
            Text(
                "合并",
                color = colors.onBackgroundVariant,
                fontSize = 10.sp,
                maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(4.dp))
                    .clickable(onClick = actions.onMergePrevious)
                    .padding(vertical = 4.dp),
            )
        }
        if (selectable) {
            Spacer(Modifier.width(4.dp))
            Text(
                "全选",
                color = colors.primary,
                fontSize = 10.sp,
                maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(4.dp))
                    .clickable(onClick = actions.onSelectAll)
                    .padding(vertical = 4.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        Box(
            modifier = Modifier.weight(1f).height(PlaylistBatchHeaderHeight)
                .onGloballyPositioned { lineTopRoot = it.positionInRoot().y }
                .pointerInput(batch.id) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { offset ->
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            latestActions.onDragStart(lineTopRoot + offset.y)
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            latestActions.onDrag(dragAmount.y)
                        },
                        onDragEnd = { latestActions.onDragEnd() },
                        onDragCancel = { latestActions.onDragEnd() },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(lineColor))
        }
        Spacer(Modifier.width(4.dp))
        Text("$trackCount 首", color = colors.onBackgroundVariant, fontSize = 10.sp)
    }
}

@Composable
internal fun PlaylistSplitPointRow(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = modifier.fillMaxWidth().height(PlaylistSplitPointHeight)
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "+ 在此分段",
            color = colors.primary.copy(alpha = 0.90f),
            fontSize = 10.sp,
            maxLines = 1,
        )
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f).height(1.dp).background(colors.outline.copy(alpha = 0.45f)))
    }
}

@Composable
internal fun PlaylistBatchRail(
    batchIds: List<String>,
    activeIndex: Int,
    selectedBatchId: String?,
    frozenDistances: Map<String, Int>?,
    labelName: String?,
    onJump: (Int) -> Unit,
    onSwipeSelect: (Int) -> Unit,
    onSelectedDragStep: (Int) -> Unit,
    onSelectedTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val count = batchIds.size.coerceAtLeast(1)
    val safeActive = activeIndex.coerceIn(0, count - 1)
    val swipeThresholdPx = with(density) { 22.dp.toPx() }
    val boundsTransform = remember {
        BoundsTransform { _, _ ->
            spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
        }
    }
    BoxWithConstraints(modifier = modifier) {
        val railHeight = (count * 18).dp
            .coerceAtMost(maxHeight * 0.58f)
            .coerceAtLeast(24.dp)
        val slotHeight = railHeight / count
        val slotHeightPx = with(density) { slotHeight.toPx() }.coerceAtLeast(1f)
        val railTop = (maxHeight - railHeight) / 2
        val tooltipY by animateDpAsState(
            targetValue = (railTop + slotHeight * (safeActive + 0.5f) - 15.dp).coerceAtLeast(0.dp),
            animationSpec = spring(dampingRatio = 0.86f, stiffness = 520f),
            label = "playlist_rail_tooltip_y",
        )
        Box(Modifier.align(Alignment.CenterEnd).height(railHeight).width(40.dp)) {
            LookaheadScope {
                val lookaheadScope = this
                Column(Modifier.fillMaxWidth().height(railHeight)) {
                    batchIds.forEachIndexed { index, id ->
                        val distance = frozenDistances?.get(id) ?: abs(index - safeActive)
                        val targetWidth = when (distance) {
                            0 -> 22.dp
                            1 -> 15.dp
                            2 -> 10.dp
                            else -> 6.dp
                        }
                        val targetColor = when {
                            distance == 0 -> colors.primary
                            distance == 1 -> colors.onBackgroundVariant.copy(alpha = 0.72f)
                            else -> colors.onBackgroundVariant.copy(alpha = 0.42f)
                        }
                        key(id) {
                            val barWidth by animateDpAsState(
                                targetValue = targetWidth,
                                animationSpec = spring(dampingRatio = 0.84f, stiffness = 420f),
                                label = "playlist_rail_bar_$index",
                            )
                            val barColor by animateColorAsState(
                                targetValue = targetColor,
                                animationSpec = tween(180),
                                label = "playlist_rail_bar_color_$index",
                            )
                            val swipeSelectModifier = if (
                                selectedBatchId == null && labelName == null && index == safeActive
                            ) {
                                Modifier.pointerInput(id, index, selectedBatchId, labelName) {
                                    var totalX = 0f
                                    var triggered = false
                                    detectHorizontalDragGestures(
                                        onDragStart = { totalX = 0f; triggered = false },
                                        onHorizontalDrag = { change, dragAmount ->
                                            change.consume()
                                            if (!triggered) {
                                                totalX += dragAmount
                                                if (totalX < -swipeThresholdPx) {
                                                    triggered = true
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    onSwipeSelect(index)
                                                }
                                            }
                                        },
                                    )
                                }
                            } else {
                                Modifier
                            }
                            val selectedDragModifier = if (selectedBatchId == id) {
                                Modifier.pointerInput(id, slotHeightPx) {
                                    var accumulated = 0f
                                    detectVerticalDragGestures(
                                        onDragStart = { accumulated = 0f },
                                        onVerticalDrag = { change, dragAmount ->
                                            change.consume()
                                            accumulated += dragAmount
                                            while (accumulated > slotHeightPx) {
                                                accumulated -= slotHeightPx
                                                onSelectedDragStep(1)
                                            }
                                            while (accumulated < -slotHeightPx) {
                                                accumulated += slotHeightPx
                                                onSelectedDragStep(-1)
                                            }
                                        },
                                    )
                                }
                            } else {
                                Modifier
                            }
                            Box(
                                modifier = Modifier.weight(1f).fillMaxWidth()
                                    .animateBounds(
                                        lookaheadScope = lookaheadScope,
                                        boundsTransform = boundsTransform,
                                    )
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable {
                                        if (selectedBatchId == id) onSelectedTap() else onJump(index)
                                    }
                                    .then(swipeSelectModifier)
                                    .then(selectedDragModifier),
                                contentAlignment = Alignment.CenterEnd,
                            ) {
                                Box(
                                    Modifier.width(barWidth).height(2.dp)
                                        .clip(RoundedCornerShape(50)).background(barColor),
                                )
                            }
                        }
                    }
                }
            }
        }
        AnimatedVisibility(
            visible = labelName != null,
            enter = fadeIn(tween(140)) + slideInHorizontally(tween(180)) { it / 3 },
            exit = fadeOut(tween(110)) + slideOutHorizontally(tween(140)) { it / 3 },
            modifier = Modifier.align(Alignment.TopEnd).offset(y = tooltipY).padding(end = 50.dp),
        ) {
            Box(
                modifier = Modifier.clip(RoundedCornerShape(50))
                    .background(Color(0xE61E1E20))
                    .padding(horizontal = 11.dp, vertical = 6.dp),
            ) {
                Text(
                    labelName.orEmpty(),
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 160.dp),
                )
            }
        }
    }
}
