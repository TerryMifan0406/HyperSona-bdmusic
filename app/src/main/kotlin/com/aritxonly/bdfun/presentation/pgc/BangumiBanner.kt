package com.aritxonly.bdfun.presentation.pgc

import com.aritxonly.teakui.teakContainerShape
import androidx.compose.ui.graphics.Shape
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.aritxonly.bdfun.ui.rememberImageRequest
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
import kotlin.math.roundToInt

/** 顶部头图的一张：横版封面 + 标题 + 一句推荐语。 */
internal data class BangumiBannerItem(
    val image: String,
    val title: String,
    val subtitle: String,
    val seasonId: Long,
)

/** 在已确认的扇形比例上整体放大 10%：卡宽、间距、高度、圆角、字号一起放大。 */
private const val FAN_SCALE = 1.1f

/** 单张卡占舞台宽度的比例；中间那张要撑住画面主体。 */
private const val CARD_WIDTH_RATIO = 0.72f * FAN_SCALE

/** 相邻槽位的水平间距，相对卡片宽度；两侧各露出一小条且整排不超出屏幕。 */
private const val SPACING_TO_CARD = 0.15f

/** 宽屏上限，避免平板上头图高得离谱。 */
private val MaxCardWidth = 360.dp * FAN_SCALE

/** 卡片高度之外的舞台余量，给透视倾斜留一点呼吸空间。 */
private val StageExtraHeight = 40.dp * FAN_SCALE

/** 相机距离（越大透视越轻）；默认值 8 对这么大的卡片太近，近边会明显放大、底边下坠。 */
private const val CARD_CAMERA_DISTANCE = 36f * FAN_SCALE

/** 自动切换间隔：留出动画时间后整体约 3.8 秒一张，与改造前一致。 */
private const val CYCLE_MS = 3_200L

/** 手动点卡/划动后暂停自动切换的时长；期间再操作会重新计时。 */
private const val MANUAL_PAUSE_MS = 8_000L
private const val EXIT_TRAVEL_MS = 420
private const val PER_SLOT_MS = 180

private val CardShape: Shape
    @Composable get() = teakContainerShape(13.dp)
private val FanEasing = CubicBezierEasing(0.22f, 0.9f, 0.24f, 1f)

/**
 * 番剧页顶部的扇形卡片：中间一张摆正，左右各两张像折屏一样绕竖轴向内收，
 * 最后一张停在右侧隐藏位等待入场。
 *
 * 切换时所有卡片沿同一方向移动一个槽位：出场的卡继续向内旋转并淡出，
 * 右（左）侧那张则转回 0°、放大、升到最前，落到中间。点侧边卡可以主动摆正，
 * 点中间卡打开对应番剧。
 */
@Composable
internal fun BangumiBanner(
    items: List<BangumiBannerItem>,
    onOpen: (Long) -> Unit,
) {
    val landscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
        android.content.res.Configuration.ORIENTATION_LANDSCAPE
    // 竖屏 5 张可见，横屏 9 张可见；多留一张停在隐藏位等待入场。
    val visibleRadius = if (landscape) 4f else 2f
    val slotCount = if (landscape) 10 else BANGUMI_FAN_SLOT_COUNT
    val fan = remember(items, slotCount) { items.distinctBy { it.seasonId }.take(slotCount) }
    if (fan.isEmpty()) {
        BangumiBannerPlaceholder()
        return
    }
    // 简介是后补的：用 seasonId 作为焦点状态的 key，标题/简介更新时不重置轮播位置。
    val fanIds = remember(fan) { fan.map { it.seasonId } }
    val count = fan.size
    // 只有卡数刚好等于槽位数时两端才各有一张隐藏卡，能无缝环绕；不够时退化成静态扇形。
    val canCycle = count == slotCount
    val focus = remember(fanIds) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    // 手动操作后暂停自动轮播；每次点卡/划动都重新计时 8 秒。
    var pausedUntil by remember(fanIds) { mutableLongStateOf(0L) }

    val focused = androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(fanIds, canCycle, focused) {
        if (!canCycle || !focused) return@LaunchedEffect
        while (isActive) {
            val remaining = pausedUntil - SystemClock.elapsedRealtime()
            delay(maxOf(CYCLE_MS, remaining))
            if (SystemClock.elapsedRealtime() < pausedUntil) continue
            focus.animateTo(focus.targetValue + 1f, fanTween(1f))
        }
    }

    fun pauseAuto() {
        pausedUntil = SystemClock.elapsedRealtime() + MANUAL_PAUSE_MS
    }

    BangumiFanStage(
        fan = fan,
        canCycle = canCycle,
        focus = focus,
        visibleRadius = visibleRadius,
        onSelect = { index ->
            val item = fan[index]
            val target = focus.targetValue
            val targetSlot = bangumiFanSlot(index, target, count)
            when {
                !canCycle -> onOpen(item.seasonId)
                abs(targetSlot) < 0.5f -> onOpen(item.seasonId)
                else -> {
                    pauseAuto()
                    scope.launch {
                        focus.animateTo(target + targetSlot, fanTween(targetSlot))
                    }
                }
            }
        },
        onSwipe = { direction ->
            if (canCycle) {
                pauseAuto()
                scope.launch { focus.animateTo(focus.targetValue + direction, fanTween(1f)) }
            }
        },
    )
}

