package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.common.formatCount
import com.aritxonly.bdfun.design.PlayGlyph
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextStyle
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.icons.ResourceGlyph
import com.aritxonly.teakui.icons.teakBackIcon
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ExpandLess
import top.yukonga.miuix.kmp.icon.basic.ArrowUpDown

@Composable
internal fun BoxScope.PortraitChrome(
    info: FullscreenPlayerInfo, playback: FullscreenPlaybackState, actions: FullscreenActions,
    panel: (FullscreenPanel) -> Unit, scrub: FullscreenScrubActions, appearance: FullscreenAppearance,
    slots: FullscreenChromeSlots, mode: PortraitMode,
) {
    val player = LocalPortraitActions.current ?: return
    Box(Modifier.fillMaxSize().portraitStoryGestures(
        onTap = {
            mode.manualPause = playback.playing
            actions.onPlayPause()
        },
        boost = mode.boostActions,
    ))
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        PlayerIconButton(mode.directExit ?: actions.onBack, size = 44.dp) { AppGlyph(teakBackIcon(), Color.White, size = 22.dp) }
        if (viewerText(info).isNotBlank()) {
            ViewerGlyph()
            Spacer(Modifier.width(4.dp))
            Text(viewerText(info), color = Color.White.copy(alpha = .86f), fontSize = 11.sp)
        }
        Spacer(Modifier.weight(1f))
        PlayerIconButton(mode.search, size = 44.dp) { AppGlyph(teakIcons.Search, Color.White, size = 21.dp) }
        PlayerIconButton({ panel(FullscreenPanel.More) }, size = 44.dp) {
            AppGlyph(teakIcons.More, Color.White, size = 21.dp)
        }
    }
    if (mode.manualPause && !playback.playing && playback.durationMs > 0 && !playback.scrubbing) {
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Box {
                androidx.compose.foundation.Image(
                    painter = androidx.compose.ui.res.painterResource(appearance.icons.play),
                    contentDescription = null,
                    colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color.Black.copy(alpha = .38f)),
                    modifier = Modifier.size(52.dp).offset(y = 1.dp).blur(3.dp, BlurredEdgeTreatment.Unbounded),
                )
                PlayGlyph(appearance.icons.play, Color.White.copy(alpha = .96f), 52.dp)
            }
            val timeStyle = with(androidx.compose.ui.platform.LocalDensity.current) {
                TextStyle(fontSize = 14.sp, shadow = Shadow(Color.Black.copy(alpha = .55f), Offset(0f, 1.dp.toPx()), 2.dp.toPx()))
            }
            Row(Modifier.padding(top = 8.dp)) {
                Text(formatPlayTime(playback.positionMs), color = Color.White, style = timeStyle)
                Text(" / " + formatPlayTime(playback.durationMs), color = Color.White.copy(alpha = .72f), style = timeStyle)
            }
        }
    }
    Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                VideoAuthorRow(
                    identity = VideoAuthorIdentity(info.author, info.authorFace, info.video.authorSummary, info.followed, info.video.authorFollowers, info.video.authorVideos),
                    palette = VideoAuthorPalette(Color.White, Color.White.copy(alpha = .66f),
                        FullscreenOptionPanelFill, appearance.accentColor),
                    avatar = slots.avatar, onOpenSpace = player.navigation.onAuthorClick,
                    onFollow = actions.onOpenSpace, compact = true,
                )
                PortraitCaption(info, actions)
            }
            PortraitRail(info.interaction, actions, panel, appearance, player.interaction.onCommandCoin)
        }
        FullscreenSeekBar(playback.positionMs, playback.durationMs, playback.bufferedMs, actions.onSeek,
            Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(28.dp),
            scrub = scrub,
            accentColor = appearance.accentColor)
        PortraitToolbar(playback.danmakuEnabled, actions, panel, appearance)
    }
}

@Composable
private fun PortraitCaption(info: FullscreenPlayerInfo, actions: FullscreenActions) {
    if (info.collectionStartIndex >= 0 || info.partCount > 1) {
        PortraitSeason(info.video.seasonTitle, actions.onEpisodes)
    }
    PortraitTitle(info.title, info.video.stats.views, info.video.stats.danmakuCount, info.video.stats.pubdate)
}

