package com.aritxonly.bdfun.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.BrandPink
import com.aritxonly.teakui.LocalTeakThemeMode
import com.aritxonly.teakui.ThemeMode
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import com.aritxonly.teakui.chrome.teakGlassGlyphColor
import com.aritxonly.teakui.chrome.teakOriginChromeFeedback
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.material.TeakGlassIconButton
import com.aritxonly.teakui.navigation.TeakMorphMenuAnchor

@Composable
internal fun HomeTopBarRight(content: HomeTopBarContent, search: HomeTopBarSearch,
    actions: HomeTopBarActions, material: HomeTopBarMaterial) {
    val glyphColor = if (LocalTeakThemeMode.current == ThemeMode.Origin) teakGlassGlyphColor() else BrandPink
    if (search.active) return
    val platformLogo = content.platformLogoRes
    val recipe = material.recipe
    val backdrop = material.backdrop
    val classic = com.aritxonly.teakui.theme.TeakUiStyle.isClassic
    val buttonSize = 38.dp

    val drawButton: @Composable ((() -> Unit)) -> Unit = { click ->
        if (classic) {
            Box(
                modifier = Modifier
                    .size(buttonSize)
                    .teakOriginChromeFeedback()
                    .clickable(interactionSource = null, indication = null, onClick = click),
                contentAlignment = Alignment.Center,
            ) { PlatformLogoGlyph(platformLogo, glyphColor) }
        } else {
            TeakGlassIconButton(
                topBarTool = true,
                flatBackgroundAlpha = com.aritxonly.teakui.material.TeakGlassDefaults.flatBackgroundAlpha(),
                onClick = click,
                size = buttonSize,
                recipe = recipe,
                backdrop = backdrop,
            ) { PlatformLogoGlyph(platformLogo, glyphColor) }
        }
    }

    val menu = actions.platformMenu
    if (menu == null) drawButton(actions.onSwitchPlatform)
    else TeakMorphMenuAnchor(state = menu, onClick = actions.onSwitchPlatform) { onClick -> drawButton(onClick) }
}

@Composable
private fun PlatformLogoGlyph(platformLogo: Int?, glyphColor: Color) {
    if (platformLogo != null) {
        Image(
            painter = painterResource(platformLogo),
            contentDescription = "当前平台",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(38.dp)
                .graphicsLayer {
                    scaleX = 1.12f
                    scaleY = 1.12f
                    translationY = 1.5.dp.toPx()
                },
        )
    } else {
        Icon(teakIcons.Refresh, contentDescription = "切换平台", tint = glyphColor,
            modifier = Modifier.size(TeakChromeDefaults.currentTopBarIconSize))
    }
}
