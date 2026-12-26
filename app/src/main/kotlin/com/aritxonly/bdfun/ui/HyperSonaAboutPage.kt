package com.aritxonly.bdfun.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.BuildConfig
import com.aritxonly.bdfun.R
import com.aritxonly.bdfun.account.HyperSonaProvider
import com.aritxonly.teakui.settings.TeakSettingsActionRow
import com.aritxonly.teakui.settings.TeakSettingsGroupCard
import com.aritxonly.teakui.theme.TeakUiStyle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.aritxonly.teakui.chrome.TrackTeakPageScroll

internal data class HyperSonaAboutAccount(
    val provider: HyperSonaProvider,
    val displayName: String?,
    val summary: String,
    val connected: Boolean,
    val active: Boolean,
    val onOpen: () -> Unit,
)

@Composable
internal fun HyperSonaAboutPage(
    accounts: List<HyperSonaAboutAccount>,
    onOpenDeveloper: (String) -> Unit,
    onOpenUserNotice: () -> Unit,
    onOpenCredits: () -> Unit,
    onOpenProject: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val animationsEnabled = com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings.current.animationsEnabled
    val scroll = rememberScrollState()
    TrackTeakPageScroll(scroll)
    Box(modifier.fillMaxSize()) {
        SettingsAboutFloatingBackground(Modifier.matchParentSize(), { 1f }, animationsEnabled)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scroll)
                .padding(settingsListPadding()),
            verticalArrangement = Arrangement.spacedBy(TeakUiStyle.design.contentInset(12.dp)),
        ) {
            HyperSonaAboutHero(Modifier.fillMaxWidth().height(276.dp))
            TeakSettingsGroupCard(title = "账号") {
                accounts.forEach { account ->
                    item("account-${account.provider.name}") { HyperSonaAboutAccountRow(account) }
                }
            }
            TeakSettingsGroupCard(title = "开发者") {
                item("developer-terrymifan") { DeveloperRow("TerryMifan", R.drawable.dev_terrymifan, "https://www.coolapk.com/u/38791172", onOpenDeveloper) }
            }
            TeakSettingsGroupCard(title = "贡献者") {
                item("contributor-aritx") { DeveloperRow("AritxOnly", R.drawable.dev_artix, "https://github.com/AritxOnly", onOpenDeveloper) }
                item("contributor-teak") { DeveloperRow("Teak", R.drawable.dev_teak, "https://github.com/QxTeak", onOpenDeveloper) }
                item("contributor-xubu") { DeveloperRow("xu-bu", R.drawable.contributor_xubu, "https://github.com/xu-bu", onOpenDeveloper) }
                item("contributor-maochenyu") { DeveloperRow("maochenyu-me", R.drawable.contributor_maochenyu, "https://github.com/maochenyu-me", onOpenDeveloper) }
            }
            TeakSettingsGroupCard(title = "版本信息") {
                item("version") { TeakSettingsActionRow(title = "版本", trailing = BuildConfig.VERSION_NAME, onClick = {}) }
                item("snapshot") { TeakSettingsActionRow(title = "快照", trailing = BuildConfig.SOURCE_REVISION, onClick = {}) }
                item("build-time") { TeakSettingsActionRow(title = "编译时间", trailing = BuildConfig.BUILD_TIME, onClick = {}) }
            }
            TeakSettingsGroupCard(title = "关于") {
                item("user-notice") { TeakSettingsActionRow(title = "用户须知", onClick = onOpenUserNotice) }
                item("credits") { TeakSettingsActionRow(title = "引用", onClick = onOpenCredits) }
                item("project") { TeakSettingsActionRow(title = "项目地址", onClick = onOpenProject) }
            }
            Spacer(Modifier.height(1.dp))
        }
    }
}

/** 参考 HyperOS 关于页：居中的大号渐变产品名 + 下方克制的版本号。 */
@Composable
private fun HyperSonaAboutHero(modifier: Modifier = Modifier) {
    val colors = MiuixTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val gradient = if (dark) {
        listOf(Color(0xFF9BB3FF), Color(0xFFC5A2FF), Color(0xFFFFAEDB))
    } else {
        listOf(Color(0xFF4F6EF7), Color(0xFF8A63E8), Color(0xFFE35C9A))
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            BasicText(
                text = "HyperSona",
                style = TextStyle(
                    brush = Brush.horizontalGradient(gradient),
                    fontSize = 50.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = (-0.4).sp,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
            )
            Spacer(Modifier.height(8.dp))
            top.yukonga.miuix.kmp.basic.Text(
                text = BuildConfig.VERSION_NAME.removeSuffix("-debug"),
                color = colors.onBackgroundVariant.copy(alpha = 0.82f),
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.8.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun HyperSonaAboutAccountRow(account: HyperSonaAboutAccount) {
    val colors = MiuixTheme.colorScheme
    val logo = when (account.provider) {
        HyperSonaProvider.KUGOU -> R.drawable.platform_kugou
        HyperSonaProvider.NETEASE -> R.drawable.platform_netease
        HyperSonaProvider.QQ -> R.drawable.platform_qq
    }
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = account.onOpen)
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Image(
                painter = painterResource(logo),
                contentDescription = account.provider.label(),
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(42.dp).clip(CircleShape).background(colors.surfaceContainerHigh),
            )
            Column(Modifier.weight(1f)) {
                Text(account.provider.label(), color = colors.onSurface, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    account.displayName?.takeIf { it.isNotBlank() } ?: account.summary,
                    color = if (account.connected) colors.primary else colors.onSurfaceVariantSummary,
                    fontSize = 13.sp,
                    maxLines = 1,
                )
            }
            Text(if (account.active) "当前" else if (account.connected) "已登录" else "未登录",
                color = if (account.active) colors.primary else colors.onSurfaceVariantSummary,
                fontSize = 13.sp)
        }
    }
}

private fun HyperSonaProvider.label(): String = when (this) {
    HyperSonaProvider.KUGOU -> "酷狗音乐"
    HyperSonaProvider.NETEASE -> "网易云音乐"
    HyperSonaProvider.QQ -> "QQ 音乐"
}
