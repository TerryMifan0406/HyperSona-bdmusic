package com.aritxonly.bdfun.ui

import coil.map.Mapper
import coil.request.Options
import coil.size.Dimension
import com.aritxonly.bdfun.core.common.biliImageThumbUrl
import kotlin.math.ceil

internal data class FeedGridThumbnail(val url: String, val aspectRatio: Double?) {
    fun urlFor(cellPx: Int?): String {
        val ratio = aspectRatio
        if (cellPx == null || cellPx <= 0 || ratio == null || !ratio.isFinite() || ratio <= 0.0) {
            return biliImageThumbUrl(url, 720)
        }
        // 横图中心裁成方格时，高度也要够用。向上取档让相近宽度共用缓存。
        val required = (cellPx * maxOf(1.0, ratio)).coerceAtMost(720.0)
        val width = ceil(required / 120).toInt() * 120
        return biliImageThumbUrl(url, width)
    }
}

/** 使用 Coil 已测量的格子大小，避免为选图再布局或先请求一遍默认尺寸。 */
internal object FeedGridThumbnailMapper : Mapper<FeedGridThumbnail, String> {
    override fun map(data: FeedGridThumbnail, options: Options): String =
        data.urlFor((options.size.width as? Dimension.Pixels)?.px)
}
