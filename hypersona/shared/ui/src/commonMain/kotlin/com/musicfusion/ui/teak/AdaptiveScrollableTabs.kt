package com.musicfusion.ui.teak

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Composable
fun TeakSegmentedBar(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    itemWidth: Dp = 74.dp,
    materialAlpha: Float = 1f,
    position: State<Float>? = null,
    scrollable: Boolean = false,
    maxVisibleItems: Int = 3,
) {
    AdaptiveScrollableTabs(options, selected, onSelect, modifier, itemWidth, materialAlpha, position, scrollable, maxVisibleItems)
}

@Composable
fun AdaptiveScrollableTabs(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    itemWidth: Dp = 74.dp,
    materialAlpha: Float = 1f,
    position: State<Float>? = null,
    scrollable: Boolean = false,
    maxVisibleItems: Int = 3,
) {
    if (options.isEmpty()) return
    val colors = LocalTeakColors.current
    val density = LocalDensity.current
    val selectedIndex = selected.coerceIn(options.indices)
    val scrollState = rememberScrollState()
    val springIndex by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "segmented_indicator_spring",
    )
    val activeIndex by remember(position, selectedIndex, options.size) {
        derivedStateOf { (position?.value?.roundToInt() ?: selectedIndex).coerceIn(options.indices) }
    }
    val indicatorPosition by remember(position, springIndex, options.size) {
        derivedStateOf { (position?.value ?: springIndex).coerceIn(0f, options.lastIndex.toFloat()) }
    }
    val visibleItems = maxVisibleItems.coerceAtLeast(1)
    val contentWidth = itemWidth * options.size + 8.dp

    LaunchedEffect(selectedIndex, scrollable, itemWidth, options.size) {
        if (scrollable && options.size > visibleItems) {
            val itemWidthPx = with(density) { itemWidth.toPx() }
            val viewportPx = with(density) { (itemWidth * visibleItems).toPx() }
            val selectedStart = selectedIndex * itemWidthPx
            val selectedEnd = selectedStart + itemWidthPx
            val current = scrollState.value.toFloat()
            val target = when {
                selectedStart < current -> selectedStart
                selectedEnd > current + viewportPx -> selectedEnd - viewportPx
                else -> current
            }
            scrollState.animateScrollTo(target.coerceAtLeast(0f).toInt())
        }
    }

    BoxWithConstraints(modifier.height(40.dp), contentAlignment = Alignment.Center) {
        val viewportWidth = if (scrollable) minOf(maxWidth, itemWidth * visibleItems + 8.dp) else contentWidth
        val trackWidth = itemWidth * options.size
        TeakGlassSurface(
            modifier = Modifier.width(viewportWidth).height(40.dp),
            materialAlpha = materialAlpha,
            flatBackgroundAlpha = TeakGlassDefaults.flatBackgroundAlpha(),
            shadowElevation = 6.dp,
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier.fillMaxSize().padding(4.dp).clip(TeakShapes.pill())
                    .then(if (scrollable) Modifier.horizontalScroll(scrollState) else Modifier),
            ) {
                Box(Modifier.width(trackWidth).fillMaxHeight()) {
                    Box(
                        Modifier.width(itemWidth).fillMaxHeight()
                            .graphicsLayer { translationX = indicatorPosition * with(density) { itemWidth.toPx() } }
                            .clip(TeakShapes.pill()).background(colors.primary),
                    )
                    Row {
                        options.forEachIndexed { index, label ->
                            val active = index == activeIndex
                            val textColor by animateColorAsState(
                                targetValue = if (active) colors.onPrimary else colors.onBackgroundVariant,
                                label = "segmented_text_color_$index",
                            )
                            Box(
                                Modifier.width(itemWidth).height(32.dp).clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { onSelect(index) },
                                ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(label, color = textColor, fontSize = 13.sp, fontWeight = FontWeight.Normal,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}
