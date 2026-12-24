package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.theme.LocalTeakContentColors
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.model.video.VideoDetail
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import com.aritxonly.teakui.navigation.TeakFloatingTabBarDefaults
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop

private val VideoTabShadeHeight = VideoTabRowHeight *
    (1f + TeakChromeDefaults.BottomShadeTail / TeakFloatingTabBarDefaults.Height)

@Composable
fun VideoPageBody(
    layout: VideoActivityLayout, ui: VideoActivityPageStateHolder, playerBottomPx: () -> Float,
    detail: @Composable () -> Unit, comments: @Composable (VideoDetail, () -> Unit) -> Unit,
    /** Tab 玻璃专用：只录播放器以下的渐变与内容，不含视频层。 */
    contentBackdrop: LayerBackdrop? = null,
) {
    Box(modifier = Modifier.fillMaxSize().background(LocalTeakContentColors.current.background)) {
        detail()
        // 渐变和评论区一起录进这份底片：Tab 玻璃采样到的仍是同一张画面，
        // 只是播放器纹理不再参与录制/合成。
        val contentLayer = if (contentBackdrop != null) {
            Modifier.fillMaxSize().layerBackdrop(contentBackdrop)
        } else {
            Modifier.fillMaxSize()
        }
        Box(modifier = contentLayer) {
            if (layout.overlayAlpha > 0f) {
                if (layout.splitPanes) VideoCommentTopFade(layout)
                VideoPageTopFade(layout, playerBottomPx)
            }
            var current by ui.comments
            val c = if (layout.pictureInPicture) null else current
            if (c != null) {
                Box(modifier = Modifier.fillMaxSize().background(LocalTeakContentColors.current.background)) {
                    comments(c) { current = null }
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.VideoCommentTopFade(layout: VideoActivityLayout) {
    val pipMode = layout.pictureInPicture
    val pageOverlayAlpha = layout.overlayAlpha
    val paneLayout = layout.paneLayout
    val fadeColor = LocalTeakContentColors.current.background
    // 横屏分栏：评论区顶部也要有一层和底部对称的渐变，内容滚到 tab 下面时被盖住。
    Box(
        modifier = Modifier
            .align(Alignment.TopEnd)
            .width(paneLayout.detailsWidthDp.dp)
            .height(layout.statusBarTop + VideoTabShadeHeight)
            .graphicsLayer { alpha = if (pipMode) 0f else pageOverlayAlpha }
            .background(
                Brush.verticalGradient(
                    0f to fadeColor,
                    1f to fadeColor.copy(alpha = 0f),
                ),
            ),
    )
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.VideoPageTopFade(layout: VideoActivityLayout, playerBottomPx: () -> Float) {
    val pipMode = layout.pictureInPicture
    val pageOverlayAlpha = layout.overlayAlpha
    val paneLayout = layout.paneLayout
    val splitPanes = layout.splitPanes
    // 视频底边的白色渐变放进页面录制层，Tab 玻璃采样时会把它和下方内容
    // 当成同一张底片一起模糊，避免 Tab 内外一亮一白。
    if (!splitPanes) VideoTabFade(
        Modifier.align(Alignment.TopStart).graphicsLayer {
            alpha = if (pipMode) 0f else pageOverlayAlpha
            translationY = playerBottomPx()
        },
    )
}

@Composable
fun VideoTabFade(modifier: Modifier = Modifier, extraHeight: androidx.compose.ui.unit.Dp = 0.dp) {
    val fadeColor = LocalTeakContentColors.current.background
    Box(
        modifier = modifier.fillMaxWidth().height(VideoTabShadeHeight + extraHeight)
            .background(
                Brush.verticalGradient(
                    0f to fadeColor,
                    1f to fadeColor.copy(alpha = 0f),
                ),
            ),
    )
}
