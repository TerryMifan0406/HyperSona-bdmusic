package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.teakui.settings.TeakSettingsCard
import com.aritxonly.teakui.settings.TeakSettingsPage
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 应用内用户须知：与开始页共用同一份分节文本，不把 GitHub 独立 Markdown 打进 APK。 */
@Composable
fun UserNoticeScreen() {
    val colors = MiuixTheme.colorScheme
    TeakSettingsPage(title = "用户须知") {
        item(key = "user-notice-meta") {
            Text(
                text = "最后更新：$USER_NOTICE_UPDATED\n使用本软件前，请完整阅读以下说明；继续使用即表示你已理解并同意相关内容。",
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
                color = colors.onBackground,
                fontSize = 14.sp,
                lineHeight = 21.sp,
            )
        }
        USER_NOTICE_SECTIONS.forEachIndexed { index, section ->
            item(key = "user-notice-$index") {
                TeakSettingsCard(title = section.title) {
                    Text(
                        text = section.body,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        color = colors.onBackgroundVariant,
                        fontSize = 14.sp,
                        lineHeight = 21.sp,
                    )
                }
            }
        }
        item(key = "user-notice-tail") {
            Text(
                text = "如不同意本须知，请停止使用并卸载本软件。",
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
                color = colors.onSurfaceVariantSummary,
                fontSize = 13.sp,
                lineHeight = 20.sp,
            )
        }
    }
}
