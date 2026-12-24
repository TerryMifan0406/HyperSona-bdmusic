package com.aritxonly.bdfun.ui

import android.graphics.Rect
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.feature.video.application.VideoBrowsingState
import com.aritxonly.bdfun.feature.video.application.VideoVisit
import com.aritxonly.teakui.material.LocalTeakBackdrop
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.drawBackdrop
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow

// 小米手势进入后台时，背景和装饰层分别使用 200 / 260ms 的正弦缓入缓出。
private val StackEntranceEasing = Easing { fraction ->
    ((1.0 - cos(PI * fraction)) / 2.0).toFloat()
}

@Composable
internal fun VideoBrowsingStack(
    visible: Boolean,
    session: VideoBrowsingState,
    largeCards: Boolean,
    animateSelection: Boolean,
    onDismiss: () -> Unit,
    onRemove: (String) -> Unit,
    onSelect: (VideoItem, Rect?) -> Unit,
) {
    val backdrop = LocalTeakBackdrop.current
    BackHandler(enabled = visible, onBack = onDismiss)
    val entrance = updateTransition(visible, label = "视频堆叠")
    val spread = entrance.animateFloat(
        transitionSpec = {
            if (targetState) spring(dampingRatio = 0.86f, stiffness = 380f, visibilityThreshold = 0.002f)
            else tween(180, easing = StackEntranceEasing)
        },
        label = "卡片展开",
    ) { if (it) 1f else 0f }
    Box(Modifier.fillMaxSize()) {
        entrance.AnimatedVisibility(
            visible = { it },
            enter = fadeIn(tween(200, easing = StackEntranceEasing)),
            exit = fadeOut(tween(160)),
        ) {
            val background = if (backdrop != null) {
                Modifier.drawBackdrop(
                    backdrop = backdrop,
                    shape = { androidx.compose.ui.graphics.RectangleShape },
                    effects = { blur(48.dp.toPx()) },
                )
            } else Modifier
            Box(
                Modifier.fillMaxSize()
                    .then(background)
                    .background(Color.Black.copy(alpha = if (backdrop == null) 0.72f else 0.42f))
                    .semantics { contentDescription = "关闭本次视频浏览" }
                    .clickable(interactionSource = null, indication = null, onClick = onDismiss),
            )
        }
        entrance.AnimatedVisibility(
            visible = { it },
            modifier = Modifier.align(Alignment.Center),
            enter = fadeIn(tween(260, easing = StackEntranceEasing)),
            exit = fadeOut(tween(160)),
        ) {
            CompositionLocalProvider(LocalTeakBackdrop provides null, LocalVideoCardMorphMenu provides null) {
                VideoBrowsingCards(session, largeCards, spread, animateSelection, onRemove) { item, bounds ->
                    if (visible) onSelect(item, bounds)
                }
            }
        }
    }
}

