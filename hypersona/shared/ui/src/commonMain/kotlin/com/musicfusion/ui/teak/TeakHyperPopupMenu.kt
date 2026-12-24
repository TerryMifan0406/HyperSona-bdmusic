package com.musicfusion.ui.teak

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.musicfusion.ui.components.MfIcon
import com.musicfusion.ui.components.MfIconKind
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * 参照 Miuix HyperPopupWindow 交互方式的 Compose 实现。
 *
 * 以下为项目内调校值，并非官方 HyperOS 动效规范：
 * - 固定圆角与 72% 等比缩放；
 * - 阻尼 0.82、弹簧刚度 380；
 * - 入场 alpha 150ms，退场 alpha 150ms；
 * - 全程使用 24dp 圆角，逐帧状态仅在绘制层读取。
 */
@Composable
fun TeakHyperPopupMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 252.dp,
    offsetY: Int = 0,
    alignTop: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalTeakColors.current
    val motionMode = LocalTeakPopupMotionMode.current
    var rendered by remember { mutableStateOf(false) }
    var contentPositioned by remember { mutableStateOf(false) }
    val progress = remember { Animatable(0f) }
    val opacity = remember { Animatable(0f) }

    // Keep both animatables alive across interruption. Reopening a closing menu
    // reverses it from the currently rendered geometry instead of snapping shut.
    LaunchedEffect(expanded, motionMode) {
        if (expanded) {
            rendered = true
        } else if (rendered) {
            when (motionMode) {
                TeakPopupMotionMode.Hidden -> {
                    progress.snapTo(0f)
                    opacity.snapTo(0f)
                }
                TeakPopupMotionMode.Off -> {
                    opacity.animateTo(0f, tween(150, easing = FastOutSlowInEasing))
                    progress.snapTo(0f)
                }
                TeakPopupMotionMode.Default -> coroutineScope {
                    launch { progress.animateTo(0f, tween(180, easing = FastOutSlowInEasing)) }
                    launch { opacity.animateTo(0f, tween(150, easing = FastOutSlowInEasing)) }
                }
            }
            rendered = false
            contentPositioned = false
        }
    }

    // A Popup has its own window. Wait for layout and a transparent frame,
    // then animate the actual values consumed by its graphics layer each frame.
    LaunchedEffect(expanded, contentPositioned, motionMode) {
        if (!expanded || !contentPositioned) return@LaunchedEffect
        withFrameNanos { }
        when (motionMode) {
            TeakPopupMotionMode.Hidden -> {
                progress.snapTo(1f)
                opacity.snapTo(1f)
            }
            TeakPopupMotionMode.Off -> {
                progress.snapTo(1f)
                opacity.animateTo(1f, tween(180, easing = FastOutSlowInEasing))
            }
            TeakPopupMotionMode.Default -> coroutineScope {
                launch { opacity.animateTo(1f, tween(150, easing = FastOutSlowInEasing)) }
                launch { progress.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 380f)) }
            }
        }
    }

    if (!rendered) return

    // Keep material/outline stable. Only layer properties observe the clock;
    // rebuilding a refractive backdrop and shadow every frame stalls popup entry.
    val corner = 24.dp
    val shape = remember { RoundedCornerShape(24.dp) }
    val popupTint = if (colors.isDark) {
        Color(0xFF252525).copy(alpha = 0.92f)
    } else {
        Color(0xFFF8F8F8).copy(alpha = 0.94f)
    }

    Popup(
        alignment = if (alignTop) Alignment.TopEnd else Alignment.BottomEnd,
        offset = IntOffset(0, if (alignTop) offsetY else -offsetY),
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(
            focusable = true,
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            clippingEnabled = false,
        ),
    ) {
        TeakBackdropSamplingEnabled {
            Column(
                modifier = modifier
                    .width(width)
                    .testTag("teak-hyper-popup")
                    .onGloballyPositioned {
                        if (rendered && expanded) contentPositioned = true
                    }
                    .graphicsLayer {
                        val value = progress.value.coerceIn(0f, 1.04f)
                        val scale = if (motionMode == TeakPopupMotionMode.Default) 0.72f + value * 0.28f else 1f
                        scaleX = scale
                        scaleY = scale
                        this.alpha = opacity.value
                        transformOrigin = TransformOrigin(1f, if (alignTop) 0f else 1f)
                        this.shape = shape
                        clip = true
                    }
                    .teakGlass(
                        shape = shape,
                        colors = colors,
                        tint = popupTint,
                        shadowElevation = 12.dp,
                        glassRadius = corner,
                        glassRole = TeakGlassRole.Popup,
                        sampleBackdrop = false,
                    )
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                content = content,
            )
        }
    }
}

/**
 * 设置分组里的单选项行。点击后按 Miuix HyperPopupMenu 的方式从行尾展开，
 * 支持“默认 / 关闭 / 隐藏”等任意选项组。
 */
@Composable
fun TeakSelectRow(
    title: String,
    value: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    enabled: Boolean = true,
    showDivider: Boolean = true,
) {
    val colors = LocalTeakColors.current
    var expanded by remember { mutableStateOf(false) }
    var rowHeight by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val offsetY = with(density) { 6.dp.roundToPx() } + rowHeight

    Box(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { rowHeight = it.height }
                .clickable(
                    enabled = enabled,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { expanded = true }
                .padding(horizontal = 18.dp, vertical = 15.dp)
                .testTag("teak-select-row"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = if (enabled) colors.onBackground else colors.disabled,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!supportingText.isNullOrBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = supportingText,
                        color = colors.onBackgroundVariant,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = value,
                color = if (enabled) colors.primary else colors.disabled,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
            Spacer(Modifier.width(4.dp))
            MfIcon(
                kind = MfIconKind.CHEVRON_DOWN,
                contentDescription = "展开${title}选项",
                tint = colors.onBackgroundVariant,
                size = 16.dp,
            )
        }
        if (showDivider) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = 18.dp)
                    .height(0.5.dp)
                    .background(colors.dividerLine),
            )
        }

        TeakHyperPopupMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            offsetY = offsetY,
        ) {
            options.forEachIndexed { index, option ->
                val selected = index == selectedIndex
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("teak-hyper-popup-option-$index")
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            onSelect(index)
                            expanded = false
                        }
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = option,
                        color = if (selected) colors.primary else colors.onBackground,
                        fontSize = 16.sp,
                        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                    )
                    if (selected) {
                        MfIcon(
                            kind = MfIconKind.CHECK,
                            contentDescription = "已选择",
                            tint = colors.primary,
                            size = 20.dp,
                        )
                    }
                }
            }
        }
    }
}
