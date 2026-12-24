package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun FeedImageGrid(
    images: List<String>,
    imageAspectRatios: Map<String, Double?>,
    /** origins 与 images 同序：查看器靠它把每一页分别收拢回自己的缩略图。 */
    onOpen: (String, Rect, Float, List<Rect?>) -> Unit,
) {
    if (images.isEmpty()) return
    val colors = MiuixTheme.colorScheme
    val density = androidx.compose.ui.platform.LocalDensity.current
    val singleRadiusPx = with(density) { 12.dp.toPx() }
    val gridRadiusPx = with(density) { 10.dp.toPx() }
    // 点击时从坐标对象取实时边界，无需监听所有祖先的位置变化。
    val coords = remember(images) { mutableMapOf<String, androidx.compose.ui.layout.LayoutCoordinates>() }
    if (images.size == 1) {
        val url = images.first()
        val originalRatio = imageAspectRatios[url]
        var measuredRatio by remember(url) { mutableFloatStateOf(0f) }
        val aspect = feedSingleImageAspect(originalRatio ?: measuredRatio.toDouble())
        AsyncImage(
            // 列表里只要一张裁好的缩略图；交给查看器的是原始 url（不裁切）。
            model = rememberImageRequest(biliImageGridUrl(url)),
            contentDescription = "查看图片 1/1",
            contentScale = ContentScale.Crop,
            onSuccess = { result ->
                val drawable = result.result.drawable
                PhotoThumbCache.put(url, drawable.toPhotoBitmapOrNull())
                if (originalRatio == null && drawable.intrinsicHeight > 0) {
                    measuredRatio = drawable.intrinsicWidth.toFloat() / drawable.intrinsicHeight
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspect)
                .clip(ContinuousCornerShape(12.dp))
                .background(colors.surfaceContainerHigh)
                .onPlaced { coords[url] = it }
                .clickable(interactionSource = null, indication = null) {
                    onOpen(
                        url,
                        coords[url]?.takeIf { it.isAttached }?.boundsInRoot() ?: Rect.Zero,
                        singleRadiusPx,
                        images.map { coords[it]?.takeIf { coordinates -> coordinates.isAttached }?.boundsInRoot() },
                    )
                },
        )
        return
    }
    val rows = remember(images) { images.take(9).chunked(3) }
    rows.forEachIndexed { rowIndex, row ->
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            row.forEachIndexed { columnIndex, url ->
                val ratio = imageAspectRatios[url]
                val thumbnail = remember(url, ratio) { FeedGridThumbnail(url, ratio) }
                AsyncImage(
                    model = rememberImageRequest(thumbnail),
                    contentDescription = "查看图片 ${rowIndex * 3 + columnIndex + 1}/${images.size}",
                    contentScale = ContentScale.Crop,
                    onSuccess = { PhotoThumbCache.put(url, it.result.drawable.toPhotoBitmapOrNull()) },
                    modifier = Modifier
                        .weight(1f)
                        .aspectRatio(1f)
                        .clip(ContinuousCornerShape(10.dp))
                        .background(colors.surfaceContainerHigh)
                        .onPlaced { coords[url] = it }
                        .clickable(interactionSource = null, indication = null) {
                            onOpen(
                                url,
                                coords[url]?.takeIf { it.isAttached }?.boundsInRoot() ?: Rect.Zero,
                                gridRadiusPx,
                                images.map { coords[it]?.takeIf { coordinates -> coordinates.isAttached }?.boundsInRoot() },
                            )
                        },
                )
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}


/**
 * 缩略图请求：按显示宽度缩小的**未裁切**原图。
 *
 * 不能再用 `_1c`（服务端居中裁 16:9）：列表再裁一次、查看器按原图裁一次，
 * 两次结果只有 16:9 的图才一致，其他比例收放都会错位。
 * 现在两边都从同一张原图做中心裁切，共用元素动画才对得上。
 */
private fun biliImageGridUrl(url: String): String =
    com.aritxonly.bdfun.core.common.biliImageThumbUrl(url, 720)


internal fun feedSingleImageAspect(ratio: Double): Float {
    val maxRatio = 16f / 9f
    return if (ratio.isFinite() && ratio > 0) ratio.toFloat().coerceIn(1f / maxRatio, maxRatio) else maxRatio
}
