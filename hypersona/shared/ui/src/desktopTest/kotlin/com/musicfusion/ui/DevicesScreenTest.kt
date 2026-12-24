package com.musicfusion.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import com.musicfusion.sync.DeviceInfo
import com.musicfusion.sync.DeviceStatus
import com.musicfusion.sync.DeviceType
import com.musicfusion.sync.SyncStatus
import com.musicfusion.ui.design.MfTheme
import com.musicfusion.ui.screens.DevicesScreen
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class DevicesScreenTest {

    @Test
    fun showsUnconfiguredSyncWithoutFabricatingDevices() = runComposeUiTest {
        setContent {
            MfTheme {
                DevicesScreen(
                    currentDevice = DeviceInfo(
                        id = "current",
                        name = "Current Phone",
                        type = DeviceType.ANDROID_PHONE,
                        status = DeviceStatus.ONLINE
                    ),
                    devices = emptyList(),
                    syncEnabled = false,
                    onToggleSync = {},
                    syncStatus = SyncStatus.IDLE,
                    onManualSync = {},
                    onRemoveDevice = {}
                )
            }
        }
        onNodeWithText("设备管理").assertExists()
        onNodeWithText("同步未启用").assertExists()
        onNodeWithText("没有其他设备").assertExists()
    }
}
