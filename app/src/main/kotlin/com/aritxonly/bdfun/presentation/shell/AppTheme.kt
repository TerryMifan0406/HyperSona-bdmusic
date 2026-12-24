package com.aritxonly.bdfun

import androidx.compose.ui.graphics.Color
import com.aritxonly.bdfun.design.BdFunPalette

internal fun appPageBackground(dark: Boolean): Color = BdFunPalette.pageBackground(dark)

/** 直接读取本容器的设置，Compose 观察同一个来源。 */
internal class AppThemePalette(private val currentStyle: () -> Int) {
    val brand: Color get() = BdFunPalette.brand(currentStyle())
    val brandDeep: Color get() = BdFunPalette.brandDeep(currentStyle())
}

internal val BrandPink: Color get() = AppGraph.themePalette?.brand ?: BdFunPalette.AcPink
internal val BrandPinkDeep: Color get() = AppGraph.themePalette?.brandDeep ?: BdFunPalette.AcPinkDeep

internal fun hyperLightColors() = com.aritxonly.bdfun.design.hyperLightColors(BrandPink)
internal fun hyperDarkColors() = com.aritxonly.bdfun.design.hyperDarkColors(BrandPink, BrandPinkDeep)
internal fun appMaterialColors(dark: Boolean) =
    com.aritxonly.bdfun.design.appMaterialColors(dark, BrandPink, BrandPinkDeep)
