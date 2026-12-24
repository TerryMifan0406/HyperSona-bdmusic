package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import com.aritxonly.teakui.chrome.teakPageCapture
import com.aritxonly.teakui.TeakOverlayTopBarMaterial
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

@Composable
internal fun LiveRoomRender.PortraitLiveLayout() {
    val density = LocalDensity.current
    val imeBottom = with(density) { WindowInsets.ime.getBottom(density).toDp() }
    val navBottom = with(density) { WindowInsets.navigationBars.getBottom(density).toDp() }
    val bottomInset = if (imeBottom > navBottom) imeBottom else navBottom
    // 互动区要给悬浮输入条让出高度：44dp 输入框 + 上下 8dp 内边距 + 底部系统留白
    val inputAreaHeight = 44.dp + 16.dp + bottomInset + liveInputBottomRaise()

    Box(Modifier.fillMaxSize()) {
        // 背景：直播间封面放大模糊，避免播放器下方纯黑一块
        // 只录封面，系统视频输出与弹幕始终独立合成。
        BackdropGlow(room, Modifier.fillMaxSize().teakPageCapture().background(Color.Black))

        Column(Modifier.fillMaxSize()) {
            // ---- 顶栏单独占一条（避开状态栏/前摄），播放器从它下面开始 ----
            // BiliPai 的 LiveRoomLayout 就是 header 放在 0,0，播放器 y = header 高度。
            PortraitLiveHeader()

            // ---- 播放器区（16:9）----
            PortraitLivePlayer()

            // ---- 互动区：只放弹幕，底部给悬浮输入条让位 ----
            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(bottom = inputAreaHeight),
            ) {
                LiveChatList(
                    messages = messages,
                    enabled = danmakuEnabled,
                    modifier = Modifier.fillMaxSize(),
                )
                // 播放器下沿到互动区的过渡：参考视频页的渐变遮罩，直播只用深色
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(72.dp)
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.86f),
                                0.55f to Color.Black.copy(alpha = 0.38f),
                                1f to Color.Transparent,
                            ),
                        ),
                )
            }
        }

        LiveInputBar(
            onSend = onSend,
            onLike = onLike,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
        )
    }
}

/* ------------------------------------------------------------------ */
/* 横屏：播放器铺满，弹幕浮在左下                                       */
/* ------------------------------------------------------------------ */


@Composable
internal fun LiveRoomRender.PortraitLivePlayer() {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(Color.Black),
            ) {
                if (player != null) {
                    LivePlayerSurface(player, Modifier.fillMaxSize())
                } else {
                    LiveVideoPlaceholder(room, statusText, Modifier.fillMaxSize())
                }
                LiveDanmakuOverlay(
                    messages = messages,
                    playing = isPlaying,
                    enabled = danmakuEnabled,
                    fullscreen = false,
                    roomEmotes = roomEmotes,
                    modifier = Modifier.fillMaxSize(),
                )
                LivePlayerChrome(
                    content = LiveChromeContent(false, isPlaying, danmakuEnabled, qualities.firstOrNull { it.first == currentQuality }?.second ?: "清晰度", room.title, settingsOpen),
                    actions = LiveChromeActions(onTogglePlay, onReload, onToggleDanmaku, onOpenSettings, onOpenDanmakuSettings, onToggleFullscreen, onBack),
                )
            }

}

@Composable
private fun LiveRoomRender.PortraitLiveHeader() {
    Box(
        // 顶栏也铺页面背景（BackdropGlow），只叠一层自上而下的深色渐变保证文字可读。
        // 原来这里是纯黑色块，和下半部分有背景的画面之间会切出一条硬接缝。
        Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.55f),
                    1f to Color.Transparent,
                ),
            ),
    ) {
        TeakOverlayTopBarMaterial(baseColor = Color.Black, dark = true) {
            LiveTopBar(
                room = room,
                following = following,
                menuState = menuState,
                onBack = onBack,
                onFollow = onFollow,
            )
        }
    }

}
