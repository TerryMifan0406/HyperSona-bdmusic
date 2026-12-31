package com.aritxonly.bdfun.account

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager

/** 设置存储键：蓝牙音频输出断开时自动暂停音乐播放。 */
internal const val BLUETOOTH_DISCONNECT_PAUSE_PREF_KEY = "bluetooth_disconnect_pause"
internal const val BLUETOOTH_DISCONNECT_PAUSE_DEFAULT = true
private const val SETTINGS_PREFS = "settings"

internal object BluetoothPlaybackPauseSetting {
    fun isEnabled(context: Context): Boolean =
        prefs(context).getBoolean(BLUETOOTH_DISCONNECT_PAUSE_PREF_KEY, BLUETOOTH_DISCONNECT_PAUSE_DEFAULT)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(BLUETOOTH_DISCONNECT_PAUSE_PREF_KEY, enabled).apply()
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE)
}

/**
 * 只把蓝牙音频输出算作触发源：A2DP / SCO / BLE 耳机与音箱，以及助听器。
 * 有线耳机不在此列，避免拔掉有线耳机也命中「蓝牙设备断开」开关。
 */
internal fun isBluetoothAudioOutputType(type: Int): Boolean = when (type) {
    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
    AudioDeviceInfo.TYPE_BLE_HEADSET,
    AudioDeviceInfo.TYPE_BLE_SPEAKER,
    AudioDeviceInfo.TYPE_BLE_BROADCAST,
    AudioDeviceInfo.TYPE_HEARING_AID,
    -> true
    else -> false
}

internal fun hasConnectedBluetoothOutput(audioManager: AudioManager?): Boolean {
    val manager = audioManager ?: return false
    return runCatching {
        manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { isBluetoothAudioOutputType(it.type) }
    }.getOrDefault(false)
}

internal fun shouldPauseMusicOnBluetoothDisconnect(
    enabled: Boolean,
    playing: Boolean,
    removedBluetoothOutput: Boolean,
    bluetoothOutputRemaining: Boolean,
): Boolean = enabled && playing && removedBluetoothOutput && !bluetoothOutputRemaining
