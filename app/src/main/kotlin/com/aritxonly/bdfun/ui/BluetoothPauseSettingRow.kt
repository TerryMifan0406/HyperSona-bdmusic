package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.aritxonly.bdfun.account.BluetoothPlaybackPauseSetting
import com.aritxonly.bdfun.core.model.settings.Setting
import com.aritxonly.teakui.settings.TeakSettingsSwitchRow

@Composable
internal fun BluetoothDisconnectPauseSwitchRow(entry: Setting) {
    val context = LocalContext.current
    var checked by remember(context) {
        mutableStateOf(BluetoothPlaybackPauseSetting.isEnabled(context))
    }
    TeakSettingsSwitchRow(
        title = entry.title,
        description = entry.subtitle.orEmpty(),
        checked = checked,
        onCheckedChange = { enabled ->
            BluetoothPlaybackPauseSetting.setEnabled(context, enabled)
            checked = enabled
        },
    )
}
