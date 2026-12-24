package com.aritxonly.bdfun.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import top.yukonga.miuix.kmp.theme.MiuixTheme

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun CommentPictures(urls: List<String>, onOpen: (Int, Rect, Float, List<Rect?>) -> Unit) {
    val colors = MiuixTheme.colorScheme
    val density = LocalDensity.current
    val radiusPx = with(density) { CommentPictureRadius.toPx() }
    // 缩略图在窗口里的矩形要交给查看器做共享元素入场，所以这里逐张记录。
    val coordinates = remember(urls) { arrayOfNulls<LayoutCoordinates>(urls.size) }
    // 3 张以上不再只显示前 3 张 + “+N”，而是全部铺出来并在窄屏自动换行。
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        urls.forEachIndexed { index, url ->
            var ratio by remember(url) { mutableFloatStateOf(0f) }
            val pictureSize = if (urls.size == 1) Modifier.fillMaxWidth(commentSingleImageWidthFraction(ratio)).aspectRatio(feedSingleImageAspect(ratio.toDouble()))
                else Modifier.size(96.dp)
            AsyncImage(
                // 单图按宽高比限制显示宽度，多图保留 96dp 方格。
                model = rememberImageRequest(
                    com.aritxonly.bdfun.core.common.biliImageThumbUrl(url, if (urls.size == 1) 720 else 240),
                ),
                contentDescription = "查看评论图片 ${index + 1}/${urls.size}",
                contentScale = ContentScale.Crop,
                onSuccess = {
                    val drawable = it.result.drawable
                    PhotoThumbCache.put(url, drawable.toPhotoBitmapOrNull())
                    if (drawable.intrinsicWidth > 0 && drawable.intrinsicHeight > 0)
                        ratio = drawable.intrinsicWidth.toFloat() / drawable.intrinsicHeight
                },
                modifier = Modifier
                    .then(pictureSize)
                    .clip(RoundedCornerShape(CommentPictureRadius))
                    .background(colors.surfaceContainerHigh)
                    .onPlaced { coordinates[index] = it }
                    .clickable(interactionSource = null, indication = null) {
                        val origins = coordinates.map { it?.takeIf { node -> node.isAttached }?.boundsInRoot() }
                        onOpen(index, origins[index] ?: Rect.Zero, radiusPx, origins)
                    },
            )
        }
    }
}

private val CommentPictureRadius = 8.dp

internal fun commentSingleImageWidthFraction(ratio: Float): Float = when {
    ratio <= 0f -> 1f
    ratio < 0.9f -> 0.6f
    ratio <= 1.1f -> 0.8f
    else -> 1f
}
