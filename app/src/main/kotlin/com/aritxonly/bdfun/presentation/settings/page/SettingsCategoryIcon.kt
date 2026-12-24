package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.TeakIcons
import com.aritxonly.teakui.settings.TeakSettingsCategoryGlyph
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.aritxonly.bdfun.core.model.settings.SettingsEntry

@Composable
internal fun SettingsCategoryIcon(entry: SettingsEntry) {
    SettingsCategoryIcon(iconName = entry.icon, color = entry.color)
}

/**
 * 设置首页按主题使用图标轮廓，分类颜色来自设置分组清单。
 *
 * 「捐款」这类不在清单里的入口也要用同一个组件，才能跟其它分类图标保持同一套观感。
 */
@Composable
internal fun SettingsCategoryIcon(iconName: String, color: String) {
    val icon = when (iconName) {
        "Background" -> TeakIcons.Background
        "Play" -> TeakIcons.Play
        "Messages" -> TeakIcons.Messages
        "Home" -> TeakIcons.Home
        "ContactsCircle" -> TeakIcons.ContactsBook
        "Info" -> TeakIcons.Info
        "BankCards" -> TeakIcons.BankCards
        else -> TeakIcons.Settings
    }
    val tint = Color(0xFF000000 or color.removePrefix("#").toLong(16))
    TeakSettingsCategoryGlyph(icon, tint)
}
