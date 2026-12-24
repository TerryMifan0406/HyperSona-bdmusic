package com.aritxonly.bdfun.feature.settings.presentation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import com.aritxonly.teakui.LocalTeakThemeMode
import com.aritxonly.teakui.ThemeMode

internal val SettingsBindings.designThemeMode: ThemeMode
    @Composable get() {
        val enabled = settingsExposure?.collectAsState()?.value?.explicitlyVisible("design_style") == true
        if (!enabled) return ThemeMode.Hyper
        return when (designStyle) {
            1 -> ThemeMode.Hyper
            2 -> ThemeMode.Color
            3 -> ThemeMode.Origin
            else -> LocalTeakThemeMode.current
        }
    }
