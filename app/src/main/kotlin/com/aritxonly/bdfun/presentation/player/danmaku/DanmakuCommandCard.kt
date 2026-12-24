package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.aritxonly.bdfun.AppGraph
import com.aritxonly.bdfun.core.model.video.VideoItem
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.model.video.DanmakuCommand
import com.aritxonly.bdfun.core.model.video.DanmakuCommandKind
import com.aritxonly.teakui.icons.AppGlyph
import top.yukonga.miuix.kmp.theme.MiuixTheme
/** 互动卡里随视频/弹幕变化的一组状态与回调；集中成一个对象，避免卡片函数参数超限。 */
internal data class DanmakuCommandInteraction(
    val selected: Int?,
    val busy: Boolean,
    val actions: VideoInteractionActions,
    val videoLiked: Boolean,
    val voteCounts: Map<Int, Long>,
    val showVoteRatio: Boolean,
    val onLink: () -> Unit,
    val onSubmit: (Int) -> Unit,
    val authorFace: String = "",
    val followed: Boolean = false,
    val avatar: @Composable (String, Modifier) -> Unit = { _, _ -> },
    val onFollow: () -> Unit = {},
)

@Composable
internal fun DanmakuCommandCard(
    command: DanmakuCommand, interaction: DanmakuCommandInteraction, modifier: Modifier,
    onDismiss: () -> Unit,
) {
    if (command.kind == DanmakuCommandKind.Follow) {
        FollowCommandStrip(command.attentionType, interaction, modifier, onDismiss)
        return
    }

    if (command.kind == DanmakuCommandKind.Link) {
        var video by remember(command.linkBvid) { mutableStateOf<VideoItem?>(null) }
        LaunchedEffect(command.linkBvid) {
            video = if (command.linkBvid.isBlank()) null else {
                val result = AppGraph.videoRepository.videoDetail(command.linkBvid)
                val detail = when (result) {
                    is com.aritxonly.bdfun.core.common.Outcome.Success -> result.value
                    is com.aritxonly.bdfun.core.common.Outcome.Failure -> null
                }
                detail?.let { VideoItem(detail.bvid, detail.aid, detail.title, detail.cover, detail.ownerName,
                    detail.ownerFace, detail.ownerMid, detail.play, detail.danmaku, detail.duration, detail.pubdate) }
            }
        }
        val item = video
        if (item != null && item.cover.isNotBlank()) {
            Box(modifier) {
                PlayerVideoCard(item, Modifier, PlayerVideoCardSurface, interaction.onLink)
                Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(24.dp)
                    .clip(CircleShape).background(Color.Black.copy(alpha = 0.6f))
                    .clickable(onClick = onDismiss), contentAlignment = Alignment.Center) {
                    AppGlyph(teakIcons.Close, Color.White, size = 12.dp, contentDescription = "关闭")
                }
            }
            return
        }
    }

    val shape = RoundedCornerShape(14.dp)
    val vote = command.kind == DanmakuCommandKind.Vote
    Column(
        modifier = modifier
            .clip(shape)
            .background(Color.Black.copy(alpha = 0.68f))
            .border(0.5.dp, Color.White.copy(alpha = 0.22f), shape)
            .padding(if (vote) 6.dp else 10.dp),
        verticalArrangement = Arrangement.spacedBy(if (vote) 5.dp else 6.dp),
    ) {
        CommandCardHeader(command, Color.White, onDismiss, if (vote) 13.sp else 12.sp)
        CommandCardBody(command, interaction)
    }
}

