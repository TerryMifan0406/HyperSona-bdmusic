package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.aritxonly.bdfun.design.DefaultMediaCardLayerPixels
import com.aritxonly.bdfun.design.reuseMediaCardLayer as designReuseMediaCardLayer

/** app 侧调用入口；实际门控与显存预算在宿主设计适配层维护。 */
@Composable
internal fun Modifier.reuseMediaCardLayer(
    enabled: Boolean = true,
    maxPixels: Float = DefaultMediaCardLayerPixels,
): Modifier = designReuseMediaCardLayer(enabled, maxPixels)

internal fun fitsMediaCardLayer(
    width: Float,
    height: Float,
    maxPixels: Float = DefaultMediaCardLayerPixels,
): Boolean = com.aritxonly.bdfun.design.fitsMediaCardLayer(width, height, maxPixels)
