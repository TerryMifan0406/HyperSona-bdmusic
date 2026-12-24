package com.aritxonly.bdfun

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import kotlin.math.abs
import kotlin.math.roundToInt

/** 两个采样点都在列表的侧边距内，不受搜索框背后显示哪一行设置的影响。 */
internal fun checkSettingsSearchShadow(image: Bitmap, bounds: Rect, density: Float) {
    val nearX = bounds.left - (2 * density).roundToInt()
    val farX = bounds.left - (14 * density).roundToInt()
    check(farX >= 0 && nearX < bounds.left) { "搜索框缺少可采样的侧边距：$bounds" }
    val center = bounds.centerY()
    val sampleBand = center - bounds.height() / 12..center + bounds.height() / 12
    fun averageAt(x: Int) = sampleBand.map { brightness(image, x, it) }.average()
    val falloff = averageAt(farX) - averageAt(nearX)
    check(falloff >= 1.0) { "搜索框外侧缺少由近至远的投影：亮度差 $falloff" }

    // 胶囊角处仍在形状外。矩形裁剪会让亮度跨外接矩形的一条边突然跳变。
    val cornerY = bounds.bottom - bounds.height() / 5
    val cornerJump = abs(brightness(image, bounds.left - 1, cornerY) -
        brightness(image, bounds.left + 1, cornerY))
    check(cornerJump <= 4) { "搜索框的投影在矩形边界被截断：亮度差 $cornerJump" }
}

internal fun checkSettingsDivider(image: Bitmap, upper: Rect, lower: Rect, density: Float) {
    val seam = (upper.bottom + lower.top) / 2
    val radius = (3 * density).roundToInt().coerceAtLeast(2)
    fun contrastAt(x: Int): Int {
        val fill = brightness(image, x, seam - radius * 2)
        return (seam - radius..seam + radius).maxOf { abs(fill - brightness(image, x, it)) }
    }
    // 原生分隔线从标题起点延伸，图标前方留白不能画上同一条线。
    val line = contrastAt(upper.left + upper.width() * 2 / 3)
    val margin = contrastAt(upper.left + (8 * density).roundToInt())
    check(line >= 4 && margin <= 2) { "设置行之间缺少缩进分隔线：正文 $line，缩进区 $margin" }
}

private fun brightness(image: Bitmap, x: Int, y: Int): Int {
    val pixel = image.getPixel(x, y)
    return (Color.red(pixel) + Color.green(pixel) + Color.blue(pixel)) / 3
}
