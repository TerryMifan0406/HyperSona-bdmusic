package com.musicfusion.ui.teak

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.musicfusion.ui.components.AlbumArtwork
import com.musicfusion.ui.components.MfIcon
import com.musicfusion.ui.components.MfIconKind
import com.musicfusion.ui.design.AlbumArtworkPalette
import com.musicfusion.ui.model.Playlist
import com.musicfusion.ui.model.Track

@Composable
fun TeakCard(
    modifier: Modifier = Modifier,
    color: Color = LocalTeakColors.current.surfaceContainer,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = TeakShapes.card()
    Column(
        modifier = modifier
            .clip(shape)
            .background(color, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        content = content,
    )
}

@Composable
fun TeakSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val colors = LocalTeakColors.current
    Row(
        modifier = modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = colors.onBackground,
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        if (action != null && onAction != null) {
            Text(
                text = action,
                color = colors.onBackgroundVariant,
                fontSize = 13.sp,
                modifier = Modifier
                    .clip(TeakShapes.pill())
                    .clickable(onClick = onAction)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
fun TeakTrackRow(
    track: Track,
    isCurrent: Boolean,
    artworkBytes: ByteArray?,
    onPlay: () -> Unit,
    onFavorite: () -> Unit,
    modifier: Modifier = Modifier,
    onMore: (() -> Unit)? = null,
    showDivider: Boolean = true,
    sourceLabel: String? = null,
    artworkBitmap: ImageBitmap? = null,
) {
    val colors = LocalTeakColors.current
    Column(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onPlay)
                .padding(horizontal = 2.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AlbumArtwork(
                trackId = track.id,
                title = track.title,
                artworkBytes = artworkBytes,
                artworkBitmap = artworkBitmap,
                size = 48.dp,
                cornerRadius = 12.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    color = if (isCurrent) colors.primary else colors.onBackground,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${track.artist} · ${track.album}",
                    color = colors.onBackgroundVariant,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (sourceLabel != null) {
                    Text("来自$sourceLabel", color = colors.onBackgroundVariant, fontSize = 10.sp)
                }
            }
            TeakIconPillButton(
                icon = if (track.isFavorite) MfIconKind.HEART_FILLED else MfIconKind.HEART,
                contentDescription = if (track.isFavorite) "取消收藏" else "收藏",
                onClick = onFavorite,
                tint = if (track.isFavorite) colors.primary else colors.onBackgroundVariant,
                size = 36.dp,
            )
            if (onMore != null) {
                TeakIconPillButton(
                    icon = MfIconKind.MORE,
                    contentDescription = "更多操作",
                    onClick = onMore,
                    tint = colors.onBackgroundVariant,
                    size = 36.dp,
                )
            }
        }
        if (showDivider) {
            Box(
                Modifier.fillMaxWidth().padding(start = 62.dp)
                    .height(0.5.dp)
                    .background(colors.dividerLine),
            )
        }
    }
}

@Composable
fun TeakButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    style: TeakButtonStyle = TeakButtonStyle.Primary,
) {
    val colors = LocalTeakColors.current
    val background = when (style) {
        TeakButtonStyle.Primary -> if (enabled) colors.primary else colors.surfaceContainerHigh
        TeakButtonStyle.Tonal -> colors.surfaceContainerHigh
        TeakButtonStyle.Glass -> Color.Transparent
        TeakButtonStyle.Destructive -> if (enabled) colors.errorContainer else colors.surfaceContainerHigh
    }
    val content = when (style) {
        TeakButtonStyle.Primary -> colors.onPrimary
        TeakButtonStyle.Tonal -> colors.onBackground
        TeakButtonStyle.Glass -> colors.onBackground
        TeakButtonStyle.Destructive -> colors.error
    }
    val shape = TeakContinuousCornerShape(20.dp)
    Box(
        modifier = modifier
            .heightIn(min = 40.dp)
            .then(
                if (style == TeakButtonStyle.Glass) {
                    Modifier.teakGlass(shape, colors, shadowElevation = 6.dp)
                } else {
                    Modifier.clip(shape).background(background, shape)
                },
            )
            .clip(shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (enabled) content else colors.disabled,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

enum class TeakButtonStyle { Primary, Tonal, Glass, Destructive }

@Composable
fun TeakSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTeakColors.current
    val progress by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "teak_switch",
    )
    Box(
        modifier = modifier
            .size(width = 48.dp, height = 48.dp)
            .toggleable(
                value = checked,
                role = Role.Switch,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onValueChange = onCheckedChange,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                    .size(width = 40.dp, height = 22.dp)
                .clip(TeakShapes.pill())
                .background(if (checked) colors.primary else colors.surfaceContainerHighest)
                    .padding(2.dp),
            contentAlignment = Alignment.CenterStart,
        )
        {
            Box(
                modifier = Modifier
                    .graphicsLayer { translationX = progress * 18.dp.toPx() }
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(Color.White),
            )
        }
    }
}

@Composable
fun TeakGlassToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = LocalTeakColors.current
    Box(
        modifier = modifier
            .clip(TeakShapes.pill())
            .background(
                if (checked) colors.primary else colors.surfaceContainerHigh,
                TeakShapes.pill(),
            )
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) { content() }
}

/** TeakActionSheet / MiuixBottomSheet 的静态实现：顶部 36dp 圆角、56dp 标题行。 */
@Composable
fun TeakBottomSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    title: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!visible) return
    val colors = LocalTeakColors.current
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val progress by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(durationMillis = TeakMotion.sheetEnterMs, easing = FastOutSlowInEasing),
        label = "teak_sheet_enter",
    )
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
        ),
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = progress * 0.55f }
                    .background(Color.Black)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .graphicsLayer {
                        translationY = (1f - progress) * 120.dp.toPx()
                        alpha = progress
                    }
                    .clip(
                        TeakContinuousCornerShape(TeakRadius().sheet.dp),
                    )
                    .background(colors.surfaceContainer)
                    .then(modifier)
                    .padding(bottom = 8.dp),
            ) {
                Box(
                    Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 20.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .align(Alignment.Center)
                            .size(width = 32.dp, height = 4.dp)
                            .clip(TeakShapes.pill())
                            .background(colors.onBackground.copy(alpha = 0.18f)),
                    )
                    TeakIconPillButton(
                        icon = MfIconKind.CLOSE,
                        contentDescription = "关闭",
                        onClick = onDismiss,
                        tint = colors.onBackgroundVariant,
                        size = 36.dp,
                        modifier = Modifier.align(Alignment.CenterStart),
                    )
                    if (title != null) {
                        Text(
                            text = title,
                            color = colors.onBackground,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 48.dp),
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 560.dp)
                        .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
                    content = content,
                )
            }
        }
    }
}

