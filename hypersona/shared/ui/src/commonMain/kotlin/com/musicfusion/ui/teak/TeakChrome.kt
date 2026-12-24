package com.musicfusion.ui.teak

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musicfusion.ui.components.MfIcon
import com.musicfusion.ui.components.MfIconKind
import kotlin.math.max

@Immutable
class TeakPageScrollState {
    var collapse by mutableFloatStateOf(0f)
        private set
    var backRevealed by mutableStateOf(false)
        private set
    var materialProgress by mutableFloatStateOf(0f)
        private set
    var titleOffsetPx by mutableFloatStateOf(0f)
        private set

    private var lastPosition = Long.MIN_VALUE

    fun reset() {
        collapse = 0f
        backRevealed = false
        materialProgress = 0f
        titleOffsetPx = 0f
        lastPosition = Long.MIN_VALUE
    }

    fun update(
        firstVisibleItemIndex: Int,
        offsetPx: Float,
        density: Float = 1f,
        thresholdPx: Float = DefaultThresholdPx,
        collapseRangePx: Float = DefaultCollapseRangePx,
    ) {
        val distance = if (firstVisibleItemIndex > 0) 28f else offsetPx / density.coerceAtLeast(0.1f)
        materialProgress = teakMaterialProgress(distance)
        backRevealed = firstVisibleItemIndex > 0 || offsetPx > thresholdPx
        collapse = if (firstVisibleItemIndex > 0) 1f else (offsetPx / collapseRangePx).coerceIn(0f, 1f)
        titleOffsetPx = if (firstVisibleItemIndex > 0) 10_000f else offsetPx
        lastPosition = firstVisibleItemIndex.toLong() * 1_000_000L + offsetPx.toLong()
    }

    companion object {
        const val DefaultThresholdPx = 150f
        const val DefaultCollapseRangePx = 150f
    }
}

private fun teakMaterialProgress(distanceDp: Float): Float {
    val p = ((distanceDp - 4f) / 24f).coerceIn(0f, 1f)
    return p * p * (3f - 2f * p)
}

@Composable
fun rememberTeakPageScrollState(): TeakPageScrollState = remember { TeakPageScrollState() }

@Composable
fun TrackTeakPageScroll(
    state: LazyListState,
    pageState: TeakPageScrollState,
) {
    val density = LocalDensity.current.density
    LaunchedEffect(state, pageState, density) {
        snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }
            .collect { (index, offset) ->
                pageState.update(index, offset.toFloat(), density)
            }
    }
}

/** 与 [TeakPageScaffold] 的 compact 判定保持一致：可用窗口宽度 < 600dp。 */
@Composable
internal fun isCompactTeakChrome(): Boolean {
    val width = LocalWindowInfo.current.containerSize.width
    if (width <= 0) return true
    return with(LocalDensity.current) { width.toDp() < 600.dp }
}

/** 列表顶部留白：状态栏 + 内容顶部 8dp + 大标题占位（标题行高 + 间距 + 副标题行高）。 */
@Composable
fun teakPageContentTopPadding(hasSubtitle: Boolean): Dp {
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val compact = isCompactTeakChrome()
    val titleReserve = if (compact) {
        TeakChromeDefaults.CompactLargeTitleReserve
    } else {
        TeakChromeDefaults.LargeTitleReserve
    }
    return statusBar + TeakChromeDefaults.ContentTopPadding +
        TeakChromeDefaults.LargeTitleTopSpacer + titleReserve +
        if (hasSubtitle) TeakChromeDefaults.TitleSubtitleGap + TeakChromeDefaults.SubtitleReserve else 0.dp
}

/** 列表里的大标题占位；真正的标题由 [TeakPageScaffold] 固定绘制。 */
@Composable
fun TeakLargeTitleSpacer(subtitle: String? = null, modifier: Modifier = Modifier) {
    val compact = isCompactTeakChrome()
    val titleReserve = if (compact) {
        TeakChromeDefaults.CompactLargeTitleReserve
    } else {
        TeakChromeDefaults.LargeTitleReserve
    }
    Spacer(
        modifier.height(
            TeakChromeDefaults.LargeTitleTopSpacer + titleReserve +
                if (subtitle.isNullOrBlank()) 0.dp else {
                    TeakChromeDefaults.TitleSubtitleGap + TeakChromeDefaults.SubtitleReserve
                },
        ),
    )
}

