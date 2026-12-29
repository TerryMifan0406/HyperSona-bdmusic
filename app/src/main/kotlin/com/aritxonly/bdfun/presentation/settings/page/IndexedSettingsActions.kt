package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.aritxonly.bdfun.BuildConfig
import com.aritxonly.bdfun.R
import com.aritxonly.bdfun.core.model.settings.Setting
import com.aritxonly.teakui.settings.TeakSettingsActionRow
import com.aritxonly.teakui.settings.TeakSettingsValueRow

/** 索引仅选择已注册动作，不能注入 Intent、URL 或执行代码。 */
@Composable
internal fun IndexedActionComponent(entry: Setting, runtime: SettingsPageRuntime) {
    when (entry.prefName) {
        "developer_terrymifan" -> DeveloperRow(entry.title, R.drawable.dev_terrymifan, "https://www.coolapk.com/u/38791172", runtime.navigation.onDeveloper)
        "developer_aritx" -> DeveloperRow(entry.title, R.drawable.dev_artix, "https://github.com/AritxOnly", runtime.navigation.onDeveloper)
        "developer_teak" -> DeveloperRow(entry.title, R.drawable.dev_teak, "https://github.com/QxTeak", runtime.navigation.onDeveloper)
        "contributor_aritx" -> DeveloperRow(entry.title, R.drawable.dev_artix, "https://github.com/AritxOnly", runtime.navigation.onDeveloper)
        "contributor_teak" -> DeveloperRow(entry.title, R.drawable.dev_teak, "https://github.com/QxTeak", runtime.navigation.onDeveloper)
        "contributor_xubu" -> DeveloperRow(entry.title, R.drawable.contributor_xubu, "https://github.com/xu-bu", runtime.navigation.onDeveloper)
        "contributor_maochenyu" -> DeveloperRow(entry.title, R.drawable.contributor_maochenyu, "https://github.com/maochenyu-me", runtime.navigation.onDeveloper)
        "version" -> TeakSettingsValueRow(entry.title, BuildConfig.VERSION_NAME)
        "version_snapshot" -> TeakSettingsValueRow(entry.title, BuildConfig.SOURCE_REVISION)
        "build_time" -> TeakSettingsValueRow(entry.title, BuildConfig.BUILD_TIME)
        "wallpaper_pick" -> TeakSettingsActionRow(entry.title,
            trailing = if (runtime.settings.splashWallpaper.isBlank()) "未设置" else "已设置",
            onClick = runtime.onPickWallpaper)
        "wallpaper_clear" -> TeakSettingsActionRow(entry.title) {
            runtime.settings.splashWallpaper = ""
            runtime.navigation.onNotify("已清除开屏壁纸")
        }
        "logout" -> TeakSettingsActionRow(entry.title, color = Color(0xFFE5484D), onClick = runtime.navigation.onLogout)
        "lx_source_import" -> LxSourceImportRow(entry)
        else -> SettingsDestinationAction(entry, runtime)
    }
}

@Composable
private fun SettingsDestinationAction(entry: Setting, runtime: SettingsPageRuntime) {
    val destination = when (entry.prefName) {
        "discussion" -> SettingsDestination.Discussion
        "qq_group" -> SettingsDestination.QqGroup
        "help" -> SettingsDestination.Help
        "onboarding" -> SettingsDestination.Onboarding
        "donation" -> SettingsDestination.Donation
        "credits" -> SettingsDestination.Credits
        "user_notice" -> SettingsDestination.UserNotice
        "project" -> SettingsDestination.Project
        "live_preview" -> SettingsDestination.LivePreview
        "logs" -> SettingsDestination.Logs
        "lyrics_settings" -> SettingsDestination.Lyrics
        "music_quality_settings" -> SettingsDestination.Quality
        else -> return
    }
    TeakSettingsActionRow(entry.title, trailing = when (entry.prefName) {
        "discussion" -> "Telegram 群"
        "qq_group" -> "QQ 群"
        "live_preview", "logs" -> "调试"
        else -> ""
    }) { runtime.navigation.onAbout(destination) }
}
