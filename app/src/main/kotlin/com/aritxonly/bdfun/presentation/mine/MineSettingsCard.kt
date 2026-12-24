package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.TeakIcons
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.settings.TeakPreferenceCard
import com.aritxonly.teakui.settings.TeakNavigationPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun MineSettingsCard(onSettings: () -> Unit) {
    val haptics = rememberTeakHaptics()
    val row: @Composable ColumnScope.() -> Unit = {
        TeakNavigationPreference(title = "设置", onClick = { haptics.tap(); onSettings() },
            startAction = {
                Icon(TeakIcons.Settings, contentDescription = null,
                    tint = MiuixTheme.colorScheme.onSurfaceContainer, modifier = Modifier.size(22.dp))
            })
    }
    TeakPreferenceCard(Modifier.fillMaxWidth(), row)
}