@Composable
private fun VideoBrowsingCards(
    session: VideoBrowsingState,
    largeCards: Boolean,
    spread: State<Float>,
    animateSelection: Boolean,
    onRemove: (String) -> Unit,
    onSelect: (VideoItem, Rect?) -> Unit,
) {
    // 返回后当前页在记录中可能位于中间，展示时仍把它放在最前，历史卡从左侧露出。
    val current = session.current
    val visits = remember(session.visits, current) {
        if (current == null) session.visits else session.visits.filterNot { it.key == current.key } + current
    }
    var focus by remember { mutableFloatStateOf(visits.lastIndex.coerceAtLeast(0).toFloat()) }
    val lastIndex = visits.lastIndex.coerceAtLeast(0)
    val visibleBase by remember { derivedStateOf { floor(focus).toInt() } }
    val scope = rememberCoroutineScope()
    val latestSelect by rememberUpdatedState(onSelect)
    var selecting by remember { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxWidth().safeDrawingPadding()) {
        val cardWidth = minOf(maxWidth * CardWidthRatio, 360.dp)
        val stride = with(LocalDensity.current) { cardWidth.toPx().coerceAtLeast(1f) }
        val scroll = rememberScrollableState { delta ->
            val before = focus
            focus = (before - delta / stride).coerceIn(0f, lastIndex.toFloat())
            (before - focus) * stride
        }
        Box(
            Modifier.fillMaxWidth().scrollable(scroll, Orientation.Horizontal, enabled = !selecting),
            contentAlignment = Alignment.Center,
        ) {
            val first = (visibleBase - 4).coerceAtLeast(0)
            val last = (visibleBase + 2).coerceAtMost(visits.lastIndex)
            for (index in first..last) {
                val visit = visits[index]
                key(visit.key) {
                    val remove = {
                        if (index < focus) focus -= 1f
                        focus = focus.coerceIn(0f, (lastIndex - 1).coerceAtLeast(0).toFloat())
                        onRemove(visit.key)
                    }
                    val motion = Modifier.width(cardWidth).zIndex(index.toFloat())
                        .stackCardMotion({ index - focus }, cardWidth, spread)
                        .dismissStackCard(enabled = visit.key != session.current?.key && !selecting, onRemove = remove)
                    VideoBrowsingCard(visit, largeCards, motion, { titleAlpha(index - focus) }) { anchor ->
                        if (!animateSelection) {
                            latestSelect(visit.video, null)
                        } else if (!selecting) {
                            selecting = true
                            scope.launch {
                                try {
                                    scroll.scroll(MutatePriority.PreventUserInput) {
                                        if (abs(index - focus) > 0.01f) {
                                            animate(focus, index.toFloat(), animationSpec = tween(190, easing = StackEntranceEasing)) { value, _ ->
                                                focus = value
                                            }
                                            withFrameNanos { }
                                        }
                                    }
                                    latestSelect(visit.video, anchor.screenRect())
                                } finally {
                                    selecting = false
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun titleAlpha(offset: Float): Float {
    val titleDepth = BaseStackDepth - abs(offset) * 0.125f
    return 1f - ((-titleDepth - 0.2f) * 12f).coerceIn(0f, 1f)
}

private fun Modifier.stackCardMotion(
    cardOffset: () -> Float, cardWidth: androidx.compose.ui.unit.Dp, spread: State<Float>,
): Modifier = graphicsLayer {
    val offset = cardOffset()
    val depth = (-offset).coerceAtLeast(0f)
    val width = cardWidth.toPx()
    val stackDepth = BaseStackDepth - depth * 0.125f
    val restingScale = 1f + 0.2f * stackDepth
    val restingX = if (offset < 0f) {
        (exp(stackDepth * 8f) - StackOffset) * (width / CardWidthRatio) * restingScale
    } else {
        offset * width * 1.02f
    }
    // 各层同步起步，后面的卡片逐渐追上焦点卡，避免等一拍再突然开始移动。
    val rawProgress = spread.value
    val layerLag = 1f + depth.coerceAtMost(3f) * 0.24f
    val progress = if (rawProgress >= 1f) rawProgress else rawProgress.coerceAtLeast(0f).pow(layerLag)
    translationX = restingX * progress
    translationY = width * 0.12f * (1f - progress)
    val startScale = if (depth > 0f) 0.96f else 1.10f
    scaleX = startScale + (restingScale - startScale) * progress
    scaleY = scaleX
    val restingAlpha = 1f - ((-stackDepth - 0.4f) * 4f).coerceIn(0f, 1f)
    alpha = if (depth > 0f) restingAlpha * progress.coerceIn(0f, 1f) else restingAlpha
}

@Composable
private fun VideoBrowsingCard(
    visit: VideoVisit, large: Boolean, modifier: Modifier, titleAlpha: () -> Float, onClick: (OneTakeAnchor) -> Unit,
) {
    val time = remember(visit.visitedAtMs) { DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(visit.visitedAtMs)) }
    val density = LocalDensity.current
    val timeShadow = with(density) {
        Shadow(Color.Black.copy(alpha = 0.55f), Offset(0f, 1.dp.toPx()), blurRadius = 4.dp.toPx())
    }
    val anchor = rememberOneTakeAnchor()
    val shape = ContinuousCornerShape(if (large) 14.dp else 16.dp)
    val cardModifier = anchor.modifier.shadow(8.dp, shape, clip = false)
    val open = { onClick(anchor) }
    // 给卡片外的投影预留绘制空间。
    Column(modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalAlignment = Alignment.Start) {
        Text(
            time, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold,
            style = TextStyle(shadow = timeShadow),
            modifier = Modifier.padding(start = 8.dp, bottom = 10.dp).graphicsLayer { alpha = titleAlpha() },
        )
        if (large) VideoLargeCard(visit.video, open, modifier = cardModifier)
        else VideoGridCard(visit.video, open, modifier = cardModifier)
    }
}

@Composable
private fun Modifier.dismissStackCard(enabled: Boolean, onRemove: () -> Unit): Modifier {
    if (!enabled) return this
    val density = LocalDensity.current
    val window = androidx.compose.ui.platform.LocalWindowInfo.current.containerSize
    val height = window.height.toFloat().coerceAtLeast(1f)
    val flingSpeed = with(density) { 900.dp.toPx() }
    val flingDistance = with(density) { 30.dp.toPx() }
    var drag by remember { mutableFloatStateOf(0f) }
    var removing by remember { mutableStateOf(false) }
    val latestRemove by rememberUpdatedState(onRemove)
    return graphicsLayer {
        val fraction = (drag / height).coerceAtLeast(-1f)
        translationY = if (fraction < 0f) drag - fraction * size.height / 4f else drag / 6f
        val scale = 1f + fraction.coerceAtMost(0f) * 0.5f
        scaleX = scale
        scaleY = scale
    }.draggable(
        state = rememberDraggableState { delta -> drag = (drag + delta).coerceIn(-height, height / 2f) },
        orientation = Orientation.Vertical,
        enabled = !removing,
        onDragStopped = { velocity ->
            if (drag < -height * 0.2f || drag < -flingDistance && velocity < -flingSpeed) {
                removing = true
                animate(drag, -height, animationSpec = tween(360, easing = StackEntranceEasing)) { value, _ ->
                    drag = value
                }
                latestRemove()
            } else {
                animate(drag, 0f, animationSpec = spring(dampingRatio = 0.84f, stiffness = 470f)) { value, _ ->
                    drag = value
                }
            }
        },
    ).semantics {
        customActions = listOf(CustomAccessibilityAction("从堆叠中移除") { latestRemove(); true })
    }
}

private const val CardWidthRatio = 0.7f
private const val StackOffset = 0.087065f + (1f - CardWidthRatio) / 2f
private val BaseStackDepth = ln(StackOffset) / 8f
