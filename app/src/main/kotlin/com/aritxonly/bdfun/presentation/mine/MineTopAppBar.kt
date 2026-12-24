package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.TeakIcons
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import com.aritxonly.teakui.LocalTeakThemeMode
import com.aritxonly.teakui.ThemeMode
import com.aritxonly.teakui.chrome.teakGlassGlyphColor
import com.aritxonly.teakui.chrome.teakOriginChromeFeedback
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.aritxonly.teakui.TeakActionTopBar
import com.aritxonly.teakui.material.LocalTeakBackdrop
import com.aritxonly.teakui.material.LocalTeakMaterialSpec
import com.aritxonly.teakui.material.TeakGlassIconButton
import com.aritxonly.teakui.material.TeakGlassRecipes
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun MineTopAppBar(showSettings: Boolean, onSettings: () -> Unit) {
    val glyphColor = if (LocalTeakThemeMode.current == ThemeMode.Origin) teakGlassGlyphColor() else MiuixTheme.colorScheme.primary
    val material = LocalTeakMaterialSpec.current
    val recipe = remember(material) { TeakGlassRecipes.floatingNavigation(material.fineTuning) }
    val haptics = rememberTeakHaptics()
    TeakActionTopBar {
        // 只由采样层外的 MainMineChrome 调用，避免玻璃回读包含自身的主壳背景。
        if (showSettings) {
            if (com.aritxonly.teakui.theme.TeakUiStyle.isClassic) {
                // 经典样式：顶栏只保留图标，不加圆底。
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier.size(TeakChromeDefaults.currentTopBarButtonSize)
                        .teakOriginChromeFeedback()
                        .clickable(interactionSource = null, indication = null) {
                            haptics.tap(); onSettings()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(TeakIcons.Settings, "设置", tint = glyphColor,
                        modifier = Modifier.size(TeakChromeDefaults.currentTopBarIconSize))
                }
            } else {
                TeakGlassIconButton(topBarTool = true, onClick = { haptics.tap(); onSettings() }, size = TeakChromeDefaults.currentTopBarButtonSize, recipe = recipe,
                    backdrop = LocalTeakBackdrop.current, materialAlpha = 1f, materialAlphaProvider = null) {
                    Icon(TeakIcons.Settings, "设置", tint = MiuixTheme.colorScheme.onSurfaceContainer,
                        modifier = Modifier.size(TeakChromeDefaults.currentTopBarIconSize))
                }
            }
        }
    }
}
