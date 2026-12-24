package com.aritxonly.bdfun

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.ui.DiscTapTarget
import com.aritxonly.bdfun.ui.BackgroundPlayDisc
import com.aritxonly.bdfun.ui.DiscShadowRoom
import com.aritxonly.teakui.LocalTeakThemeMode
import com.aritxonly.teakui.ThemeMode
import com.aritxonly.teakui.interaction.blockTouches
import com.aritxonly.teakui.navigation.TeakFloatingTabBarDefaults

/**
 * HyperOS 4 底栏槽位：搜索键 / 唱片共用一个位置。
 *
 * 静止时只显示一张卡；切换时按小米 WidgetStack 的层样式
 * 从后层翻到前层：back scale 0.95 / rotation 3° / left 6 / top -10。
 *
 * 两张卡的互换有两套入口，共用 [DockStackStateHolder] 的同一个动画和代数守卫：
 * 手指下滑切换，后台播放开始/结束时自动切换（不再硬切）。
 */
private const val HORIZONTAL_TRIGGER_DP = 20f
private const val STACK_BACK_SCALE = 0.95f
private const val STACK_BACK_ROTATION = 3f
private val STACK_BACK_LEFT = 6.dp
private val STACK_BACK_TOP = (-10).dp

/**
 * 玻璃材质自带的周边阴影半径最大约 26dp，外加 5dp 偏移。
 * 动画容器必须比 54dp 的卡片大出这段空间，否则阴影会被容器边界裁成方形。
 */
private val SHADOW_ROOM = DiscShadowRoom