@Composable
fun TeakPageScaffold(
    title: String,
    pageState: TeakPageScrollState,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    limitContentWidth: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
    overlay: @Composable BoxScope.() -> Unit = {},
    content: @Composable () -> Unit,
) {
    val colors = LocalTeakColors.current
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    TeakBackdropProvider(isolated = true) { backdrop ->
        BoxWithConstraints(
            modifier = modifier.fillMaxSize(),
        ) {
            val compact = maxWidth < 600.dp

            TeakBackdropSourceHost(
                backdrop = backdrop,
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.background),
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(
                            if (limitContentWidth) {
                                Modifier.widthIn(max = TeakChromeDefaults.ContentMaxWidth)
                            } else {
                                Modifier
                            }
                        ),
                ) {
                    content()
                }
                }
            }

            // Only sample once the first content can overlap the fixed chrome.
            val overlapStart = with(LocalDensity.current) {
                (teakPageContentTopPadding(!subtitle.isNullOrBlank()) - statusBar - TeakChromeDefaults.TopBarHeight).toPx()
            }
            val overlapProgress = with(LocalDensity.current) {
                ((pageState.titleOffsetPx - overlapStart) / 24.dp.toPx()).coerceIn(0f, 1f)
            }
            val barAlpha by animateFloatAsState(
                targetValue = overlapProgress,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                label = "teak_top_bar_material",
            )
            TeakProgressiveTopBarBackground(
                progress = barAlpha,
                modifier = Modifier.fillMaxWidth()
                    .height(statusBar + TeakChromeDefaults.TopBarHeight + 20.dp),
            )

            val smallTitleShown by animateFloatAsState(
                targetValue = if (pageState.collapse > TeakChromeDefaults.SmallTitleThreshold) 1f else 0f,
                animationSpec = tween(
                    durationMillis = TeakChromeDefaults.SmallTitleRevealDurationMs.toInt(),
                    easing = FastOutSlowInEasing,
                ),
                label = "teak_small_title",
            )
            if (smallTitleShown > 0.001f) {
                androidx.compose.material3.Text(
                    text = title,
                    color = colors.onBackground,
                    fontSize = if (compact) TeakChromeDefaults.CompactSmallTitleFontSize else TeakChromeDefaults.SmallTitleFontSize,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = statusBar + TeakChromeDefaults.TopBarHeight / 2 - 10.dp)
                        .graphicsLayer {
                            alpha = smallTitleShown
                            translationY = (1f - smallTitleShown) * TeakChromeDefaults.SmallTitleRise.toPx()
                        }
                        .blur(TeakChromeDefaults.SmallTitleBlurRadius * (1f - smallTitleShown)),
                )
            }

            // 大标题：固定在返回键下方，随列表上滑淡出并模糊（TeakLargeTitleForeground 同款顺序）。
            val fade = (pageState.collapse / TeakChromeDefaults.CollapseFadeFraction).coerceIn(0f, 1f)
            val titleAlpha = 1f - fade
            if (titleAlpha > 0.001f) {
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .padding(
                            start = TeakChromeDefaults.ContentHorizontalPadding,
                            top = statusBar + TeakChromeDefaults.ContentTopPadding + TeakChromeDefaults.LargeTitleTopSpacer,
                        )
                        .graphicsLayer { translationY = -pageState.titleOffsetPx }
                        .blur(TeakChromeDefaults.CollapseBlurRadius * fade),
                ) {
                    androidx.compose.material3.Text(
                        text = title,
                        modifier = Modifier.padding(start = TeakChromeDefaults.LargeTitleStartPadding),
                        color = colors.onBackground,
                        fontSize = if (compact) TeakChromeDefaults.CompactLargeTitleFontSize else TeakChromeDefaults.LargeTitleFontSize,
                        fontWeight = FontWeight.Normal,
                        maxLines = 1,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Spacer(Modifier.height(TeakChromeDefaults.TitleSubtitleGap))
                        androidx.compose.material3.Text(
                            text = subtitle,
                            modifier = Modifier.padding(start = TeakChromeDefaults.SubtitleStartPadding),
                            color = colors.onBackgroundVariant,
                            fontSize = if (compact) TeakChromeDefaults.CompactSubtitleFontSize else TeakChromeDefaults.SubtitleFontSize,
                            maxLines = 1,
                        )
                    }
                }
            }

            // 顶部 overlay 位于采集层之外；玻璃按钮与返回键共享同一套 42dp / 22dp 规格。
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(TeakChromeDefaults.TopOverlayHeight)
                    .padding(
                        horizontal = TeakChromeDefaults.TopOverlayHorizontalPadding,
                        vertical = TeakChromeDefaults.TopOverlayVerticalPadding,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBack != null) {
                    TeakGlassBackButton(onClick = onBack, revealed = pageState.backRevealed)
                    Spacer(Modifier.size(TeakChromeDefaults.TopOverlayItemSpacing))
                }
                Spacer(Modifier.weight(1f))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(TeakChromeDefaults.TopOverlayItemSpacing),
                    verticalAlignment = Alignment.CenterVertically,
                    content = actions,
                )
            }

            Box(Modifier.fillMaxSize()) { overlay() }
        }
    }
}

@Composable
fun TeakGlassBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    revealed: Boolean = true,
    light: Boolean = false,
) {
    val colors = LocalTeakColors.current
    val alpha by animateFloatAsState(
        targetValue = if (revealed) 1f else 0f,
        animationSpec = tween(durationMillis = TeakMotion.chromeRevealMs.toInt(), easing = FastOutSlowInEasing),
        label = "teak_back_button_reveal",
    )
    Box(
        modifier = modifier
            .size(TeakChromeDefaults.TopBarButtonSize)
            .then(
                if (alpha > 0.001f) {
                    Modifier
                        .graphicsLayer { this.alpha = alpha }
                        .teakGlassControl(CircleShape, colors)
                } else {
                    Modifier
                },
            )
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        MfIcon(
            MfIconKind.BACK,
            "返回",
            tint = if (light) Color.White else colors.onBackground,
            size = TeakChromeDefaults.TopBarIconSize,
        )
    }
}

@Composable
fun TeakTopGlassButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String,
    icon: MfIconKind,
    enabled: Boolean = true,
    tint: Color = LocalTeakColors.current.onBackground,
) {
    val colors = LocalTeakColors.current
    Box(
        modifier = modifier
            .size(TeakChromeDefaults.TopBarButtonSize)
            .graphicsLayer { alpha = if (enabled) 1f else 0.42f }
            .teakGlassControl(CircleShape, colors)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        MfIcon(icon, contentDescription, tint = tint, size = TeakChromeDefaults.TopBarIconSize)
    }
}

/** 页面底部为悬浮底栏/迷你播放器预留的安全空间。 */
val TeakBottomContentPadding: Dp = 132.dp