@Composable
fun TeakActionRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: MfIconKind? = null,
    destructive: Boolean = false,
    trailing: String? = null,
) {
    val colors = LocalTeakColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(TeakContinuousCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            MfIcon(
                icon,
                null,
                tint = if (destructive) colors.error else colors.onBackgroundVariant,
                size = 20.dp,
            )
            Spacer(Modifier.width(12.dp))
        }
        Text(
            text = title,
            color = if (destructive) colors.error else colors.onBackground,
            fontSize = 15.sp,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) {
            Text(trailing, color = colors.onBackgroundVariant, fontSize = 13.sp)
        }
    }
}

@Composable
fun TeakDialog(
    visible: Boolean,
    onDismiss: () -> Unit,
    title: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    confirmEnabled: Boolean = true,
    dismissLabel: String = "取消",
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!visible) return
    val colors = LocalTeakColors.current
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .clip(TeakContinuousCornerShape(40.dp))
                .background(colors.surfaceContainer)
                .padding(24.dp),
        ) {
            Text(
                text = title,
                color = colors.onBackground,
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(16.dp))
            content()
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TeakButton(
                    text = dismissLabel,
                    onClick = onDismiss,
                    style = TeakButtonStyle.Tonal,
                    modifier = Modifier.weight(1f),
                )
                TeakButton(
                    text = confirmLabel,
                    onClick = onConfirm,
                    enabled = confirmEnabled,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
fun TeakTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    singleLine: Boolean = true,
    textFieldModifier: Modifier = Modifier,
) {
    val colors = LocalTeakColors.current
    val shape = TeakContinuousCornerShape(16.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surfaceContainerHigh, shape)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        if (value.isEmpty()) {
            Text(placeholder, color = colors.onBackgroundVariant, fontSize = 15.sp)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            textStyle = TextStyle(color = colors.onBackground, fontSize = 15.sp),
            modifier = textFieldModifier.fillMaxWidth(),
        )
    }
}

