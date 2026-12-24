package com.aritxonly.bdfun.design

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import com.aritxonly.teakui.LocalTeakThemeMode
import com.aritxonly.teakui.ThemeMode
import com.aritxonly.teakui.material.LocalTeakMaterialSpec
import com.aritxonly.teakui.theme.TeakUiStyle

/** 每张卡按 RGBA8888 估算最多 2 MiB。超大卡不额外保留纹理。 */
const val DefaultMediaCardLayerPixels = 512f * 1024f

fun fitsMediaCardLayer(width: Float, height: Float, maxPixels: Float = DefaultMediaCardLayerPixels): Boolean =
    width > 0f && height > 0f && width * height <= maxPixels

// 共享无状态的 Modifier 描述，每个布局节点各自持有图层，图片和文字更新由 Compose 失效。
private fun mediaCardLayer(maxPixels: Float): Modifier = Modifier.graphicsLayer {
    compositingStrategy = if (fitsMediaCardLayer(size.width, size.height, maxPixels)) {
        CompositingStrategy.Offscreen
    } else CompositingStrategy.Auto
}

@Composable
fun Modifier.reuseMediaCardLayer(
    enabled: Boolean = true,
    maxPixels: Float = DefaultMediaCardLayerPixels,
): Modifier {
    if (!enabled || LocalTeakThemeMode.current != ThemeMode.Hyper || !TeakUiStyle.isHyperOs4 ||
        !LocalTeakMaterialSpec.current.textureBlurEnabled
    ) return this
    val compare = remember {
        Log.isLoggable("BdFunGlassRaw", Log.VERBOSE) ||
            Log.isLoggable("BdFunGlassBands", Log.VERBOSE) ||
            Log.isLoggable("BdFunGlassLegacy", Log.VERBOSE)
    }
    return if (compare) this else then(mediaCardLayer(maxPixels))
}
