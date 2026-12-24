package com.musicfusion.ui.screens

enum class HyperSonaAppearanceMode(val label: String) {
    System("跟随系统"),
    Light("浅色"),
    Dark("深色"),
}

data class HyperSonaDeviceInfo(
    val deviceName: String,
    val model: String,
    val androidVersion: String,
    val apiLevel: Int,
    val osLabel: String,
    val isTablet: Boolean = false,
)
