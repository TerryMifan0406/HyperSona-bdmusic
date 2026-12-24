package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.model.video.VideoDetail
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.icons.teakBackIcon

/** 邻页已有独立的暂停播放器，此处只绘制控件。 */
@Composable
fun PortraitPreview(
    item: VideoItem, fallback: VideoDetail?, appearance: FullscreenAppearance,
    slots: FullscreenChromeSlots, danmakuEnabled: Boolean,
) {
    val mode = LocalPortraitMode.current
    val pending = mode?.prepared?.get(item.bvid)
        ?: mode?.selected?.takeIf { it.item.bvid == item.bvid }
    val detail = pending?.detail?.state?.collectAsState()?.value?.detail ?: fallback
    val meta = pending?.metadata?.state?.collectAsState()?.value
    val followed = pending?.interaction?.state?.collectAsState()?.value?.followed
    val interaction = FullscreenInteractionInfo(
        liked = detail?.liked == true, likeCount = detail?.like ?: -1L, replyCount = detail?.reply ?: -1L,
        favorited = detail?.favorited == true, favoriteCount = detail?.favorite ?: -1L,
        shareCount = detail?.share ?: -1L, coins = detail?.coin ?: -1L, coined = detail?.coined == true,
        folders = emptyList(), folderIds = emptySet(), loggedIn = false,
    )
    Box(Modifier.fillMaxSize().fullscreenPlayerShade(true, FullscreenPanel.None, { 1f }, { 0f })) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            PlayerIconButton({}, 44.dp) { AppGlyph(teakBackIcon(), Color.White, size = 22.dp) }
            val viewers = meta?.onlineText.orEmpty().ifBlank {
                meta?.onlineCount?.takeIf { it > 0 }?.let { compactCount(it) }.orEmpty()
            }
            if (viewers.isNotBlank()) {
                ViewerGlyph()
                Spacer(Modifier.width(4.dp))
                Text("${viewers}人正在看", color = Color.White.copy(.86f), fontSize = 11.sp)
            }
            Spacer(Modifier.weight(1f))
            PlayerIconButton({}, 44.dp) { AppGlyph(teakIcons.Search, Color.White, size = 21.dp) }
            PlayerIconButton({}, 44.dp) { AppGlyph(teakIcons.More, Color.White, size = 21.dp) }
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp), verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                    VideoAuthorRow(VideoAuthorIdentity(detail?.ownerName ?: item.ownerName,
                        detail?.ownerFace ?: item.ownerFace, videoAuthorSummary(meta?.followers ?: 0, meta?.videos ?: 0, detail),
                        followed ?: detail?.isFollowed ?: item.isFollowed, meta?.followers ?: 0, meta?.videos ?: 0),
                        VideoAuthorPalette(Color.White, Color.White.copy(alpha = .66f),
                            FullscreenOptionPanelFill, appearance.accentColor),
                        slots.avatar, {}, {}, compact = true)
                    if (detail != null && (detail.episodes.isNotEmpty() || detail.pages.size > 1)) {
                        PortraitSeason(detail.seasonTitle) {}
                    }
                    PortraitTitle(detail?.title ?: item.title, detail?.play ?: item.play,
                        detail?.danmaku ?: item.danmaku, detail?.pubdate ?: item.pubdate)
                }
                PortraitRail(interaction, null, {}, appearance, {})
            }
            Box(Modifier.fillMaxWidth().height(28.dp).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.fillMaxWidth().height(2.dp).background(Color.DarkGray))
            }
            PortraitToolbar(danmakuEnabled, null, {}, appearance)
        }
    }
}