@Composable
fun TeakSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onFocusChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "搜索本地歌曲、艺术家、专辑",
    focusRequester: androidx.compose.ui.focus.FocusRequester? = null,
    textFieldModifier: Modifier = Modifier,
) {
    val colors = LocalTeakColors.current
    val shape = TeakShapes.pill()
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(shape)
            .background(colors.surfaceContainerHigh)
            .onFocusChanged { onFocusChanged(it.isFocused) }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MfIcon(MfIconKind.SEARCH, null, tint = colors.onBackgroundVariant, size = 18.dp)
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(placeholder, color = colors.onBackgroundVariant, fontSize = 14.sp, maxLines = 1)
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(color = colors.onBackground, fontSize = 14.sp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {}),
                modifier = textFieldModifier
                    .fillMaxWidth()
                    .let { if (focusRequester != null) it.focusRequester(focusRequester) else it },
            )
        }
        if (query.isNotEmpty()) {
            TeakIconPillButton(
                icon = MfIconKind.CLOSE,
                contentDescription = "清除搜索",
                onClick = { onQueryChange("") },
                tint = colors.onBackgroundVariant,
                size = 28.dp,
            )
        }
    }
}

/** TeakUI 进度条：普通滑块保留圆形拖柄，播放器主进度使用细轨道和柔光进度头。 */
@Composable
fun TeakProgressSlider(
    progress: Float,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    activeColor: Color? = null,
    glow: Boolean = false,
) {
    val colors = LocalTeakColors.current
    val progressColor = activeColor ?: colors.primary
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val shown = if (dragging) dragValue else progress.coerceIn(0f, 1f)
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(if (glow) 32.dp else 24.dp)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    onSeek((offset.x / size.width.toFloat()).coerceIn(0f, 1f))
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        dragging = true
                        dragValue = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    },
                    onDragEnd = {
                        dragging = false
                        onSeek(dragValue)
                    },
                    onDragCancel = { dragging = false },
                ) { change, _ ->
                    dragValue = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                    change.consume()
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val centerY = size.height / 2
            if (glow) {
                // Compact luminous seek track: the reference uses a continuous capsule,
                // with the progress endpoint providing the only bright focal point.
                val trackStart = 2.dp.toPx()
                val trackEnd = size.width - 2.dp.toPx()
                val usable = (trackEnd - trackStart).coerceAtLeast(1f)
                val x = trackStart + usable * shown
                val trackWidth = 6.dp.toPx()
                drawLine(
                    color = colors.onBackground.copy(alpha = 0.16f),
                    start = Offset(trackStart, centerY),
                    end = Offset(trackEnd, centerY),
                    strokeWidth = trackWidth,
                    cap = StrokeCap.Round,
                )
                if (shown > 0f) {
                    drawLine(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                progressColor.copy(alpha = 0.82f),
                                Color.White.copy(alpha = 0.96f),
                            ),
                            startX = trackStart,
                            endX = x.coerceAtLeast(trackStart + 1f),
                        ),
                        start = Offset(trackStart, centerY),
                        end = Offset(x, centerY),
                        strokeWidth = trackWidth,
                        cap = StrokeCap.Round,
                    )
                    val glowRadius = 12.dp.toPx()
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.54f),
                                progressColor.copy(alpha = 0.26f),
                                Color.Transparent,
                            ),
                            center = Offset(x, centerY),
                            radius = glowRadius,
                        ),
                        radius = glowRadius,
                        center = Offset(x, centerY),
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.98f),
                        radius = 2.5.dp.toPx(),
                        center = Offset(x, centerY),
                    )
                }
                return@Canvas
            }
            val thumbRadius = 7.dp.toPx()
            val trackStart = thumbRadius
            val trackEnd = size.width - thumbRadius
            val usable = (trackEnd - trackStart).coerceAtLeast(1f)
            val x = trackStart + usable * shown
            drawLine(
                color = colors.onBackground.copy(alpha = 0.10f),
                start = Offset(trackStart, centerY),
                end = Offset(trackEnd, centerY),
                strokeWidth = 4.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawLine(
                color = progressColor.copy(alpha = if (glow) 0.28f else 1f),
                start = Offset(trackStart, centerY),
                end = Offset(x, centerY),
                strokeWidth = if (glow) 11.dp.toPx() else 4.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        progressColor.copy(alpha = 0.70f),
                        progressColor,
                        Color.White.copy(alpha = 0.94f),
                    ),
                    startX = trackStart,
                    endX = x.coerceAtLeast(trackStart + 1f),
                ),
                start = Offset(trackStart, centerY),
                end = Offset(x, centerY),
                strokeWidth = 4.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawCircle(color = Color.White, radius = thumbRadius, center = Offset(x, centerY))
            drawCircle(
                color = colors.shadow.copy(alpha = 0.12f),
                radius = thumbRadius,
                center = Offset(x, centerY),
                style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()),
            )
        }
    }
}

