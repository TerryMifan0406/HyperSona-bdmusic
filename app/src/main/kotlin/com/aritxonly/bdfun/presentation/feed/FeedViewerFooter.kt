package com.aritxonly.bdfun.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.model.feed.FeedItem
import com.aritxonly.teakui.interaction.blockTouches

private const val FeedInfoDurationMs = 250

@Composable
internal fun FeedViewerFooter(
    item: FeedItem,
    liked: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    onLike: () -> Unit,
    onComment: () -> Unit,
    onRepost: () -> Unit,
    animationsEnabled: Boolean,
) {
    val transition = updateTransition(expanded, label = "feed-photo-info")
    val progress = transition.animateFloat(
        transitionSpec = { if (animationsEnabled) tween(FeedInfoDurationMs) else snap() },
        label = "feed-photo-info-progress",
    ) { if (it) 1f else 0f }

    Column(
        modifier = Modifier.fillMaxWidth()
            .feedViewerScrim(progress)
            .padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 26.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                transition.AnimatedVisibility(
                    visible = { it },
                    enter = if (animationsEnabled) fadeIn(tween(FeedInfoDurationMs)) else EnterTransition.None,
                    exit = if (animationsEnabled) fadeOut(tween(FeedInfoDurationMs)) else ExitTransition.None,
                ) {
                    FeedViewerAuthor(item)
                }
            }
            FeedViewerInfoToggle(expanded, progress, onToggle)
        }
        transition.AnimatedVisibility(
            visible = { it },
            modifier = Modifier.blockTouches(!expanded),
            enter = if (animationsEnabled) expandVertically(tween(FeedInfoDurationMs), expandFrom = Alignment.Top)
                else EnterTransition.None,
            exit = if (animationsEnabled) shrinkVertically(tween(FeedInfoDurationMs), shrinkTowards = Alignment.Top)
                else ExitTransition.None,
        ) {
            Column(Modifier.fillMaxWidth()) {
                if (item.text.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = item.text,
                        color = Color.White,
                        fontSize = 14.sp,
                        lineHeight = 21.sp,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(12.dp))
                FeedActionsRow(item, liked, onLike, onComment, onRepost, tint = Color.White, iconSize = 20.dp)
            }
        }
    }
}

@Composable
private fun FeedViewerInfoToggle(expanded: Boolean, progress: State<Float>, onToggle: () -> Unit) {
    val description = if (expanded) "收起动态信息" else "展开动态信息"
    Box(
        Modifier.size(44.dp)
            .clip(CircleShape)
            .then(if (expanded) Modifier else Modifier.background(Color.Black.copy(alpha = 0.55f)))
            .semantics { contentDescription = description }
            .clickable(interactionSource = null, indication = null, onClick = onToggle),
        contentAlignment = Alignment.Center,
    ) {
        VideoDescriptionChevron(Color.White) { 1f - progress.value }
    }
}

private fun Modifier.feedViewerScrim(progress: State<Float>): Modifier = drawWithCache {
    val extension = 40.dp.toPx()
    val brush = Brush.verticalGradient(
        0f to Color.Transparent,
        0.35f to Color.Black.copy(alpha = 0.68f),
        1f to Color.Black.copy(alpha = 0.92f),
        startY = -extension,
        endY = size.height,
    )
    onDrawBehind {
        val alpha = progress.value
        if (alpha > 0f) {
            drawRect(brush, topLeft = Offset(0f, -extension), size = Size(size.width, size.height + extension), alpha = alpha)
        }
    }
}
