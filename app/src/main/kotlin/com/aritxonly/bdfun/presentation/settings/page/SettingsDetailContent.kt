package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.Modifier
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.Text
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal val settingsEmbeddedDestinations = setOf(SettingsDestination.Update, SettingsDestination.Help, SettingsDestination.Changelog,
    SettingsDestination.Credits, SettingsDestination.UserNotice, SettingsDestination.Donation, SettingsDestination.Lyrics, SettingsDestination.Quality)

internal fun settingsDetailTitle(destination: SettingsDestination): String = when (destination) {
    SettingsDestination.Update -> "检查更新"
    SettingsDestination.Help -> "帮助中心"
    SettingsDestination.Changelog -> "更新日志"
    SettingsDestination.Credits -> "引用"
    SettingsDestination.UserNotice -> "用户须知"
    SettingsDestination.Donation -> "捐赠"
    SettingsDestination.Lyrics -> "歌词"
    SettingsDestination.Quality -> "音质"
    else -> error("不是内嵌设置页面")
}

@Composable
internal fun SettingsDetailContent(destination: SettingsDestination, onBack: () -> Unit) {
    when (destination) {
        SettingsDestination.Update -> com.aritxonly.bdfun.UpdateScreenRoute()
        SettingsDestination.Help -> HelpScreen()
        SettingsDestination.Changelog -> ChangelogScreen(onBack)
        SettingsDestination.Credits -> CreditsScreen()
        SettingsDestination.UserNotice -> UserNoticeScreen()
        SettingsDestination.Donation -> DonationScreen()
        SettingsDestination.Lyrics -> LyricsSettingsScreen()
        SettingsDestination.Quality -> MusicQualitySettingsScreen()
        else -> error("不是内嵌设置页面")
    }
}
