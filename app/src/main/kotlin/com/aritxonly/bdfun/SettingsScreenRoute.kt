package com.aritxonly.bdfun

import com.aritxonly.bdfun.navigateToOnboarding
import com.aritxonly.bdfun.navigateToLiveRoom
import com.aritxonly.bdfun.navigateToHelp
import com.aritxonly.bdfun.navigateToDonation
import com.aritxonly.bdfun.navigateToCredits
import com.aritxonly.bdfun.navigateToUserNotice
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.aritxonly.bdfun.ui.SettingsDependencies
import com.aritxonly.bdfun.ui.SettingsDestination
import com.aritxonly.bdfun.ui.SettingsNavigation
import com.aritxonly.bdfun.ui.SettingsScreen
import com.aritxonly.bdfun.ui.showToast

@Composable
internal fun SettingsScreenRoute(activity: ComponentActivity) {
    val dependencies = remember { SettingsDependencies(AppGraph::settingsCdnStateHolder, AppGraph.mineLayout, AppGraph.recommendationOptimizer) }
    SettingsScreen(AppGraph.settings,
        SettingsNavigation({ activity.finish() }, { AppGraph.logout(); activity.finish() },
            { destination -> openSettingsDestination(activity, destination) },
            { url -> openSettingsWebLink(activity, url) }, { activity.showToast(it) }),
        dependencies, AppGraph.api.isLoggedIn, AppGraph.settings.indexed,
        extensions = recommendationSettingsExtensions(dependencies.recommendation) { activity.showToast(it) } +
            lxSourceSettingsExtensions() + aggregateSettingsExtensions() + bluetoothPauseSettingsExtensions(),
    )
}

@Composable
private fun lxSourceSettingsExtensions(): Map<String, @Composable (com.aritxonly.bdfun.core.model.settings.Setting) -> Unit> =
    remember {
        mapOf("lx_source_enabled" to { entry -> com.aritxonly.bdfun.ui.LxSourceSwitchRow(entry) })
    }

@Composable
private fun aggregateSettingsExtensions(): Map<String, @Composable (com.aritxonly.bdfun.core.model.settings.Setting) -> Unit> =
    remember {
        mapOf(
            "aggregate_dedup_enabled" to { entry -> com.aritxonly.bdfun.ui.AggregateDedupSwitchRow(entry) },
            "aggregate_platform_priority" to { entry -> com.aritxonly.bdfun.ui.AggregatePlatformPriorityRow(entry) },
        )
    }

@Composable
private fun bluetoothPauseSettingsExtensions(): Map<String, @Composable (com.aritxonly.bdfun.core.model.settings.Setting) -> Unit> =
    remember {
        mapOf(
            com.aritxonly.bdfun.account.BLUETOOTH_DISCONNECT_PAUSE_PREF_KEY to { entry ->
                com.aritxonly.bdfun.ui.BluetoothDisconnectPauseSwitchRow(entry)
            },
        )
    }

private fun openSettingsDestination(context: ComponentActivity, destination: SettingsDestination) {
    when (destination) {
        SettingsDestination.Discussion -> openSettingsTelegramGroup(context)
        SettingsDestination.QqGroup -> openSettingsQqGroup(context)
        SettingsDestination.Help -> navigateToHelp(context)
        SettingsDestination.Onboarding -> navigateToOnboarding(context)
        SettingsDestination.Donation -> navigateToDonation(context)
        SettingsDestination.Credits -> navigateToCredits(context)
        SettingsDestination.UserNotice -> navigateToUserNotice(context)
        SettingsDestination.Project -> openSettingsWebLink(context, "https://github.com/TerryMifan0406/HyperSona-bdmusic")
        SettingsDestination.Logs -> openLogs(context)
        SettingsDestination.LivePreview -> navigateToLiveRoom(context)
        SettingsDestination.Lyrics -> Unit
        SettingsDestination.Quality -> Unit
    }
}

private fun openSettingsWebLink(context: ComponentActivity, url: String) {
    runCatching { openInAppWebPage(context, url) }
        .onFailure { context.showToast("无法打开链接") }
}

/** 与原入口相同：先尝试 Telegram；无客户端再交给系统。 */
private fun openSettingsTelegramGroup(context: ComponentActivity) {
    val uri = Uri.parse("https://t.me/+tQrDYf-hb702ZjM1")
    val telegram = Intent(Intent.ACTION_VIEW, uri).setPackage("org.telegram.messenger")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (runCatching { context.startActivity(telegram) }.isSuccess) return
    runCatching { openInAppWebPage(context, uri.toString()) }
        .onFailure { context.showToast("无法打开链接") }
}

internal const val BdFunQqGroup = "852442572"

/** QQ 群：先走 mqqapi 打开群卡片，没装 QQ 就退回网页。 */
internal fun openSettingsQqGroup(context: android.content.Context) {
    val group = BdFunQqGroup
    val qqScheme = Uri.parse(
        "mqqapi://card/show_pslcard?src_type=internal&version=1&uin=$group&card_type=group&source=qrcode",
    )
    val qqIntent = Intent(Intent.ACTION_VIEW, qqScheme).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (runCatching { context.startActivity(qqIntent) }.isSuccess) return
    val web = Uri.parse("https://qun.qq.com/")
    runCatching { openInAppWebPage(context, web.toString()) }
        .onFailure { context.showToast("无法打开 QQ，请确认已安装 QQ") }
}

/** 推荐保持独立存储，启动层仅向索引渲染器提供三项展示扩展。 */
@Composable
private fun recommendationSettingsExtensions(
    optimizer: com.aritxonly.bdfun.core.application.RecommendationOptimizer,
    notify: (String) -> Unit,
): Map<String, @Composable (com.aritxonly.bdfun.core.model.settings.Setting) -> Unit> {
    val state = optimizer.state.collectAsState()
    val hasError by remember(state) { derivedStateOf { state.value.error != null } }
    return remember(optimizer, hasError, notify) {
        // 空的错误项不能占用末行位置，否则上一行会多出分隔线。
        val rows = listOfNotNull("recommendation_toggle", "recommendation_clear", "recommendation_error".takeIf { hasError })
        rows.associateWith {
            { entry -> com.aritxonly.bdfun.ui.SettingsRecommendationRow(entry, optimizer, notify) }
        }
    }
}
