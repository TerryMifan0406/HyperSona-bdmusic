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
                    question = "为什么我无法播放视频？",
                    answer = "大概率由于账号被哔哩哔哩风控，请切换小号后重试。",
                )
                HelpQaRow(
                    question = "唱片如何使用？",
                    answer = "左/右划动唱片进入下/上一集；上划唱片关闭；下划唱片在 HyperOS 4 布局下切换为搜索；长按唱片暂停/继续；单击唱片可回到原页面。",
                )
                HelpQaRow(
                    question = "是否会更新账号密码登录？",
                    answer = "本项目仅供学习研究，无意获取任何数据，也不可替代Bilibili官方客户端，因此绝不会提供账号密码登录的形式",
                )
                HelpQaRow(
                    question = "为什么功能这么少？",
                    answer = "bdFun无意对标其他任何第三方哔哩哔哩客户端，仅为个人学习研究项目，一切功能与视觉上的设计，均从个人角度出发，以简洁美观为核心，提供所见即所得的直观体验。",
                )
                HelpQaRow(
                    question = "可以加入从动态页顶部头像处进入直播间吗？",
                    answer = "bdFun 一直具有这个功能，只需要长按该主播头像。",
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
            HelpFeedbackLink("GitHub Issue") { open("https://github.com/QxTeak/bdFun/issues") }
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
