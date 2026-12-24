package com.musicfusion.ui.teak

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musicfusion.ui.components.MfIcon
import com.musicfusion.ui.components.MfIconKind
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

data class TeakTabItem(
    val key: String,
    val label: String,
    val icon: MfIconKind,
    val selectedIcon: MfIconKind = icon,
)

enum class TeakTabLayout { Horizontal, Stacked }

private object TeakFloatingTabMotionDefaults {
    const val MaximumStretch = 0.18f
    const val FullStretchTabsPerSecond = 8f
    const val SelectedIconPressedScale = 0.90f
}

internal fun teakFloatingTabStretch(
    velocityPxPerSecond: Float,
    tabWidthPx: Float,
): Float {
    if (tabWidthPx <= 0f) return 0f
    val tabsPerSecond = abs(velocityPxPerSecond) / tabWidthPx
    return (
        tabsPerSecond /
            TeakFloatingTabMotionDefaults.FullStretchTabsPerSecond *
            TeakFloatingTabMotionDefaults.MaximumStretch
        ).coerceIn(0f, TeakFloatingTabMotionDefaults.MaximumStretch)
}

internal fun teakFloatingTabTarget(
    position: Float,
    tabCount: Int,
): Int {
    if (tabCount <= 0) return 0
    return position.roundToInt().coerceIn(0, tabCount - 1)
}

internal fun teakFloatingTabTransformOriginX(
    velocityPxPerSecond: Float,
    stretch: Float,
): Float {
    if (stretch <= 0f || velocityPxPerSecond == 0f) return 0.5f
    val direction = if (velocityPxPerSecond > 0f) 1f else -1f
    val normalized = (stretch / TeakFloatingTabMotionDefaults.MaximumStretch).coerceIn(0f, 1f)
    return (0.5f + direction * normalized * 0.35f).coerceIn(0.15f, 0.85f)
}

private class TeakFloatingSelectionSync {
    private var committedIndex: Int? = null

    fun markCommitted(index: Int) {
        committedIndex = index
    }

    fun shouldAnimate(index: Int): Boolean {
        if (committedIndex == index) {
            committedIndex = null
            return false
        }
        committedIndex = null
        return true
    }
}

@Stable
private class TeakFloatingTabMotionState(initialIndex: Int) {
    val position = Animatable(initialIndex.toFloat(), visibilityThreshold = 0.001f)
    private var directPosition: Float? by mutableStateOf(null)
    private val selectionSync = TeakFloatingSelectionSync()

    val visualPosition: Float
        get() = directPosition ?: position.value

    var isPressed by mutableStateOf(false)
        private set
    var isDragging by mutableStateOf(false)
        private set

    fun press() {
        isPressed = true
    }

    fun startDrag() {
        directPosition = position.value
        isDragging = true
    }

    fun dragTo(
        positionInTabs: Float,
        tabCount: Int,
    ) {
        if (tabCount <= 0) return
        directPosition = positionInTabs.coerceIn(0f, (tabCount - 1).toFloat())
    }

    fun finishGesture(targetIndex: Int) {
        selectionSync.markCommitted(targetIndex)
        isPressed = false
        isDragging = false
    }

    fun cancelGesture() {
        isPressed = false
        isDragging = false
    }

    suspend fun settleTo(index: Int) {
        directPosition?.let { dragged ->
            position.snapTo(dragged)
            directPosition = null
        }
        position.animateTo(
            targetValue = index.toFloat(),
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
        )
    }

    suspend fun syncExternalSelection(index: Int) {
        if (directPosition != null) return
        if (!selectionSync.shouldAnimate(index)) return
        if (abs(position.value - index) > 0.001f) settleTo(index)
    }
}

/**
 * 首页悬浮胶囊底栏。
 *
 * 几何与动效来自 TeakUI `TeakFloatingTabBar` / `TeakFloatingTabMotion`：
 * 高度 54dp、四周内边距 4dp、最大宽 320dp、单项最大 78dp、
 * 图标 24dp、选中椭圆与外层胶囊同心，弹簧 LowBouncy / MediumLow。
 * 拖动只更新选中块图层，交互期间暂停背景采样以保持帧率。
 */
