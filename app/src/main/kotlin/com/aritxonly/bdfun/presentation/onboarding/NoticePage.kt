package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.settings.TeakSettingsCard
import com.aritxonly.teakui.settings.TeakCheckbox
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun NoticePage(
    accepted: Boolean, termsViewed: Boolean, onAcceptedChange: (Boolean) -> Unit,
    onOpenTerms: () -> Unit, onBack: () -> Unit, onNext: () -> Unit,
) {
    val scroll = rememberScrollState()
    GuidePageFrame(onBack = onBack) {
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(horizontal = 12.dp),
        ) {
            NoticeHeading()
            NoticeTipsCard()
            Spacer(Modifier.height(12.dp))
            NoticeTermsCard(termsViewed, onOpenTerms)
            Spacer(Modifier.height(24.dp))
        }
        NoticeConsentRow(accepted, onAcceptedChange)
        GuidePrimaryPill(
            text = "同意并继续", modifier = Modifier.widthIn(max = 336.dp).fillMaxWidth(),
            enabled = accepted, onClick = onNext,
        )
        Spacer(Modifier.height(44.dp))
    }
}

@Composable
private fun NoticeHeading() {
    val colors = MiuixTheme.colorScheme
    Spacer(Modifier.height(10.dp))
    Box(
        modifier = Modifier.fillMaxWidth().height(82.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = teakIcons.Info,
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = colors.primary,
        )
    }
    Spacer(Modifier.height(8.dp))
    Box(
        modifier = Modifier.fillMaxWidth().heightIn(min = 42.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "重要提醒",
            style = MiuixTheme.textStyles.title1.copy(fontWeight = FontWeight.Bold),
            textAlign = TextAlign.Center,
            color = colors.onBackground,
        )
    }
    Spacer(Modifier.height(30.dp))
}

@Composable
private fun NoticeTipsCard() {
    val colors = MiuixTheme.colorScheme
    TeakSettingsCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            GuideNote("HyperSona 是第三方非官方开源音乐播放器，与酷狗音乐、网易云音乐、QQ 音乐等音乐平台及其关联公司无隶属、授权、合作或背书关系。")
            GuideNote("歌曲信息、播放地址、歌词、封面等内容来自对应平台的公开或官方接口，版权归原平台及权利人所有。")
            GuideNote("请仅用于个人学习、研究与合法用途，勿用于商业、批量抓取或侵犯他人权益；账号与风控风险由使用者自行承担。")
            GuideNote("登录凭据仅保存在本机，不会上传到开发者服务器；接口可能随平台调整而失效。")
            GuideNote("使用前请完整阅读《用户须知》；继续使用即表示你已理解并同意相关条款。")
        }
    }
}

@Composable
private fun NoticeTermsCard(termsViewed: Boolean, onOpenTerms: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    TeakSettingsCard(title = "用户须知", modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(interactionSource = null, indication = null, onClick = onOpenTerms)
                .padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "用户须知与隐私说明",
                    style = MiuixTheme.textStyles.headline1,
                    color = colors.onBackground,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = if (termsViewed) "已查看" else "使用前请完整阅读",
                    style = MiuixTheme.textStyles.footnote1,
                    color = if (termsViewed) colors.primary else colors.onSurfaceVariantSummary,
                )
            }
            AppGlyph(teakIcons.ArrowRight, size = 22.dp, tint = colors.onSurfaceVariantSummary)
        }
    }
}

@Composable
private fun NoticeConsentRow(accepted: Boolean, onAcceptedChange: (Boolean) -> Unit) {
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .widthIn(max = 440.dp)
            .fillMaxWidth()
            .toggleable(
                value = accepted,
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null,
                role = androidx.compose.ui.semantics.Role.Checkbox,
                onValueChange = onAcceptedChange,
            )
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TeakCheckbox(
            state = androidx.compose.ui.state.ToggleableState(accepted),
            onClick = null,
        )
        Text(
            text = "我已阅读并理解以上提醒",
            modifier = Modifier.weight(1f),
            style = MiuixTheme.textStyles.body2,
            color = colors.onSurfaceContainer,
        )
    }
}

@Composable
private fun GuideNote(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = "•",
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Text(
            text = text,
            modifier = Modifier.weight(1f),
            style = MiuixTheme.textStyles.body2.copy(lineHeight = 1.5.em),
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}
