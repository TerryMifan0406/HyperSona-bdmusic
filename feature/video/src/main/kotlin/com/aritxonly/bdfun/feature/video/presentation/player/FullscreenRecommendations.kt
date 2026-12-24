package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.chrome.TeakMotion
import kotlinx.coroutines.launch

internal fun fullscreenRecommendationInset(width: Dp): Dp = if (width < 530.dp) 16.dp else 38.dp
val PlayerVideoCardSurface = Color.Black.copy(alpha = 0.45f)
private const val RecommendationScrimOpacity = 0.62f

// 推荐遮罩会再压暗旧控件。按叠色后的亮度补偿，两个遮罩交接时中间不会变亮。
internal fun recommendationChromeOpacity(progress: Float): Float =
    (1f - progress) / (1f - RecommendationScrimOpacity * progress)

@Composable
internal fun FullscreenRecommendationRow(
    related: List<VideoItem>, slots: PlayerEndedRecommendationSlots,
    onOpen: (VideoItem) -> Unit, modifier: Modifier = Modifier,
    cardSurface: Color = FullscreenOptionPanelFill,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // 固定卡片宽度让标题和作者行在横竖屏保持相同的整体比例。
        val cardWidth = 176.dp
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = fullscreenRecommendationInset(maxWidth)),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(related) { video ->
                slots.gridCard(video, Modifier.width(cardWidth), cardSurface) { onOpen(video) }
            }
        }
    }
}

internal class RecommendationDrawerMotion {
    private val reveal = Animatable(0f)
    var active by mutableStateOf(false)
        private set

    val fraction get() = reveal.value

    suspend fun settle(open: Boolean) {
        if (open) active = true
        val target = if (open) 1f else 0f
        if (TeakMotion.enabled) {
            reveal.animateTo(target, tween(320, easing = FastOutSlowInEasing))
        } else {
            reveal.snapTo(target)
        }
        if (!open) active = false
    }
}

@Composable
internal fun FullscreenRecommendations(
    media: VideoMediaInput, presentation: VideoPlayerPresentation, navigation: VideoNavigationActions,
    ui: VideoPlayerUiStateHolder, ports: PlayerRenderPorts,
) {
    if (!presentation.fullscreen || presentation.pictureInPicture ||
        !ports.feedback.showFullscreenRecommendations() || presentation.related.isEmpty() ||
        ui.fsLocked.value || ui.fsAudioOnly.value
    ) return

    key(media.bvid, presentation.fullscreenInfo.currentCid) {
        FullscreenRecommendationDrawer(presentation.related, navigation, ui, ports)
    }
}

@Composable
private fun FullscreenRecommendationDrawer(
    related: List<VideoItem>, navigation: VideoNavigationActions,
    ui: VideoPlayerUiStateHolder, ports: PlayerRenderPorts,
) {
    val motion = ui.recommendationDrawer
    val scope = rememberCoroutineScope()
    DisposableEffect(motion) {
        onDispose {
            if (motion.active && ui.recommendationDrawer === motion) {
                ui.recommendationDrawer = RecommendationDrawerMotion()
            }
        }
    }
    val controlsVisible by ui.controlsVisible
    val controlsAvailable = controlsVisible && !ui.fsScrubbing.value && !ui.fsInputOpen.value &&
        ui.fsPanel.value == FullscreenPanel.None && !ui.fsPanelTransitionVisible.value
    if (!motion.active && !controlsAvailable) return

    val close = {
        scope.launch {
            motion.settle(false)
            showControlsAfterRecommendations(ui, ports.page)
        }
        Unit
    }
    BackHandler(enabled = motion.active, onBack = close)
    BoxWithConstraints(Modifier.fillMaxSize().zIndex(21f).clipToBounds()) {
        if (motion.active) {
            Box(Modifier.fillMaxSize()
                .drawBehind { drawRect(Color.Black, alpha = RecommendationScrimOpacity * motion.fraction) }
                .clickable(interactionSource = null, indication = null, onClick = close))
            FullscreenRecommendationRow(
                related, ports.feedback.endedRecommendations, { navigation.onRelatedClick(it) },
                Modifier.align(Alignment.BottomCenter).padding(bottom = 34.dp).graphicsLayer {
                    translationX = (1f - motion.fraction) * size.width
                    alpha = motion.fraction
                },
                cardSurface = PlayerVideoCardSurface,
            )
        }
        val showPeek by remember(motion) { derivedStateOf { motion.fraction < 1f } }
        if (controlsAvailable && showPeek) {
            RecommendationPeek(
                cover = related.first().cover,
                image = ports.cover,
                modifier = Modifier.align(Alignment.BottomEnd)
                    .padding(bottom = if (maxWidth < 530.dp) 136.dp else 92.dp)
                    .offset(x = 25.dp)
                    .graphicsLayer { alpha = 1f - motion.fraction }
                    .clickable(
                        interactionSource = null, indication = null,
                        enabled = !motion.active, role = Role.Button,
                    ) {
                        scope.launch { motion.settle(true) }
                    },
            )
        }
    }
}

private fun showControlsAfterRecommendations(ui: VideoPlayerUiStateHolder, page: PlayerPageHost) {
    ui.controlsVisible.value = true
    page.controlsVisible = true
    ui.interactionTick.intValue++
}

@Composable
private fun RecommendationPeek(
    cover: String, image: @Composable (String, Modifier) -> Unit, modifier: Modifier,
) {
    Row(
        modifier.semantics { contentDescription = "显示推荐视频" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(width = 20.dp, height = 45.dp), contentAlignment = Alignment.Center) {
            AppGlyph(teakIcons.ArrowRight, size = 20.dp, tint = Color.White, modifier = Modifier.rotate(180f))
        }
        image(cover, Modifier.size(width = 102.dp, height = 58.dp).clip(RoundedCornerShape(10.dp)))
    }
}
