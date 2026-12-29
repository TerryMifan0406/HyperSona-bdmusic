package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.teakui.settings.TeakSettingsCard
import com.aritxonly.teakui.settings.TeakSettingsPage
import top.yukonga.miuix.kmp.theme.MiuixTheme

private data class CreditProject(
    val name: String,
    val url: String,
)

private val CreditProjects = listOf(
    CreditProject("bdFun", "https://github.com/QxTeak/bdFun"),
    CreditProject("LX Music（落雪音乐）", "https://github.com/lyswhut/lx-music-desktop"),
    CreditProject("LX Music Mobile（落雪音乐移动端）", "https://github.com/lyswhut/lx-music-mobile"),
    CreditProject("CoverFlow（ComposeCarouselSlider）", "https://github.com/Ali0092/ComposeCarouselSlider"),
    CreditProject("Apple Music 风格歌词", "https://github.com/HuangRunHua/Apple-Music-Lyric-Animation"),
    CreditProject("LyricKt（Tcrrry-Lyrics-Plugin）", "https://github.com/tcrrry/Tcrrry-Lyrics-Plugin"),
    CreditProject("AM++（Fantastic Lyrics）", "https://github.com/Zennmn/AM-plus-plus"),
    CreditProject("md3Music", "https://github.com/zzyoxml/md3Music"),
    CreditProject("AliveSmusic", "https://github.com/1989930042-pixel/AliveSmusic"),
    CreditProject("AuraPlayer（AliveSmusic 上游）", "https://github.com/ColdP/AuraPlayer"),
    CreditProject("Kanade", "https://github.com/rcmiku/Kanade"),
    CreditProject("Hyper-PiliPlus", "https://github.com/AritxOnly/Hyper-PiliPlus"),
    CreditProject("Hyper-PiliPlus（fork）", "https://github.com/Mutx163/Hyper-PiliPlus"),
    CreditProject("HyperIsland", "https://github.com/1812z/HyperIsland"),
    CreditProject("Miuix", "https://github.com/compose-miuix-ui/miuix"),
    CreditProject("AdaptiveTeakUI", "https://github.com/AritxOnly/AdaptiveTeakUI"),
    CreditProject("COUI", "https://github.com/suqi8/coui"),
    CreditProject("Deadliner", "https://github.com/AritxOnly/Deadliner"),
    CreditProject("AndroidLiquidGlass（Kyant0）", "https://github.com/Kyant0/AndroidLiquidGlass"),
    CreditProject("Shapes / Capsule（Kyant0）", "https://github.com/Kyant0/Shapes"),
    CreditProject("PiliPlus", "https://github.com/bggRGjQaUbCoE/PiliPlus"),
    CreditProject("Guiyuan", "https://github.com/CHS-Haple/Guiyuan"),
    CreditProject("BiliPai", "https://github.com/jay3-yy/BiliPai"),
    CreditProject("bilibili-API-collect", "https://github.com/SocialSisterYi/bilibili-API-collect"),
    CreditProject("BilibiliSponsorBlock", "https://github.com/BilibiliSponsorBlock/plugin"),
    CreditProject("bilibili-dafeiyu-blocker", "https://github.com/ybyz2/bilibili-dafeiyu-blocker"),
    CreditProject("Telegram Android（图片查看器）", "https://github.com/TelegramMessenger/Telegram-Android"),
    CreditProject("AndroidX / Jetpack Compose", "https://github.com/androidx/androidx"),
    CreditProject("Media3 / ExoPlayer", "https://github.com/androidx/media"),
    CreditProject("OkHttp", "https://github.com/square/okhttp"),
    CreditProject("Coil", "https://github.com/coil-kt/coil"),
    CreditProject("Kotlin / kotlinx.coroutines", "https://github.com/JetBrains/kotlin"),
    CreditProject("ZXing", "https://github.com/zxing/zxing"),
    CreditProject("JNA", "https://github.com/java-native-access/jna"),
)

@Composable
fun CreditsScreen() {
    val colors = MiuixTheme.colorScheme
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current

    fun open(url: String) {
        runCatching { uriHandler.openUri(url) }
            .onFailure { context.showToast("无法打开链接") }
    }

    TeakSettingsPage(title = "引用") {
        item(key = "thanks") {
            Text(
                text = "HyperSona 基于 bdFun 开发，并参考、使用了以下开源项目与公开资料。感谢项目作者为开源社区所做的贡献。",
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
                color = colors.onBackground,
                fontSize = 14.sp,
                lineHeight = 21.sp,
            )
        }

        item(key = "credit-list") {
            TeakSettingsCard {
                CreditProjects.forEach { project ->
                    CreditRow(project) { open(project.url) }
                }
            }
        }
    }
}

/** 与设置页箭头行同一套 Miuix 行：标题 + 灰色链接 + 右侧箭头。 */
@Composable
private fun CreditRow(project: CreditProject, onClick: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    top.yukonga.miuix.kmp.basic.BasicComponent(
        onClick = onClick,
        endActions = {
            top.yukonga.miuix.kmp.basic.Icon(
                imageVector = teakIcons.ArrowRight,
                contentDescription = null,
                tint = colors.onSurfaceVariantActions,
                modifier = Modifier.size(width = 10.dp, height = 16.dp),
            )
        },
    ) {
        top.yukonga.miuix.kmp.basic.Text(
            text = project.name,
            fontSize = MiuixTheme.textStyles.headline1.fontSize,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
            color = colors.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        top.yukonga.miuix.kmp.basic.Text(
            text = project.url,
            fontSize = MiuixTheme.textStyles.body2.fontSize,
            color = colors.onSurfaceVariantSummary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
