package com.aritxonly.bdfun

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs

// 只采正文：排除系统时钟、顶栏和手势条，允许光栅化有少量误差。
internal fun sampleSettingsBody(image: Bitmap, offsetY: Int = 0): IntArray = IntArray(64 * 96) { index ->
    val x = image.width * (8 + index % 64) / 80
    val y = image.height * (20 + index / 64) / 120
    image.getPixel(x, y + offsetY)
}

internal fun settingsBodyDifference(before: IntArray, after: IntArray): Float =
    before.indices.count { i ->
        val a = before[i]
        val b = after[i]
        abs(Color.red(a) - Color.red(b)) + abs(Color.green(a) - Color.green(b)) +
            abs(Color.blue(a) - Color.blue(b)) > 24
    }.toFloat() / before.size
