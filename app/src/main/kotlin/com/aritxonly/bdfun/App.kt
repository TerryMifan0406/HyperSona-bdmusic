package com.aritxonly.bdfun

import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.feature.settings.presentation.designThemeMode
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import com.aritxonly.teakui.theme.TeakUiStyle
import com.aritxonly.teakui.material.LocalTeakBackdrop
import com.aritxonly.teakui.TeakUITheme
import com.aritxonly.bdfun.data.SettingsStore

internal val BdFunContainerRadius = 16.dp

@Composable
fun BdFunApp(settings: SettingsStore, overlay: @Composable () -> Unit = {}) {
    com.aritxonly.bdfun.ui.PageChromeScope {
        val theme = rememberMainShellTheme(settings)
        SideEffect { TeakUiStyle.style = settings.interfaceStyle }
        TeakUITheme(
            mode = settings.designThemeMode,
            cornerRadius = BdFunContainerRadius,
            dark = theme.dark,
            lightColors = theme.light,
            darkColors = theme.darkColors,
            materialColors = theme.materialColors,
            blurEnabled = settings.blurEnabled,
            refractionEnabled = settings.refractionEnabled,
            fontScale = settings.fontScale,
            hapticsEnabled = settings.vibrationEnabled,
            predictiveBackEnabled = settings.predictiveBackEnabled,
        ) {
            val background = androidx.compose.material3.MaterialTheme.colorScheme.background
            val shell = rememberMainShellState(background)
            CompositionLocalProvider(LocalTeakBackdrop provides shell.backdrops.main,
                com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings provides settings,
                com.aritxonly.bdfun.ui.LocalRichTextDependencies provides AppGraph.richTextDependencies) {
                MainShellEffects(shell)
                MainScaffold(settings, shell, theme.dark, background)
                // 全局形变菜单宿主：在 LocalTeakBackdrop（主壳玻璃底片）作用域内，
                // 但和 MainScaffold 平级，不会被主壳自己的录制层包含。
                overlay()
            }
        }
    }
}
