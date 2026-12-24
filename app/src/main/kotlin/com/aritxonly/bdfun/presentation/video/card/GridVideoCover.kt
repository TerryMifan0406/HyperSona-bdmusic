package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.model.video.VideoItem
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 封面底部压暗，让白色播放量/时长在任何封面上都可读；常量复用，避免每张卡每次重组重建 Brush。 */
private val CoverScrim = Brush.verticalGradient(0f to Color.Transparent, 0.55f to Color(0x66000000), 1f to Color(0x99000000))

@Composable
internal fun GridVideoCover(
    video: VideoItem,
    progress: Float,
    selectionEnabled: Boolean,
    selected: Boolean,
    reserveMeta: Boolean,
    blurred: Boolean = false,
    undoMessage: String? = null,
) {
    VideoCoverFrame(video, imageSize = 720, blurred = blurred, undoMessage = undoMessage) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                // 比文字区高出一截，避免渐变只压在底部文字上显得生硬。
                .height(44.dp)
                .background(CoverScrim),
        )

        GridCoverMetrics(video, reserveMeta)

        VideoCoverBadges(video, topPadding = if (selectionEnabled) 32.dp else 6.dp)

        // 历史记录：封面底部一条已看进度
        if (progress > 0f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .height(2.dp)
                    .background(MiuixTheme.colorScheme.primary),
            )
        }

        GridCoverSelection(selectionEnabled, selected)
    }
}
