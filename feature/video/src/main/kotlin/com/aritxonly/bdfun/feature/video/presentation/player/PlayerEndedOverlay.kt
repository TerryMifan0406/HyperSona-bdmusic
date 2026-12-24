package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.icons.teakBackIcon
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.navigation.teakPressScale
import com.kyant.shapes.Capsule
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Home
import top.yukonga.miuix.kmp.icon.glass.StarOutline

@Composable
internal fun PlayerEndedOverlay(
    presentation: VideoPlayerPresentation,
    navigation: VideoNavigationActions,
    ui: VideoPlayerUiStateHolder,
    ports: PlayerRenderPorts,
    onReplay: () -> Unit,
    onRelated: (com.aritxonly.bdfun.core.model.video.VideoItem) -> Unit,
) {
    val tapFeedback = com.aritxonly.teakui.theme.rememberTeakTapFeedback()
    BoxWithConstraints(
        Modifier.fillMaxSize().zIndex(8f).background(Color(0xDA121216))
            .then(if (presentation.immersiveStatusBar || presentation.fullscreen) Modifier.statusBarsPadding() else Modifier),
    ) {
        if (presentation.fullscreen) {
            FullscreenEndedContent(presentation, navigation, ui, ports, maxWidth, onReplay, onRelated)
        } else {
            InlineEndedContent(presentation, navigation, ports, onReplay, onRelated) {
                tapFeedback()
                ui.halfMoreOpen.value = true
            }
        }
    }
}

@Composable
private fun FullscreenEndedContent(
    presentation: VideoPlayerPresentation,
    navigation: VideoNavigationActions,
    ui: VideoPlayerUiStateHolder,
    ports: PlayerRenderPorts,
    width: Dp,
    onReplay: () -> Unit,
    onRelated: (com.aritxonly.bdfun.core.model.video.VideoItem) -> Unit,
) {
    val info = presentation.fullscreenInfo
    val actions = ports.fullscreenActions
    val chrome = ports.fullscreenVisuals()
    val accent = chrome.appearance.accentColor
    val narrow = width < 530.dp
    val inset = fullscreenRecommendationInset(width)
    Column(Modifier.fillMaxSize().padding(vertical = 8.dp)) {
        Box(Modifier.padding(start = inset)) {
            EndIconButton(teakBackIcon(), "退出全屏", navigation.onBackClick, LocalOpenVideoStack.current)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            val author: @Composable () -> Unit = {
                VideoAuthorRow(
                    identity = VideoAuthorIdentity(info.author, info.authorFace, info.video.authorSummary, info.followed, info.video.authorFollowers, info.video.authorVideos),
                    palette = VideoAuthorPalette(Color.White, Color.White.copy(alpha = 0.66f), FullscreenOptionPanelFill, accent),
                    avatar = chrome.slots.avatar,
                    onOpenSpace = navigation.onAuthorClick,
                    onFollow = actions.onOpenSpace,
                    compact = true,
                )
            }
            val social: @Composable () -> Unit = {
                Row(horizontalArrangement = Arrangement.spacedBy(if (narrow) 2.dp else 8.dp)) {
                    EndAction(teakIcons.Refresh, "重播", onReplay)
                    EndAction(if (info.liked) chrome.appearance.icons.likeFilled else chrome.appearance.icons.likeOutline,
                        "点赞", actions.onLike, if (info.liked) accent else Color.White, scaleOnPress = true)
                    EndAction(
                        MiuixIcons.Glass.StarOutline,
                        "收藏", {
                            ui.controlsVisible.value = true
                            ui.fsPanel.value = FullscreenPanel.Favorite
                            actions.onRequestFavorites()
                        }, if (info.favorited) accent else Color.White,
                    )
                    EndAction(teakIcons.Share, "分享", actions.onShare)
                }
            }
            Column(Modifier.padding(horizontal = inset)) {
                if (narrow) {
                    author()
                    social()
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { author() }
                        social()
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            if (presentation.related.isEmpty()) {
                Text("播放完成", color = Color.White, fontSize = 16.sp, modifier = Modifier.padding(start = inset))
            } else {
                Text("推荐视频", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(start = inset))
                Spacer(Modifier.height(8.dp))
                FullscreenRecommendationRow(presentation.related, ports.feedback.endedRecommendations, onRelated)
            }
        }
    }
}

@Composable
private fun InlineEndedContent(
    presentation: VideoPlayerPresentation,
    navigation: VideoNavigationActions,
    ports: PlayerRenderPorts,
    onReplay: () -> Unit,
    onRelated: (com.aritxonly.bdfun.core.model.video.VideoItem) -> Unit,
    onMore: () -> Unit,
) {
    val openStack = LocalOpenVideoStack.current
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            EndIconButton(teakBackIcon(), "返回", navigation.onBackClick, openStack)
            EndIconButton(MiuixIcons.Regular.Home, "返回首页", navigation.onHomeClick, openStack)
            Spacer(Modifier.weight(1f))
            EndIconButton(teakIcons.More, "更多", onMore)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            val video = presentation.related.firstOrNull()
            if (video == null) {
                Text("播放完成", color = Color.White, fontSize = 15.sp)
            } else {
                Text("推荐视频", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
                ports.feedback.endedRecommendations.relatedRow(video) {
                    onRelated(video)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            EndAction(teakIcons.Refresh, "重播", onReplay)
            EndAction(teakIcons.Share, "分享", ports.fullscreenActions.onShare)
        }
    }
}

@Composable
private fun EndIconButton(icon: ImageVector, label: String, onClick: () -> Unit, onLongClick: (() -> Unit)? = null) {
    Box(Modifier.size(36.dp).clip(Capsule()).combinedClickable(onClick = onClick, onLongClick = onLongClick), contentAlignment = Alignment.Center) {
        AppGlyph(icon, Color.White, size = 20.dp, contentDescription = label)
    }
}

@Composable
private fun EndAction(
    icon: ImageVector, label: String, onClick: () -> Unit, tint: Color = Color.White, scaleOnPress: Boolean = false,
) = EndAction(label, onClick, tint, scaleOnPress) { AppGlyph(icon, tint, size = 18.dp) }

@Composable
private fun EndAction(
    icon: Int, label: String, onClick: () -> Unit, tint: Color = Color.White, scaleOnPress: Boolean = false,
) = EndAction(label, onClick, tint, scaleOnPress) { AppGlyph(icon, tint, size = 18.dp) }

@Composable
private fun EndAction(
    label: String, onClick: () -> Unit, tint: Color, scaleOnPress: Boolean, icon: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val scale = if (scaleOnPress) Modifier.teakPressScale(interaction) else Modifier
    Row(
        Modifier.height(34.dp).then(scale).clip(Capsule())
            .clickable(interactionSource = interaction, indication = if (scaleOnPress) null else androidx.compose.foundation.LocalIndication.current,
                onClick = onClick)
            .padding(horizontal = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        Text(label, color = tint, fontSize = 12.sp, maxLines = 1)
    }
}
