package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.kyant.shapes.Capsule

@Composable
fun BoxScope.PlayerStatusOverlays(
    ui: VideoPlayerUiStateHolder,
    fullscreen: Boolean,
    playIcon: Int,
    buffering: @Composable (Modifier) -> Unit,
) {
    val showBuffering by ui.showBuffering
    // 超过 1.5s 仍缓冲才显示小电视；首帧前的封面由页面组装层显示。

    // 播放中加载：粉色矢量小电视 + 三点省略号 + 正在缓冲...
    if (showBuffering) {
        buffering(Modifier.align(Alignment.Center))
    }

    PlayerBoostOverlay(ui, fullscreen, playIcon)
    PlayerGestureTips(ui)
}

@Composable
private fun BoxScope.PlayerBoostOverlay(ui: VideoPlayerUiStateHolder, fullscreen: Boolean, playIcon: Int) {
    val boosting by ui.boosting
    val boostSpeed by ui.boostSpeed
    if (boosting) {
        val safeTop = if (fullscreen) maxOf(
            WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
            WindowInsets.displayCutout.asPaddingValues().calculateTopPadding(),
        ) else 0.dp
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = safeTop + 12.dp)
                .clip(Capsule())
                .background(Color.Black.copy(alpha = 0.50f))
                .padding(horizontal = 14.dp, vertical = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BoostTriangles(playIcon)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "${trimSpeed(boostSpeed)}×播放中",
                    color = Color.White,
                    fontSize = 12.sp,
                )
            }
        }
    }

}

@Composable
private fun BoxScope.PlayerGestureTips(ui: VideoPlayerUiStateHolder) {
    val brightnessTip by ui.brightnessTip
    val volumeTip by ui.volumeTip
    brightnessTip?.let { value ->
        GestureIconTip(
            brightness = true,
            value = value,
            modifier = Modifier.align(Alignment.Center),
        )
    }
    volumeTip?.let { value ->
        GestureIconTip(
            brightness = false,
            value = value,
            modifier = Modifier.align(Alignment.Center),
        )
    }
}

@Composable
internal fun PlayerSeekFeedback(
    ui: VideoPlayerUiStateHolder,
    fullscreen: Boolean,
    durationMs: Long,
    thumbnail: @Composable (Long, Modifier) -> Boolean,
) {
    val gesturePosition by ui.seekPreviewMs
    val barPosition by ui.fsBarPreviewMs
    val scrubbing by ui.fsScrubbing
    val previewMs = if (gesturePosition >= 0L) gesturePosition else if (scrubbing) barPosition else -1L
    if (previewMs < 0L || durationMs <= 0L) return

    BoxWithConstraints(Modifier.fillMaxSize().zIndex(12f), contentAlignment = Alignment.Center) {
        val widthFraction = if (fullscreen) 0.23f else 0.35f
        val width = minOf(maxWidth * widthFraction, maxHeight * 0.68f, 236.dp)
        val height = width * (9f / 16f)
        val loaded = thumbnail(previewMs, Modifier.offset(y = (-8).dp).size(width, height))
        val label = "${formatPlayTime(previewMs)} / ${formatPlayTime(durationMs)}"
        if (loaded) {
            Text(
                text = label,
                modifier = Modifier.offset(y = height / 2 + 10.dp),
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                style = androidx.compose.ui.text.TextStyle(
                    shadow = Shadow(Color.Black.copy(alpha = 0.8f), Offset(0f, 2f), 4f),
                ),
            )
        } else {
            GestureTip(label = label, modifier = Modifier.padding(horizontal = 24.dp))
        }
    }
}