@Composable
private fun BangumiFanStage(
    fan: List<BangumiBannerItem>,
    canCycle: Boolean,
    focus: Animatable<Float, AnimationVector1D>,
    visibleRadius: Float,
    onSelect: (Int) -> Unit,
    onSwipe: (Int) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // 卡片保持原有大小；横屏只是把更多卡延伸到屏幕外，不缩小。
        val cardWidth = (maxWidth * CARD_WIDTH_RATIO).coerceAtMost(MaxCardWidth)
        val cardHeight = cardWidth * 9f / 16f
        val stageHeight = cardHeight + StageExtraHeight
        val density = LocalDensity.current
        val spacingPx = with(density) { (cardWidth * SPACING_TO_CARD).toPx() }
        val swipeThresholdPx = with(density) { 42.dp.toPx() }

        Box(
            Modifier
                .fillMaxWidth()
                .height(stageHeight)
                // 左/右划切换整组卡片；用 Initial pass 观察并在横向意图明确时消费，
                // 否则外层主 tab 的 HorizontalPager 会把这次滑动当成切换「首页/动态」。
                .pointerInput(canCycle, onSwipe) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        var totalX = 0f
                        var totalY = 0f
                        var claimed = false
                        var switched = false
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            totalX += change.positionChange().x
                            totalY += change.positionChange().y
                            if (!claimed && abs(totalX) > viewConfiguration.touchSlop &&
                                abs(totalX) > abs(totalY)
                            ) {
                                claimed = true
                            }
                            if (claimed) {
                                change.consume()
                                if (!switched && abs(totalX) >= swipeThresholdPx) {
                                    onSwipe(if (totalX < 0f) 1 else -1)
                                    switched = true
                                }
                            }
                            if (event.changes.none { it.pressed }) break
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            fan.forEachIndexed { index, item ->
                // 布局/层级只看目标槽位；逐帧的旋转、位移、透明度在 graphicsLayer 里读焦点，
                // 动画期间不再重组 6 张卡片，避免切换时整片掉帧。
                val slot = if (canCycle) {
                    bangumiFanSlot(index, focus.targetValue, fan.size, visibleRadius)
                } else {
                    index - (fan.size - 1) / 2f
                }
                key(item.seasonId) {
                    BangumiFanCard(
                        item = item,
                        slot = slot,
                        focus = focus,
                        index = index,
                        count = fan.size,
                        radius = visibleRadius,
                        cardWidth = cardWidth,
                        cardHeight = cardHeight,
                        spacingPx = spacingPx,
                        onClick = { onSelect(index) },
                    )
                }
            }
        }
    }
}

@Composable
private fun BangumiFanCard(
    item: BangumiBannerItem,
    slot: Float,
    focus: Animatable<Float, AnimationVector1D>,
    index: Int,
    count: Int,
    radius: Float,
    cardWidth: Dp,
    cardHeight: Dp,
    spacingPx: Float,
    onClick: () -> Unit,
) {
    val distance = abs(slot)
    // 中间的卡只加文字用的底部渐变；两侧压一层暗色把注意力让给中间。
    val sideScrim = if (distance < 0.5f) 0f else (0.18f + distance * 0.06f).coerceAtMost(0.32f)
    // 只给目标在中心/相邻位置的卡组合标题，避免每张都白算文字；透明度仍由焦点驱动。
    val showLabels = distance < 1.5f

    Box(
        Modifier
            .width(cardWidth)
            .height(cardHeight)
            .graphicsLayer {
                val liveSlot = bangumiFanSlot(index, focus.value, count, radius)
                translationX = liveSlot * spacingPx
                // 绕竖轴向内收；相机拉远一点，近边不会被透视放大到把底边压弯。
                rotationY = bangumiFanRotation(liveSlot)
                cameraDistance = CARD_CAMERA_DISTANCE
                val liveScale = bangumiFanScale(liveSlot)
                scaleX = liveScale
                scaleY = liveScale
                alpha = bangumiFanAlpha(liveSlot, radius)
            }
            .zIndex(10f - distance)
            .clip(CardShape)
            .background(MiuixTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick),
    ) {
        AsyncImage(
            model = rememberImageRequest(item.image),
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (sideScrim > 0f) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = sideScrim)))
        }
        if (showLabels) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val liveSlot = bangumiFanSlot(index, focus.value, count)
                        alpha = (1f - abs(liveSlot) * 1.7f).coerceIn(0f, 1f)
                    }
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000)))),
            )
            BangumiFanCardLabels(
                item = item,
                focus = focus,
                index = index,
                count = count,
                modifier = Modifier.align(Alignment.BottomStart),
            )
        }
    }
}

@Composable
private fun BangumiFanCardLabels(
    item: BangumiBannerItem,
    focus: Animatable<Float, AnimationVector1D>,
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .graphicsLayer {
                val liveSlot = bangumiFanSlot(index, focus.value, count)
                alpha = (1f - abs(liveSlot) * 1.7f).coerceIn(0f, 1f)
            }
            .padding(start = 13.dp, end = 13.dp, bottom = 11.dp),
    ) {
        Text(
            text = item.title,
            color = Color.White,
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (item.subtitle.isNotBlank()) {
            Text(
                text = item.subtitle,
                color = Color(0xCCFFFFFF),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

@Composable
private fun BangumiBannerPlaceholder() {
    Box(
        Modifier
            .fillMaxWidth()
            .height(218.dp)
            .padding(top = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MiuixTheme.colorScheme.surfaceContainer),
    )
}

/** 位移越大动画越长，点两张之外的卡时不会显得急停。 */
private fun fanTween(distance: Float): TweenSpec<Float> =
    tween(
        durationMillis = EXIT_TRAVEL_MS + (abs(distance) * PER_SLOT_MS).roundToInt(),
        easing = FanEasing,
    )
