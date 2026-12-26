package com.aritxonly.bdfun.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.openSettingsQqGroup
import com.aritxonly.teakui.settings.TeakSettingsCard
import com.aritxonly.teakui.settings.TeakSettingsPage
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 帮助中心：问答形式，入口在设置 → 关于 → 帮助中心。 */
@Composable
fun HelpScreen() {
    TeakSettingsPage(title = "帮助中心") {
        item(key = "help-qa") {
            TeakSettingsCard(title = "常见问题") {
                HelpQaRow(
                    question = "为什么某些歌曲无法播放？",
                    answer = "可能受平台版权、会员权限、网络或接口调整影响，请稍后重试，或切换音质、切换平台账号后再试。",
                )
                HelpQaRow(
                    question = "唱片如何使用？",
                    answer = "播放音乐后唱片会随当前歌曲显示；在播放页可控制播放、切歌、查看歌词与播放队列。",
                )
                HelpQaRow(
                    question = "是否支持账号密码登录？",
                    answer = "不支持。HyperSona 仅使用各音乐平台的官方网页登录态或导入 Cookie，不会要求或保存账号密码。",
                )
                HelpQaRow(
                    question = "HyperSona 是什么？",
                    answer = "HyperSona 是基于 bdFun 开发的第三方非官方开源音乐播放器，接入酷狗音乐、网易云音乐、QQ 音乐，仅供个人学习研究与非商业使用。",
                )
                HelpQaRow(
                    question = "如何切换音乐平台？",
                    answer = "点击首页顶栏右侧的平台图标，即可在酷狗音乐、网易云音乐、QQ 音乐之间切换。",
                )
                HelpFeedbackRow()
            }
        }
    }
}

@Composable
private fun HelpQaRow(question: String, answer: String) {
    val colors = MiuixTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 11.dp),
    ) {
        Text(
            text = question,
            color = colors.onBackground,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = answer,
            color = colors.onBackgroundVariant,
            fontSize = 13.sp,
            lineHeight = 19.sp,
        )
    }
}

@Composable
private fun HelpFeedbackRow() {
    val colors = MiuixTheme.colorScheme
    val context = LocalContext.current
    fun open(url: String) {
        runCatching {
            com.aritxonly.bdfun.openInAppWebPage(context, url)
        }.onFailure { context.showToast("无法打开链接") }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 11.dp),
    ) {
        Text(
            text = "我该去哪里提出反馈？",
            color = colors.onBackground,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HelpFeedbackLink("Telegram 群组") { open("https://t.me/+tQrDYf-hb702ZjM1") }
            HelpFeedbackLink("QQ 群组") { openSettingsQqGroup(context) }
            HelpFeedbackLink("GitHub Issue") { open("https://github.com/TerryMifan0406/HyperSona-bdmusic/issues") }
        }
    }
}

@Composable
private fun HelpFeedbackLink(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        color = MiuixTheme.colorScheme.primary,
        fontSize = 13.sp,
        modifier = Modifier.clip(RoundedCornerShape(6.dp))
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 3.dp),
    )
}
