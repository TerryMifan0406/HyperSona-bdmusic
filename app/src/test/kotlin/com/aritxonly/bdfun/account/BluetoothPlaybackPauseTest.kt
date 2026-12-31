package com.aritxonly.bdfun.account

import android.media.AudioDeviceInfo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BluetoothPlaybackPauseTest {
    @Test fun pausesOnlyWhenEnabledPlayingAndLastBluetoothOutputDisappears() {
        assertTrue(shouldPauseMusicOnBluetoothDisconnect(true, true, true, false))
        assertFalse(shouldPauseMusicOnBluetoothDisconnect(false, true, true, false))
        assertFalse(shouldPauseMusicOnBluetoothDisconnect(true, false, true, false))
        assertFalse(shouldPauseMusicOnBluetoothDisconnect(true, true, false, false))
        assertFalse(shouldPauseMusicOnBluetoothDisconnect(true, true, true, true))
    }

    @Test fun recognizesBluetoothOutputDevicesButNotWiredOnes() {
        listOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_BLE_BROADCAST,
            AudioDeviceInfo.TYPE_HEARING_AID,
        ).forEach { type ->
            assertTrue("type=$type", isBluetoothAudioOutputType(type))
        }
        listOf(
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_HDMI,
        ).forEach { type ->
            assertFalse("type=$type", isBluetoothAudioOutputType(type))
        }
    }
}