/** 快速收进后层的淡出段：0.55 之前保持不透明，之后平滑淡出。 */
private fun backFade(progress: Float): Float {
    val t = ((progress - 0.55f) / 0.45f).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

internal fun GraphicsLayerScope.applyDockCardStack(progress: Float, slotPx: Float, incoming: Boolean) {
    val p = progress.coerceIn(0f, 1f)
    val depth = if (incoming) 1f - p else p
    translationX = STACK_BACK_LEFT.toPx() * depth
    translationY = STACK_BACK_TOP.toPx() * depth
    if (!incoming) translationY += slotPx * 1.4f * p * (1f - p)
    rotationZ = STACK_BACK_ROTATION * depth
    scaleX = 1f - (1f - STACK_BACK_SCALE) * depth
    scaleY = scaleX
    alpha = if (incoming) p else 1f - backFade(p)
}

@Composable
internal fun MainDockStack(
    settings: SettingsBindings,
    visual: MainBottomNavigationVisual,
    onSearch: () -> Unit,
    onOpenVideo: (VideoItem) -> Unit,
) {
    val interactiveMaterial = LocalTeakThemeMode.current in setOf(ThemeMode.Color, ThemeMode.Origin)
    val slot = TeakFloatingTabBarDefaults.CurrentHeight
    val discAvailable = visual.discSlot > 0.01f
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val state = remember(density, scope) {
        DockStackStateHolder(
            slotPx = with(density) { slot.toPx() },
            scope = scope,
            horizontalTriggerPx = with(density) { HORIZONTAL_TRIGGER_DP.dp.toPx() },
        )
    }
    val slotPx = with(density) { slot.toPx() }
    val tapSlop = with(density) { 6.dp.toPx() }

    LaunchedEffect(discAvailable) { state.syncAvailability(discAvailable) }
    // 只跟踪“是否正在切换”这个布尔值；每帧的进度都在 graphicsLayer 里读，避免逐帧重组两张卡。
    val transitioning by remember(state) { derivedStateOf { state.transition > 0.001f } }
    // 切换过半后把后层升到最上面，让被划走的卡真正“钻到后面”，而不是一直压在上面淡出。
    val incomingOnTop by remember(state) {
        derivedStateOf { state.dismiss > 0.001f || state.switch >= 0.55f }
    }

    Box(
        modifier = Modifier
            .size(slot)
            .pointerInput(discAvailable, state.showDisc, interactiveMaterial) {
                dockStackGestures(
                    state = state,
                    discAvailable = discAvailable,
                    tapSlop = tapSlop,
                    interactiveMaterial = interactiveMaterial,
                    onTapSearch = onSearch,
                    // COUI 堆叠唱片仅提供锚点；其余模式由唱片自己的手势打开一次。
                    onTapDisc = { state.discTapTarget.openOriginal?.invoke() },
                    onToggleDisc = { AppGraph.discDependencies.playback.togglePlayPause() },
                )
            },
    ) {
        DockFrontCard(state, slot, slotPx, if (incomingOnTop) 0f else 1f, settings, onSearch, onOpenVideo)
        if (transitioning) {
            DockBackCard(state, slot, if (incomingOnTop) 1f else 0f, settings, onSearch, onOpenVideo)
        }
    }
}

@Composable
private fun DockFrontCard(
    state: DockStackStateHolder,
    slot: Dp,
    slotPx: Float,
    zIndex: Float,
    settings: SettingsBindings,
    onSearch: () -> Unit,
    onOpenVideo: (VideoItem) -> Unit,
) {
    val isDisc = state.currentIsDisc
    Box(Modifier.fillMaxSize().zIndex(zIndex), contentAlignment = Alignment.Center) {
        // 图层比卡片大出一圈阴影空间，材质阴影不会被 54dp 的槽位裁成方形。
        Box(
            modifier = Modifier
                .requiredSize(slot + SHADOW_ROOM * 2)
                .graphicsLayer {
                    val dismiss = state.dismiss
                    val horizontalShift = if (isDisc) state.horizontal * slotPx * 0.35f else 0f
                    if (dismiss > 0f) {
                        // 上滑关闭：唱片向上淡出，后面的搜索键同时升到前层。
                        translationX = horizontalShift
                        translationY = -dismiss * slotPx * 0.9f
                        rotationZ = dismiss * 6f
                        val s = 1f - dismiss * 0.05f
                        scaleX = s
                        scaleY = s
                        alpha = (1f - dismiss).coerceIn(0f, 1f)
                    } else {
                        // 下滑切换：先跟手下沉一点，再收进后层（缩小、旋转、移到后层偏移位）并淡出；
                        // 后层卡同时升到前层。这样被划走的卡是“跑到后面”，不会在底边直接消失。
                        applyDockCardStack(state.switch, slotPx, incoming = false)
                        translationX += horizontalShift
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            DockCard(isDisc, slot, settings, onSearch, onOpenVideo, state.discTapTarget)
        }
    }
}

@Composable
private fun DockBackCard(
    state: DockStackStateHolder,
    slot: Dp,
    zIndex: Float,
    settings: SettingsBindings,
    onSearch: () -> Unit,
    onOpenVideo: (VideoItem) -> Unit,
) {
    Box(Modifier.fillMaxSize().zIndex(zIndex), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .requiredSize(slot + SHADOW_ROOM * 2)
                .graphicsLayer {
                    // 后层卡从后层偏移位升到前层；同样给阴影留出图层空间。
                    applyDockCardStack(state.transition, slot.toPx(), incoming = true)
                },
            contentAlignment = Alignment.Center,
        ) {
            DockCard(state.incomingIsDisc, slot, settings, onSearch, onOpenVideo, state.discTapTarget)
        }
    }
}

@Composable
private fun DockCard(
    isDisc: Boolean,
    slot: Dp,
    settings: SettingsBindings,
    onSearch: () -> Unit,
    onOpenVideo: (VideoItem) -> Unit,
    discTapTarget: DiscTapTarget,
) {
    val color = LocalTeakThemeMode.current in setOf(ThemeMode.Color, ThemeMode.Origin)
    // 槽位仲裁点击和拖动；COUI 材质仍可观察触点。唱片表面按自己的圆形绘制投影。
    Box(
        modifier = Modifier
            .size(slot)
            .then(if (color) Modifier else Modifier.blockTouches(true)),
        contentAlignment = Alignment.Center,
    ) {
        if (isDisc) {
            BackgroundPlayDisc(
                settings = settings,
                dependencies = AppGraph.discDependencies,
                modifier = Modifier.fillMaxSize(),
                size = slot,
                outerSize = slot,
                breathEnabled = false,
                externalGestureOwner = if (color) discTapTarget else null,
                onOpenFallback = onOpenVideo,
            )
        } else {
            MainBottomSearchButton(alpha = 1f, onClick = onSearch)
        }
    }
}