@Composable
fun TeakFloatingTabBar(
    items: List<TeakTabItem>,
    selectedKey: String,
    onItemSelected: (TeakTabItem) -> Unit,
    modifier: Modifier = Modifier,
    layout: TeakTabLayout = TeakTabLayout.Stacked,
    selectedContentColor: Color = LocalTeakColors.current.onBackground,
) {
    if (items.isEmpty()) return
    val colors = LocalTeakColors.current
    val selectedIndex = items.indexOfFirst { it.key == selectedKey }.coerceAtLeast(0)
    val currentSelectedIndex by rememberUpdatedState(selectedIndex)
    val currentOnItemSelected by rememberUpdatedState(onItemSelected)
    val motion = remember { TeakFloatingTabMotionState(selectedIndex) }
    val scope = rememberCoroutineScope()
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    LaunchedEffect(selectedIndex) {
        motion.syncExternalSelection(selectedIndex)
    }

    BoxWithConstraints(
        modifier = modifier
            .widthIn(max = minOf(380.dp, 80.dp * items.size))
            .fillMaxWidth()
            .height(54.dp),
    ) {
        val itemWidth = maxWidth / items.size
        val itemWidthPx = with(LocalDensity.current) { itemWidth.toPx() }
        val indicatorScale by animateFloatAsState(
            targetValue = if (motion.isPressed) TeakMotion.pressedTabScale else 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMedium,
            ),
            label = "teak_tab_indicator_press",
        )
        Box(
            modifier = Modifier
                .fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(TeakShapes.pill())
                    .teakGlass(
                        shape = TeakShapes.pill(),
                        colors = colors,
                        tint = if (colors.isDark) {
                            colors.surfaceContainer.copy(alpha = 0.76f)
                        } else {
                            Color.White.copy(alpha = 0.74f)
                        },
                        shadowElevation = if (colors.isDark) 12.dp else 10.dp,
                        glassRadius = 999.dp,
                        glassRole = TeakGlassRole.FloatingBar,
                        sampleBackdrop = !motion.isDragging,
                    ),
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(TeakShapes.pill())
                    .border(
                        width = 0.9.dp,
                        brush = Brush.linearGradient(
                            listOf(
                                Color.White.copy(alpha = if (colors.isDark) 0.24f else 0.72f),
                                colors.primary.copy(alpha = 0.16f),
                                Color.Transparent,
                                Color.White.copy(alpha = if (colors.isDark) 0.10f else 0.34f),
                            ),
                        ),
                        shape = TeakShapes.pill(),
                    ),
            )
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(TeakShapes.pill())
                    .padding(4.dp),
            ) {
                val tabItemWidth = maxWidth / items.size
                val tabItemWidthPx = with(LocalDensity.current) { tabItemWidth.toPx() }
                val selectionWidth = tabItemWidth
                val selectionWidthPx = with(LocalDensity.current) { selectionWidth.toPx() }
                Box(
                    modifier = Modifier
                        .width(selectionWidth)
                        .fillMaxHeight()
                        .graphicsLayer {
                            translationX =
                                tabItemWidthPx * motion.visualPosition +
                                tabItemWidthPx / 2f -
                                selectionWidthPx / 2f
                            scaleY = indicatorScale
                        }
                        .clip(TeakShapes.pill())
                        .background(
                            if (colors.isDark) {
                                Color.White.copy(alpha = 0.22f)
                            } else {
                                Color.Black.copy(alpha = 0.09f)
                            },
                        ),
                )
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(items.size, tabItemWidthPx, isLtr) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val indicatorStartPx = if (isLtr) {
                                    motion.visualPosition * tabItemWidthPx
                                } else {
                                    (items.lastIndex - motion.visualPosition) * tabItemWidthPx
                                }
                                if (down.position.x !in indicatorStartPx..(indicatorStartPx + tabItemWidthPx)) {
                                    return@awaitEachGesture
                                }

                                motion.press()
                                val downX = down.position.x
                                val startPosition = motion.visualPosition
                                var dragging = false
                                var cancelled = false

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                    if (change == null) {
                                        cancelled = true
                                        break
                                    }
                                    val totalDragPx = change.position.x - downX
                                    if (!dragging && abs(totalDragPx) > viewConfiguration.touchSlop) {
                                        dragging = true
                                        motion.startDrag()
                                    }
                                    if (dragging) {
                                        change.consume()
                                        val logicalDirection = if (isLtr) 1f else -1f
                                        motion.dragTo(
                                            positionInTabs = startPosition +
                                                totalDragPx / tabItemWidthPx * logicalDirection,
                                            tabCount = items.size,
                                        )
                                    }
                                    if (!change.pressed) break
                                }

                                if (dragging && !cancelled) {
                                    val targetIndex = teakFloatingTabTarget(
                                        position = motion.visualPosition,
                                        tabCount = items.size,
                                    )
                                    motion.finishGesture(targetIndex)
                                    scope.launch { motion.settleTo(targetIndex) }
                                    currentOnItemSelected(items[targetIndex])
                                } else {
                                    motion.cancelGesture()
                                    if (cancelled) {
                                        scope.launch { motion.settleTo(currentSelectedIndex) }
                                    }
                                }
                            }
                        }
                        .selectableGroup(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items.forEachIndexed { index, item ->
                        val selected = index == selectedIndex
                        val interaction = remember { MutableInteractionSource() }
                        val contentColor by animateColorAsState(
                            targetValue = if (selected) selectedContentColor else colors.onBackground,
                            label = "teak_tab_content_color",
                        )
                        val iconScale by animateFloatAsState(
                            targetValue = if (selected && motion.isPressed) {
                                TeakFloatingTabMotionDefaults.SelectedIconPressedScale
                            } else {
                                1f
                            },
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium,
                            ),
                            label = "teak_tab_icon_press",
                        )
                        Column(
                            modifier = Modifier
                                .width(tabItemWidth)
                                .fillMaxHeight()
                                .testTag("teak-tab-${item.key.lowercase()}")
                                .clip(TeakShapes.pill())
                                .selectable(
                                    selected = selected,
                                    role = Role.Tab,
                                    interactionSource = interaction,
                                    indication = null,
                                    onClick = { onItemSelected(item) },
                                )
                                .padding(horizontal = 2.dp, vertical = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            MfIcon(
                                if (selected) item.selectedIcon else item.icon,
                                item.label,
                                tint = contentColor,
                                size = 24.dp,
                                modifier = Modifier.graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                },
                            )
                            if (layout == TeakTabLayout.Stacked) {
                                androidx.compose.material3.Text(
                                    text = item.label,
                                    color = contentColor,
                                    fontSize = 10.sp,
                                    lineHeight = 11.sp,
                                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Tablet variant of the Teak navigation language. It keeps the same selected
 * pill, icon weight and glass material as the floating phone bar without
 * falling back to Material3 NavigationRail.
 */
@Composable
fun TeakGlassNavigationRail(
    items: List<TeakTabItem>,
    selectedKey: String,
    onItemSelected: (TeakTabItem) -> Unit,
    modifier: Modifier = Modifier,
    footer: @Composable ColumnScope.() -> Unit = {},
) {
    val colors = LocalTeakColors.current
    Box(
        modifier = modifier
            .width(96.dp)
            .fillMaxHeight()
            .padding(horizontal = 8.dp, vertical = 72.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .teakGlass(
                    shape = TeakContinuousCornerShape(32.dp),
                    colors = colors,
                    shadowElevation = if (colors.isDark) 11.dp else 10.dp,
                )
                .padding(horizontal = 6.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            items.forEach { item ->
                val selected = item.key == selectedKey
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .testTag("teak-rail-${item.key.lowercase()}")
                        .clip(TeakShapes.pill())
                        .background(
                            if (selected) colors.primaryContainer.copy(alpha = 0.78f)
                            else Color.Transparent,
                        )
                        .clickable { onItemSelected(item) }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        MfIcon(
                            kind = if (selected) item.selectedIcon else item.icon,
                            contentDescription = item.label,
                            tint = if (selected) colors.primary else colors.onBackgroundVariant,
                            size = 25.dp,
                        )
                        androidx.compose.material3.Text(
                            text = item.label,
                            color = if (selected) colors.primary else colors.onBackgroundVariant,
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            footer()
        }
    }
}

/** 二级页玻璃 Tab：TeakPagerTabs 的 40dp / 60dp / 32dp / 13sp / 弹簧 400·30 配方。 */
@Composable
fun TeakPagerTabs(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    itemWidth: Dp = 60.dp,
) {
    if (options.isEmpty()) return
    val colors = LocalTeakColors.current
    val scope = rememberCoroutineScope()
    val position = remember { Animatable(selected.toFloat()) }
    var directPosition by remember { mutableStateOf<Float?>(null) }
    var dragging by remember { mutableStateOf(false) }
    val itemWidthPx = with(LocalDensity.current) { itemWidth.toPx() }
    LaunchedEffect(selected, options.size) {
        if (directPosition == null) {
            position.animateTo(
                targetValue = selected.coerceIn(0, options.lastIndex).toFloat(),
                animationSpec = spring(
                    dampingRatio = 0.75f,
                    stiffness = TeakMotion.tabIndicatorStiffness,
                ),
            )
        }
    }
    Box(
        modifier = modifier
            .height(40.dp)
            .width(itemWidth * options.size + 8.dp)
            .teakGlass(
                TeakShapes.pill(),
                colors,
                tint = if (colors.isDark) {
                    colors.surfaceContainer.copy(alpha = 0.76f)
                } else {
                    Color.White.copy(alpha = 0.74f)
                },
                shadowElevation = 6.dp,
                glassRadius = 999.dp,
                glassRole = TeakGlassRole.FloatingBar,
                sampleBackdrop = !dragging,
            )
            .padding(4.dp)
            .pointerInput(options.size, itemWidth) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (itemWidthPx <= 0f) return@awaitEachGesture
                    val startPosition = directPosition ?: position.value
                    val downX = down.position.x
                    val velocityTracker = VelocityTracker()
                    velocityTracker.addPosition(down.uptimeMillis, down.position)
                    var gestureDragging = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null) break
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        val dx = change.position.x - downX
                        if (!gestureDragging && abs(dx) > viewConfiguration.touchSlop) {
                            gestureDragging = true
                            dragging = true
                            directPosition = startPosition
                        }
                        if (gestureDragging) {
                            change.consume()
                            directPosition = (startPosition + dx / itemWidthPx)
                                .coerceIn(0f, options.lastIndex.toFloat())
                        }
                        if (!change.pressed) break
                    }
                    if (gestureDragging) {
                        val velocity = velocityTracker.calculateVelocity().x
                        val currentPosition = directPosition ?: position.value
                        val projected = currentPosition + (velocity / (itemWidth.toPx() * 8f)).coerceIn(-1f, 1f)
                        val target = projected.roundToInt().coerceIn(0, options.lastIndex)
                        val releasedPosition = currentPosition
                        directPosition = null
                        dragging = false
                        scope.launch {
                            position.snapTo(releasedPosition)
                            position.animateTo(
                                targetValue = target.toFloat(),
                                animationSpec = spring(
                                    dampingRatio = 0.75f,
                                    stiffness = TeakMotion.tabIndicatorStiffness,
                                ),
                            )
                        }
                        onSelect(target)
                    } else {
                        dragging = false
                    }
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(TeakShapes.pill())
                .border(
                    width = 0.7.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = if (colors.isDark) 0.22f else 0.70f),
                            colors.primary.copy(alpha = 0.14f),
                            Color.Transparent,
                            Color.White.copy(alpha = if (colors.isDark) 0.09f else 0.32f),
                        ),
                    ),
                    shape = TeakShapes.pill(),
                ),
        )
        Box(
            modifier = Modifier
                .width(itemWidth)
                .fillMaxHeight()
                .graphicsLayer {
                    translationX = itemWidthPx * (directPosition ?: position.value)
                }
                .clip(TeakShapes.pill())
                .background(
                    if (colors.isDark) {
                        Color.White.copy(alpha = 0.22f)
                    } else {
                        Color.Black.copy(alpha = 0.09f)
                    },
                ),
        )
        Row {
            options.forEachIndexed { index, label ->
                Box(
                    modifier = Modifier
                        .width(itemWidth)
                        .height(32.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { onSelect(index) },
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.material3.Text(
                        text = label,
                        color = if (index == selected) colors.onBackground else colors.onBackgroundVariant,
                        fontSize = 13.sp,
                        fontWeight = if (index == selected) FontWeight.Medium else FontWeight.Normal,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** 分区/排序胶囊：独立胶囊 + 选中底色，配合 TeakSlidingChipRow 的观感。 */
@Composable
fun TeakChipRow(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTeakColors.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEachIndexed { index, label ->
            val active = index == selected
            val background by animateColorAsState(
                targetValue = if (active) colors.primary else colors.surfaceContainerHigh,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
                label = "teak_chip_background",
            )
            val content by animateColorAsState(
                targetValue = if (active) colors.onPrimary else colors.onBackgroundVariant,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMedium,
                ),
                label = "teak_chip_content",
            )
            Box(
                modifier = Modifier
                    .clip(TeakShapes.pill())
                    .background(background)
                    .clickable { onSelect(index) }
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            ) {
                androidx.compose.material3.Text(
                    text = label,
                    color = content,
                    fontSize = 13.sp,
                    fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun TeakIconPillButton(
    icon: MfIconKind,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = LocalTeakColors.current.onBackground,
    size: Dp = 40.dp,
    iconSize: Dp = 22.dp,
    glass: Boolean = false,
    enabled: Boolean = true,
) {
    val colors = LocalTeakColors.current
    Box(
        modifier = modifier
            .size(size)
            .then(if (glass) Modifier.teakGlassControl(CircleShape, colors) else Modifier.clip(CircleShape))
            .clip(CircleShape)
            .graphicsLayer { alpha = if (enabled) 1f else 0.38f }
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        MfIcon(icon, contentDescription, tint = tint, size = iconSize)
    }
}
