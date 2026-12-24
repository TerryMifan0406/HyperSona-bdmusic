package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.bdfun.core.common.formatCount

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.model.video.VideoDetail
import com.aritxonly.teakui.icons.AppGlyph
import com.kyant.shapes.Capsule
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun VideoMetadataAuthor(content: VideoMetadataContent, interaction: com.aritxonly.bdfun.feature.video.application.VideoInteractionState, actions: VideoMetadataActions, appearance: VideoMetadataAppearance, slots: VideoMetadataSlots) {
    val colors = MiuixTheme.colorScheme
    VideoAuthorRow(
        identity = VideoAuthorIdentity(
            content.detail?.ownerName ?: content.video.ownerName,
            content.detail?.ownerFace ?: content.video.ownerFace,
            videoAuthorSummary(content.upFollowers, content.upVideos, content.detail),
            interaction.followed, content.upFollowers, content.upVideos,
        ),
        palette = VideoAuthorPalette(colors.onBackground, colors.onBackgroundVariant,
            colors.surfaceContainerHigh, appearance.accentColor),
        avatar = slots.avatar,
        onOpenSpace = actions.onOpenSpace,
        onFollow = actions.toggleFollow,
    )
}

internal fun videoAuthorSummary(followers: Long, videos: Long, detail: VideoDetail?): String = when {
    followers > 0L || videos > 0L -> "粉丝 ${formatCount(followers)}    投稿 ${formatCount(videos)}"
    else -> detail?.ownerSign.orEmpty().ifBlank { detail?.tname.orEmpty().ifEmpty { "UP 主" } }
}

internal data class VideoAuthorIdentity(
    val name: String, val face: String, val summary: String, val followed: Boolean,
    val followers: Long = 0, val videos: Long = 0,
)
internal data class VideoAuthorPalette(val text: Color, val secondary: Color, val surface: Color, val accent: Color)

@Composable
internal fun VideoAuthorRow(
    identity: VideoAuthorIdentity,
    palette: VideoAuthorPalette,
    avatar: @Composable (String, Modifier) -> Unit,
    onOpenSpace: () -> Unit,
    onFollow: () -> Unit,
    compact: Boolean = false,
) {
    val tapFeedback = com.aritxonly.teakui.theme.rememberTeakTapFeedback()
    Row(verticalAlignment = Alignment.CenterVertically) {
        // 整块「头像 + 昵称 + 粉丝信息」都是进入 UP 主空间的热区，不再只有头像能点。
        Row(
            modifier = Modifier
                .weight(1f, fill = !compact)
                .clickable(
                    interactionSource = null,
                    indication = null,
                ) {
                    onOpenSpace()
                }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            avatar(identity.face, Modifier.size(40.dp).clip(CircleShape).background(palette.surface))
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f, fill = !compact).offset(y = 1.dp)) {
                androidx.compose.foundation.text.selection.SelectionContainer {
                    Text(
                        text = identity.name,
                        color = palette.text,
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        fontWeight = FontWeight.Medium,
                        maxLines = if (compact) 1 else Int.MAX_VALUE,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.size(2.dp))
                if (identity.followers > 0L || identity.videos > 0L) {
                    Row(Modifier.offset(x = 1.dp), verticalAlignment = Alignment.CenterVertically) {
                        com.aritxonly.bdfun.design.UserStatValue(
                            formatCount(identity.followers), com.aritxonly.bdfun.design.UserStatKind.Fans,
                            palette.secondary, 11.sp, fontWeight = FontWeight.Medium, lineHeight = 14.sp,
                        )
                        Spacer(Modifier.size(8.dp))
                        com.aritxonly.bdfun.design.UserStatValue(
                            formatCount(identity.videos), com.aritxonly.bdfun.design.UserStatKind.Videos,
                            palette.secondary, 11.sp, fontWeight = FontWeight.Medium, lineHeight = 14.sp,
                        )
                    }
                } else {
                    Text(
                        text = identity.summary, fontWeight = FontWeight.Medium, color = palette.secondary,
                        fontSize = 11.sp, lineHeight = 14.sp,
                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        maxLines = 1, modifier = Modifier.offset(x = 1.dp),
                    )
                }
            }
        }
        Spacer(Modifier.width(10.dp))
        com.aritxonly.bdfun.design.FollowChip(
            followed = identity.followed, surface = palette.surface, accent = palette.accent,
            secondary = palette.secondary, onClick = { tapFeedback(); onFollow() },
        )
    }
}
