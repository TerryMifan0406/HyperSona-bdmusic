package com.aritxonly.bdfun.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.aritxonly.bdfun.core.model.video.VideoItem
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun VideoCoverFrame(
    video: VideoItem,
    imageSize: Int,
    blurred: Boolean,
    undoMessage: String?,
    /** 封面上的内嵌画面（自动播放）；画在封面之上、压暗与信息层之下。 */
    media: (@Composable BoxScope.() -> Unit)? = null,
    metrics: @Composable BoxScope.() -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val blurProgress by animateFloatAsState(
        targetValue = if (blurred) 1f else 0f,
        animationSpec = tween(280, easing = FastOutSlowInEasing),
        label = "video_cover_blur",
    )
    // 撤销成功后 undoMessage 会立刻变 null；保留上一份文案，让提示跟着模糊一起淡出。
    var lastNotice by remember { mutableStateOf<String?>(null) }
    if (undoMessage != null && undoMessage != lastNotice) SideEffect { lastNotice = undoMessage }
    val blurVisible by remember { derivedStateOf { blurProgress > 0.01f } }
    val fading by remember { derivedStateOf { blurProgress > 0f } }
    val metricsVisible by remember { derivedStateOf { blurProgress < 0.99f } }
    val notice = undoMessage ?: lastNotice
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .background(colors.surfaceContainerHigh),
    ) {
        AsyncImage(
            model = rememberImageRequest(video.cover, crossfade = false, size = imageSize),
            contentDescription = video.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                // 模糊半径跟着状态渐变，不再点击后一帧直接变糊。
                .then(
                    if (blurVisible) Modifier.graphicsLayer {
                        clip = true
                        val radius = 48.dp.toPx() * blurProgress
                        renderEffect = if (radius > 0f) BlurEffect(radius, radius, TileMode.Clamp) else null
                    } else Modifier,
                ),
        )

        // 自动播放画面盖住静态封面，但不遮挡下面的压暗/播放量/静音控件。
        media?.invoke(this)

        if (notice != null && blurVisible) {
            Box(Modifier.matchParentSize().graphicsLayer { alpha = blurProgress }) {
                BlurredCoverNotice(notice)
            }
        }

        // 播放量/时长/充电/已看进度/勾选随模糊一起淡出，撤销时再淡回来。
        if (!blurred || metricsVisible) {
            val overlay = if (fading) Modifier.graphicsLayer { alpha = 1f - blurProgress } else Modifier
            Box(Modifier.matchParentSize().then(overlay), content = metrics)
        }
    }
}
