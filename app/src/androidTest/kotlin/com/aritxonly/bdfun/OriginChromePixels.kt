package com.aritxonly.bdfun

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import androidx.compose.ui.graphics.toArgb
import com.aritxonly.bdfun.design.BdFunPalette
import kotlin.math.abs

internal fun android.app.Instrumentation.checkNeutralToolbar(bitmap: Bitmap, glyph: Rect) {
    // 收藏页的顶栏底下是纯色。取搜索图标及其周围玻璃，可以同时发现图标和底板误用品牌色。
    val radius = (14 * targetContext.resources.displayMetrics.density).toInt()
    for (y in glyph.centerY() - radius until glyph.centerY() + radius) {
        for (x in glyph.centerX() - radius until glyph.centerX() + radius) {
            val pixel = bitmap.getColor(x, y)
            val chroma = maxOf(pixel.red(), pixel.green(), pixel.blue()) -
                minOf(pixel.red(), pixel.green(), pixel.blue())
            check(chroma < .035f) { "收藏页顶栏工具出现主题染色" }
        }
    }
}

internal fun checkTabAccent(bitmap: Bitmap, bounds: Rect, rgb: Int) {
    val expected = android.graphics.Color.valueOf(rgb or android.graphics.Color.BLACK)
    // AndroidLiquidGlass 静止透镜在采样图标上叠 10% 黑色，检测合成后的强调色。
    var matched = 0
    for (y in bounds.top until bounds.bottom) for (x in bounds.left until bounds.right) {
        val pixel = bitmap.getColor(x, y)
        if (kotlin.math.abs(pixel.red() - expected.red() * .9f) < .05f &&
            kotlin.math.abs(pixel.green() - expected.green() * .9f) < .05f &&
            kotlin.math.abs(pixel.blue() - expected.blue() * .9f) < .05f) matched++
    }
    check(matched >= 8) { "Tab 选中项未绘制当前主题色" }
}


internal fun toolbarLuminance(image: Bitmap, center: Rect): IntArray = IntArray(81) { index ->
    val x = (center.centerX() + (index % 9 - 4) * 4).coerceIn(0, image.width - 1)
    val y = (center.centerY() + (index / 9 - 4) * 4).coerceIn(0, image.height - 1)
    val pixel = image.getPixel(x, y)
    android.graphics.Color.red(pixel) + android.graphics.Color.green(pixel) + android.graphics.Color.blue(pixel)
}

internal fun checkPrimarySegment(image: Bitmap, label: Rect) {
    val area = Rect(label).apply { inset(-15, -18); intersect(0, 0, image.width, image.height) }
    val primary = BdFunPalette.AcPink.toArgb()
    // 系统截图会对亮度做微调。允许各通道几级偏差，仍能区分实心色和半透明玻璃。
    val tolerance = 8
    val matching = (area.top until area.bottom).sumOf { y ->
        (area.left until area.right).count { x ->
            val pixel = image.getPixel(x, y)
            abs(Color.red(pixel) - Color.red(primary)) <= tolerance &&
                abs(Color.green(pixel) - Color.green(primary)) <= tolerance &&
                abs(Color.blue(pixel) - Color.blue(primary)) <= tolerance
        }
    }
    check(matching >= 60) { "Origin 顶栏 Segment 选中底没有使用不透明的主题色" }
}

internal fun toolbarGlyphCenterX(image: Bitmap, bounds: Rect): Float {
    // 深色主题下，取以按钮为中心的区域中接近白色的搜索图标。
    var sum = 0L
    var samples = 0
    for (y in (bounds.centerY() - 30).coerceAtLeast(0) until (bounds.centerY() + 30).coerceAtMost(image.height)) {
        for (x in (bounds.centerX() - 58).coerceAtLeast(0) until (bounds.centerX() + 35).coerceAtMost(image.width)) {
            val value = image.getPixel(x, y)
            if (minOf(android.graphics.Color.red(value), android.graphics.Color.green(value), android.graphics.Color.blue(value)) > 210) {
                sum += x
                samples++
            }
        }
    }
    check(samples > 8) { "找不到用于测量回弹的顶栏图标" }
    return sum / samples.toFloat()
}
