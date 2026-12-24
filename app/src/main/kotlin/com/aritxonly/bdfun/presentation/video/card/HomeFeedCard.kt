package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.teakContainerRadius
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.feature.home.presentation.HomeLargeCardAutoPlay
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 共享卡片保持原anchor与绘制；首页模块只传入打开/长按动作。 */
@Composable
internal fun HomeFeedCard(
    video: VideoItem,
    largeCards: Boolean,
    autoPlay: HomeLargeCardAutoPlay,
    onOpen: () -> Unit,
    onLongClick: (Rect) -> Unit,
    onMoreClick: (Rect) -> Unit,
    moreMorphState: com.aritxonly.teakui.navigation.TeakMorphMenuState? = null,
    onMoreMorphTrigger: (() -> Unit)? = null,
) {
    val density = LocalDensity.current
    val context = LocalContext.current
    val colors = MiuixTheme.colorScheme
    val oneTake = rememberOneTakeAnchor()
    val radiusPx = with(density) { teakContainerRadius(if (largeCards) 14.dp else 16.dp).toPx() }
    val bgArgb = colors.background.toArgb()
    // 刚点“不感兴趣”的卡留在原位：封面重度模糊，卡内只保留一个撤销入口。
    val blurred = video.bvid in com.aritxonly.bdfun.feature.home.presentation.LocalHomeBlurredBvids.current
    val undo = com.aritxonly.bdfun.feature.home.presentation.LocalHomeUndoAction.current
    val undoMessage = if (blurred) {
        com.aritxonly.bdfun.feature.home.presentation.LocalHomeUndoMessages.current[video.bvid]
    } else null
    val undoThis = if (blurred) ({ undo(video.bvid) }) else null
    val openCard = {
        oneTake.open(
            context = context,
            video = video,
            radiusPx = radiusPx,
            backgroundColor = bgArgb,
        ) { onOpen() }
    }
    val isEpisode = video.recommendationEpisodeId > 0L
    val playing = largeCards && autoPlay.playing && !blurred && !isEpisode
    val autoPlayMedia: (@Composable BoxScope.() -> Unit)? = if (playing) {
        {
            InlineVideoPlayer(
                video = video,
                muted = autoPlay.muted,
                quality = autoPlay.quality,
                modifier = Modifier.fillMaxSize(),
            )
        }
    } else null
    if (largeCards) {
        VideoLargeCard(video = video, modifier = oneTake.modifier,
            onClick = if (blurred) ({}) else openCard,
            onLongPressRect = if (blurred || isEpisode) null else onLongClick,
            onMoreClick = if (blurred || isEpisode) null else onMoreClick,
            moreMorphState = moreMorphState.takeUnless { isEpisode }, onMoreMorphTrigger = onMoreMorphTrigger,
            autoPlayUi = LargeCardAutoPlayUi(
                media = autoPlayMedia,
                muted = autoPlay.muted,
                onToggleMute = if (playing) autoPlay.onToggleMuted else null,
            ),
            undo = VideoCardUndo(blurred = blurred, undoOnly = blurred, onUndo = undoThis, undoMessage = undoMessage))
    } else {
        VideoGridCard(video = video, modifier = oneTake.modifier,
            onClick = if (blurred) ({}) else openCard,
            onLongPressRect = if (blurred || isEpisode) null else onLongClick,
            onMoreClick = if (blurred || isEpisode) null else onMoreClick,
            more = VideoCardMorph(moreMorphState.takeUnless { isEpisode }, onMoreMorphTrigger),
            undo = VideoCardUndo(
                blurred = blurred, undoOnly = blurred, onUndo = undoThis, undoMessage = undoMessage,
            ))
    }
}