@Composable
internal fun PortraitSeason(title: String, onEpisodes: () -> Unit) {
    Row(Modifier.clickable(onClick = onEpisodes).padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically) {
        AppGlyph(teakIcons.Playlist, Color.White, size = 16.dp)
        Text(title.ifBlank { "选集" }, Modifier.weight(1f, fill = false).padding(start = 5.dp),
            color = Color.White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        AppGlyph(teakIcons.ChevronForward, Color.White, size = 16.dp)
    }
}

@Composable
internal fun PortraitTitle(title: String, views: Long, danmaku: Long, pubdate: Long) {
    Text(title, color = Color.White, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    val mode = LocalPortraitMode.current
    Row(Modifier.fillMaxWidth().clickable(enabled = LocalPortraitActions.current != null) {
        mode?.detailTab = 0
    }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        val tint = Color.White.copy(alpha = .85f)
        VideoStatisticsLine(views, danmaku, pubdate, tint, Modifier.weight(1f), maxLines = 1) { play ->
            val icons = teakIcons.drawables
            AppGlyph(if (play) icons.SquarePlay else icons.SquareText, tint, size = 13.dp)
        }
        VideoDescriptionChevron(Color.White) { 1f }
    }
}

@Composable
internal fun PortraitRail(
    info: FullscreenInteractionInfo, actions: FullscreenActions?, panel: (FullscreenPanel) -> Unit,
    appearance: FullscreenAppearance, coin: () -> Unit,
) {
    val mode = LocalPortraitMode.current
    val accent = appearance.accentColor
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        RailAction(info.likeCount, actions?.onLike ?: {}) {
            ResourceGlyph(appearance.icons.likeFilled,
                if (info.liked) accent else Color.White, size = 30.dp)
        }
        RailAction(info.replyCount, { if (actions != null) mode?.detailTab = 1 }) {
            AppGlyph(filledReplyIcon(), Color.White, size = 30.dp, contentDescription = "评论")
        }
        RailAction(info.coins, coin) {
            ResourceGlyph(teakIcons.drawables.CoinsFilled, if (info.coined) accent else Color.White, size = 30.dp)
        }
        RailAction(info.favoriteCount, { panel(FullscreenPanel.Favorite); actions?.onRequestFavorites?.invoke() }) {
            ResourceGlyph(teakIcons.drawables.StarFilled, if (info.favorited) accent else Color.White, size = 30.dp)
        }
        RailAction(info.shareCount, actions?.onShare ?: {}) { ResourceGlyph(appearance.icons.share, Color.White, size = 30.dp) }
    }
}

@Composable
private fun RailAction(count: Long, click: () -> Unit, icon: @Composable () -> Unit) {
    Column(Modifier.widthIn(min = 48.dp).clickable(onClick = click).padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            Box(Modifier.offset(y = 1.dp).blur(2.dp, BlurredEdgeTreatment.Unbounded)
                .graphicsLayer { alpha = .28f; colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color.Black) }) { icon() }
            icon()
        }
        Text(if (count < 0) "" else formatCount(count), color = Color.White, fontSize = 12.sp, style = TextStyle(shadow = Shadow(Color.Black.copy(.45f), Offset(0f, 1f), 4f)))
    }
}

@Composable
internal fun PortraitToolbar(
    danmakuEnabled: Boolean, actions: FullscreenActions?,
    panel: (FullscreenPanel) -> Unit, appearance: FullscreenAppearance,
) {
    val icons = appearance.icons
    Row(Modifier.fillMaxWidth().background(Color.Black).navigationBarsPadding()
        .padding(bottom = if (LocalPortraitMode.current?.bottomLift == true)
            com.aritxonly.teakui.chrome.TeakChromeDefaults.RaisedBottomBarExtra else 0.dp)
        .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        FullscreenSendDanmakuAction(actions?.onSendDanmaku ?: {}, portrait = true)
        PlayerIconButton(actions?.onToggleDanmaku ?: {}, size = 44.dp) {
            DanmakuToggleGlyph(icons.danmakuOn, icons.danmakuOff, enabled = danmakuEnabled)
        }
        PlayerIconButton({ panel(FullscreenPanel.Danmaku) }, size = 44.dp) {
            SlidersGlyph(icons.danmakuSettings)
        }
        PortraitModeButton(toDetail = true, onClick = actions?.onBack ?: {})
    }
}

@Composable
internal fun PortraitModeButton(toDetail: Boolean, onClick: () -> Unit) {
    val label = if (toDetail) "详情页" else "竖屏"
    val icon = if (toDetail) MiuixIcons.Regular.ExpandLess else MiuixIcons.Basic.ArrowUpDown
    Box(Modifier.size(if (toDetail) 46.dp else 38.dp, if (toDetail) 44.dp else 30.dp)
        .clickable(interactionSource = null, indication = null, onClick = onClick), contentAlignment = Alignment.Center) {
        AppGlyph(icon, Color.White, size = if (toDetail) 24.dp else 18.dp, contentDescription = label)
        QualityBadge(label, Modifier.align(Alignment.TopEnd).offset(x = 5.dp, y = if (toDetail) 0.dp else (-4).dp).wrapContentWidth(unbounded = true))
    }
}
