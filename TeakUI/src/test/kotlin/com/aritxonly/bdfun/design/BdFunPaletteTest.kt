package com.aritxonly.bdfun.design

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

class BdFunPaletteTest {
    @Test fun palettePreservesBrandAndSurfaceColors() {
        assertEquals(Color(0xFFFB7299), BdFunPalette.brand(0))
        assertEquals(Color(0xFFE45C82), BdFunPalette.brandDeep(0))
        assertEquals(Color(0xFF3482FF), BdFunPalette.brand(1))
        assertEquals(Color(0xFF1D63D8), BdFunPalette.brandDeep(1))
        assertEquals(BdFunPalette.brand(0), BdFunPalette.brand(9))
        val light = hyperLightColors(BdFunPalette.brand(1))
        val dark = hyperDarkColors(BdFunPalette.brand(1), BdFunPalette.brandDeep(1))
        assertEquals(Color(0xFFF3F3F3), light.background)
        assertEquals(Color.White, light.surfaceContainer)
        assertEquals(Color.Black, dark.background)
        assertEquals(Color(0xFF1D63D8), dark.primaryVariant)
        assertEquals(Color(0xFF242424), dark.surfaceContainer)
        assertEquals(light.surfaceContainer, appMaterialColors(false, BdFunPalette.brand(1), BdFunPalette.brandDeep(1)).surfaceContainer)
    }
}
