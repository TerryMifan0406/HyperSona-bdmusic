package com.musicfusion.ui.teak

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A focused three-or-more-card Cover Flow surface.
 *
 * Position changes are read only in layout and graphics layers, following the same
 * no-recomposition-per-frame approach used by Compose Cover Flow implementations.
 */
@Composable
fun TeakCoverFlow(
    itemCount: Int,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onCenterClick: (Int) -> Unit = {},
    itemModifier: @Composable (Int) -> Modifier = { Modifier },
    content: @Composable (index: Int, selected: Boolean) -> Unit,
) {
    if (itemCount <= 0) return
    val lastIndex = itemCount - 1
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val settledProgress = remember { Animatable(selectedIndex.toFloat()) }
    var directProgress by remember { mutableStateOf<Float?>(null) }

    fun targetIndex(): Int =
        (directProgress ?: settledProgress.value).roundToInt().coerceIn(0, lastIndex)

    fun settleTo(index: Int) {
        val target = index.coerceIn(0, lastIndex)
        val released = directProgress ?: settledProgress.value
        directProgress = null
        scope.launch {
            settledProgress.snapTo(released)
            settledProgress.animateTo(
                targetValue = target.toFloat(),
                animationSpec = spring(
                    dampingRatio = 0.82f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
        }
        onSelected(target)
    }

    LaunchedEffect(selectedIndex, itemCount) {
        if (directProgress == null) {
            settledProgress.animateTo(
                targetValue = selectedIndex.coerceIn(0, lastIndex).toFloat(),
                animationSpec = spring(
                    dampingRatio = 0.82f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            )
        }
    }

    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val cardWidth = minOf(maxWidth * 0.66f, 236.dp)
        val cardHeight = cardWidth * 0.76f
        val centerGapPx = with(density) { (cardWidth * 0.58f).toPx() }
        val perspectivePx = with(density) { 18.dp.toPx() }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(itemCount, centerGapPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Initial,
                        )
                        val startProgress = settledProgress.value
                        val startX = down.position.x
                        var dragging = false
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            val dragAmount = change.position.x - startX
                            if (!dragging && abs(dragAmount) > viewConfiguration.touchSlop) {
                                dragging = true
                            }
                            if (dragging) {
                                change.consume()
                                directProgress = (
                                    startProgress - dragAmount / centerGapPx
                                    ).coerceIn(0f, lastIndex.toFloat())
                            }
                            if (!change.pressed) break
                        }
                        if (dragging) {
                            settleTo(targetIndex())
                        } else {
                            directProgress = null
                        }
                    }
                },
        ) {
            repeat(itemCount) { index ->
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .width(cardWidth)
                        .height(cardHeight)
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            layout(placeable.width, placeable.height) {
                                val distance = abs(
                                    index - (directProgress ?: settledProgress.value),
                                )
                                placeable.place(
                                    x = 0,
                                    y = 0,
                                    zIndex = 10f - distance,
                                )
                            }
                        }
                        .graphicsLayer {
                            val progress = directProgress ?: settledProgress.value
                            val delta = index - progress
                            val distance = abs(delta)
                            val effect = distance.coerceAtMost(1f)
                            translationX = delta * centerGapPx
                            rotationY = -delta.coerceIn(-1f, 1f) * 46f
                            scaleX = 1f - effect * 0.18f
                            scaleY = 1f - effect * 0.18f
                            alpha = 1f - effect * 0.18f
                            cameraDistance = perspectivePx
                            transformOrigin = TransformOrigin.Center
                        }
                        .then(itemModifier(index))
                        .clickable {
                            if (index == targetIndex() && directProgress == null) {
                                onCenterClick(index)
                            } else {
                                settleTo(index)
                            }
                        },
                ) {
                    content(index, index == selectedIndex)
                }
            }
        }
    }
}
