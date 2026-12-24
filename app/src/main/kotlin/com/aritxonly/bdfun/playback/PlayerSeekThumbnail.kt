package com.aritxonly.bdfun.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.infra.bili.loadVideoShot
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color

@Composable
internal fun PlayerSeekThumbnail(bvid: String, cid: Long, positionMs: Long, modifier: Modifier): Boolean {
    val shot by produceState<com.aritxonly.bdfun.infra.bili.VideoShot?>(null, bvid, cid) {
        value = null
        if (bvid.isNotBlank() && cid > 0) value = loadVideoShot(bvid, cid)
    }
    val data = shot ?: return false
    val index = data.times.binarySearch((positionMs / 1000L).toInt())
    val frame = if (index >= 0) index else (-index - 2).coerceAtLeast(0)
    val perImage = data.columns * data.rows
    val url = data.images.getOrNull(frame / perImage) ?: return false
    val context = LocalContext.current
    val bitmap by produceState<Pair<String, android.graphics.Bitmap>?>(null, url) {
        val request = ImageRequest.Builder(context).data(url).size(Size.ORIGINAL)
            .allowHardware(false).setHeader("Referer", "https://www.bilibili.com/").build()
        val result = context.imageLoader.execute(request) as? SuccessResult
        value = (result?.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap?.let { url to it }
    }
    val image = bitmap?.takeIf { it.first == url }?.second ?: return false
    val local = frame % perImage
    val x = (local % data.columns) * data.width
    val y = (local / data.columns) * data.height
    if (x < 0 || y < 0 || x + data.width > image.width || y + data.height > image.height) return false
    val shape = ContinuousCornerShape(12.dp)
    Canvas(modifier.clip(shape).border(1.dp, Color.White, shape)) {
        drawImage(image.asImageBitmap(),
            srcOffset = IntOffset(x, y),
            srcSize = IntSize(data.width, data.height),
            dstSize = IntSize(size.width.toInt(), size.height.toInt()))
    }
    return true
}