@Composable
private fun FollowCommandStrip(
    type: Int,
    interaction: DanmakuCommandInteraction,
    modifier: Modifier,
    onDismiss: () -> Unit,
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        if (type !in 1..2) {
            UpFollowChip(interaction.authorFace, interaction.followed, interaction.avatar, onClick = interaction.onFollow)
            return@Box
        }

        val shape = RoundedCornerShape(50)
        val accent = MiuixTheme.colorScheme.primary
        val actions = interaction.actions
        Row(
            modifier = Modifier.clip(shape).background(Color.Black.copy(alpha = 0.68f))
                .border(0.5.dp, Color.White.copy(alpha = 0.22f), shape).padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            CapsuleIconButton(teakIcons.drawables.like(interaction.videoLiked),
                if (interaction.videoLiked) accent else Color.White,
                if (interaction.videoLiked) "取消点赞视频" else "点赞视频", actions.onLikeClick)
            CapsuleIconButton(teakIcons.drawables.CoinsFilled, Color.White, "投币", actions.onCommandCoin)
            CapsuleIconButton(teakIcons.drawables.Star, Color.White, "收藏", actions.onCommandFavorite)
            if (type == 2) {
                CapsuleIconButton(teakIcons.Add, if (interaction.followed) accent else Color.White,
                    if (interaction.followed) "已关注" else "关注", interaction.onFollow)
            }
            CapsuleIconButton(teakIcons.Close, Color.White.copy(alpha = 0.75f), "关闭", onDismiss)
        }
    }
}

@Composable
private fun CommandCardHeader(command: DanmakuCommand, contentColor: Color, onDismiss: () -> Unit, titleSize: androidx.compose.ui.unit.TextUnit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = command.text,
            color = contentColor,
            fontSize = titleSize,
            lineHeight = titleSize,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.width(4.dp))
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .clickable(interactionSource = null, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            AppGlyph(teakIcons.Close, contentColor.copy(alpha = 0.75f), size = 12.dp, contentDescription = "关闭")
        }
    }
}

@Composable
private fun CommandCardBody(
    command: DanmakuCommand,
    interaction: DanmakuCommandInteraction,
) {
    val contentColor = Color.White
    val selected = interaction.selected
    val busy = interaction.busy
    val voteCounts = interaction.voteCounts
    val showVoteRatio = interaction.showVoteRatio
    val onLink = interaction.onLink
    val onSubmit = interaction.onSubmit
    when (command.kind) {
        DanmakuCommandKind.Notice, DanmakuCommandKind.Follow -> Unit
        DanmakuCommandKind.Link -> CapsuleButton("打开关联视频", enabled = true, onClick = onLink)
        DanmakuCommandKind.Vote -> {
            val total = command.options.sumOf { voteCounts[it.value] ?: it.count }
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                command.options.forEach { option ->
                    val count = voteCounts[option.value] ?: option.count
                    val ratio = if (total > 0L) (count.toFloat() / total).coerceIn(0f, 1f) else 0f
                    VoteOptionRow(
                        height = 30.dp,
                        label = option.label,
                        selected = selected == option.value,
                        showRatio = showVoteRatio,
                        ratio = ratio,
                        enabled = !busy && selected == null && command.interactionId > 0,
                        onClick = { onSubmit(option.value) },
                    )
                }
                if (command.participants != null) {
                    Text(
                        "${command.participants} 人参与",
                        color = contentColor.copy(alpha = 0.7f),
                        fontSize = 11.sp,
                    )
                }
            }
        }
        DanmakuCommandKind.Grade -> {
            // 评分不再显示 1/2/3/4/5 的文字胶囊，改成星星：点第几颗就前几颗变黄。
            GradeStarRow(
                options = command.options,
                selected = selected,
                enabled = !busy && selected == null && command.interactionId > 0,
                onClick = onSubmit,
            )
            val summary = listOfNotNull(
                command.average?.let { "平均 ${String.format(java.util.Locale.ROOT, "%.1f", it)} 分" },
                command.participants?.let { "${it} 人参与" },
            ).joinToString(" · ")
            if (summary.isNotEmpty()) {
                Text(summary, color = contentColor.copy(alpha = 0.7f), fontSize = 11.sp)
            }
        }
    }
}