@Composable
fun TeakSkeleton(
    modifier: Modifier = Modifier,
    height: androidx.compose.ui.unit.Dp = 16.dp,
    shape: androidx.compose.ui.graphics.Shape = TeakContinuousCornerShape(8.dp),
) {
    val colors = LocalTeakColors.current
    Box(
        modifier
            .height(height)
            .clip(shape)
            .background(colors.surfaceContainerHigh),
    )
}

@Composable
fun TeakPlaylistCard(
    playlist: Playlist,
    trackCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onDelete: (() -> Unit)? = null,
) {
    val colors = LocalTeakColors.current
    Column(modifier.clickable(onClick = onClick)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(TeakContinuousCornerShape(20.dp))
                .background(Brush.linearGradient(AlbumArtworkPalette.forId(playlist.id)))
                .padding(14.dp),
        ) {
            MfIcon(MfIconKind.MUSIC, null, tint = Color.White.copy(alpha = 0.92f), size = 34.dp)
            if (onDelete != null) {
                TeakIconPillButton(
                    icon = MfIconKind.CLOSE,
                    contentDescription = "删除歌单",
                    onClick = onDelete,
                    tint = Color.White,
                    size = 30.dp,
                    iconSize = 16.dp,
                    modifier = Modifier.align(Alignment.TopEnd),
                )
            }
            Text(
                "$trackCount 首",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 11.5.sp,
                modifier = Modifier.align(Alignment.BottomStart),
            )
        }
        Spacer(Modifier.height(7.dp))
        Text(
            playlist.name,
            color = colors.onBackground,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun TeakAlbumCard(
    album: String,
    artist: String,
    track: Track,
    artworkBytes: ByteArray?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTeakColors.current
    Column(modifier.clickable(onClick = onClick)) {
        BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1f)) {
            AlbumArtwork(
                trackId = track.id,
                title = album,
                artworkBytes = artworkBytes,
                size = maxWidth,
                cornerRadius = 20.dp,
            )
        }
        Spacer(Modifier.height(7.dp))
        Text(
            album,
            color = colors.onBackground,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            artist,
            color = colors.onBackgroundVariant,
            fontSize = 11.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun TeakEmptyState(
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val colors = LocalTeakColors.current
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, color = colors.onBackground, fontSize = 17.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(6.dp))
        Text(
            text = description,
            color = colors.onBackgroundVariant,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            lineHeight = 19.sp,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            TeakButton(actionLabel, onAction, style = TeakButtonStyle.Tonal)
        }
    }
}
