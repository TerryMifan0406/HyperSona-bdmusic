package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.aritxonly.bdfun.core.model.video.VideoItem

class PlayerGestureOptions(
    val verticalGesturesEnabled: () -> Boolean,
    val boostDefaultSpeed: () -> Float,
    val centerSwipeEnabled: () -> Boolean,
    val boostSwipeEnabled: () -> Boolean,
    /** 全局震动开关：关闭后长按加速等手势不再触发触感。 */
    val hapticsEnabled: () -> Boolean = { true },
)
class PlayerFullscreenVisuals(
    val appearance: FullscreenAppearance, val slots: FullscreenChromeSlots,
    val danmakuOn: Boolean, val backgroundPlay: Boolean,
    val chapterProgressAlwaysVisible: Boolean = true,
    val onChapterProgressAlwaysVisibleChanged: (Boolean) -> Unit = {},
    val chapterSheetMaxHeight: androidx.compose.ui.unit.Dp? = null,
    val viewerVip: Boolean = false,
)

typealias StyledDanmakuSender = suspend (String, Int, Int, Int, com.aritxonly.bdfun.core.domain.DanmakuSendAppearance) -> Boolean

class PlayerDanmakuComposePorts(
    val sender: () -> StyledDanmakuSender?,
    val allowVipColor: Boolean,
    val allowUpIdentity: Boolean,
)

class PlayerFeedbackSlots(
    val buffering: @Composable (Modifier) -> Unit,
    val seekThumbnail: @Composable (Long, Modifier) -> Boolean,
    val endedRecommendations: PlayerEndedRecommendationSlots,
    val showFullscreenRecommendations: () -> Boolean,
)

class PlayerEndedRecommendationSlots(
    val relatedRow: @Composable (VideoItem, () -> Unit) -> Unit,
    val gridCard: @Composable (VideoItem, Modifier, Color, () -> Unit) -> Unit,
)

/** app提供原平台动作/资源/共用弹幕适配；模块拥有原绘制与指针树。 */
class PlayerRenderPorts(
    val page: PlayerPageHost,
    val gestures: PlayerGestureOptions,
    val fullscreenActions: FullscreenActions,
    val picture: VideoPictureSettings,
    val surface: PlayerSurfaceSlots,
    val feedback: PlayerFeedbackSlots,
    val cover: @Composable (String, Modifier) -> Unit,
    val inlineAppearance: () -> InlinePlayerAppearance,
    val fullscreenVisuals: @Composable () -> PlayerFullscreenVisuals,
    val danmakuComposer: PlayerDanmakuComposePorts,
    val danmakuOverlays: @Composable androidx.compose.foundation.layout.BoxScope.(Boolean) -> Unit,
    val inlineMore: @Composable () -> Unit,
)
