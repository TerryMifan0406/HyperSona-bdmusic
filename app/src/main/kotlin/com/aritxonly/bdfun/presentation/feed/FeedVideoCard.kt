package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.teakContainerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aritxonly.bdfun.core.model.video.VideoItem
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun FeedVideoCard(
    video: VideoItem,
    isCollection: Boolean,
    isCharge: Boolean = false,
    autoPlay: Boolean,
    muted: Boolean,
    onOpenVideo: (VideoItem) -> Unit,
    onToggleMute: () -> Unit,
) {
    var inlineController by remember(video.bvid) { mutableStateOf<com.aritxonly.bdfun.core.application.InlinePlaybackController?>(null) }
    val colors = MiuixTheme.colorScheme
    val metricsGradient = remember {
        Brush.verticalGradient(listOf(Color.Transparent, Color(0x66000000)))
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .reuseMediaCardLayer(enabled = !autoPlay)
            .clip(teakContainerShape(12.dp))
            .background(colors.surfaceContainerHigh)
            .clickable(interactionSource = null, indication = null) {
                val position = inlineController?.takePlayingPositionMs()
                onOpenVideo(if (position != null) video.copy(extras = video.extras.copy(startPositionMs = position, startPositionIsExplicit = true)) else video)
            },
    ) {
        AsyncImage(
            model = rememberImageRequest(video.cover),
            contentDescription = video.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (autoPlay) {
            InlineVideoPlayer(
                video = video,
                muted = muted,
                onController = { inlineController = it },
                modifier = Modifier.fillMaxSize(),
            )
        }
        FeedVideoBadges(isCollection = isCollection, isCharge = isCharge)
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(46.dp)
                .background(metricsGradient),
        )
        FeedVideoMetrics(video, muted, onToggleMute)
    }
    Text(
        text = video.title,
        color = colors.onBackground,
        fontSize = 14.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.Normal,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = 8.dp),
    )
}
