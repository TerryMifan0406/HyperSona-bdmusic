package com.aritxonly.bdfun.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.LYRIC_FONT_SIZE_DEFAULT_SP
import com.aritxonly.bdfun.LYRIC_FONT_SIZE_MAX_SP
import com.aritxonly.bdfun.LYRIC_FONT_SIZE_MIN_SP
import com.aritxonly.bdfun.account.LYRIC_ALIGN_POSITION_DEFAULT
import com.aritxonly.bdfun.account.LYRIC_ALIGN_POSITION_MAX
import com.aritxonly.bdfun.account.LYRIC_ALIGN_POSITION_MIN
import com.aritxonly.bdfun.account.LYRIC_LINE_HEIGHT_DEFAULT
import com.aritxonly.bdfun.account.LYRIC_LINE_HEIGHT_MAX
import com.aritxonly.bdfun.account.LYRIC_LINE_HEIGHT_MIN
import com.aritxonly.bdfun.account.LyricsStylePreferences
import com.aritxonly.bdfun.account.LyricsStyleStore
import com.aritxonly.bdfun.account.MusicPlayback
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.settings.TeakPreferenceSlider
import com.aritxonly.teakui.settings.TeakSettingsActionRow
import com.aritxonly.teakui.settings.TeakSettingsCard
import com.aritxonly.teakui.settings.TeakSettingsDropdownRow
import com.aritxonly.teakui.settings.TeakSettingsGroupCard
import com.aritxonly.teakui.settings.TeakSettingsPage
import com.aritxonly.teakui.settings.TeakSettingsSwitchRow
import com.musicfusion.ui.teak.Md3LyricPosition
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

@Composable
internal fun LyricsSettingsScreen() {
    val context = LocalContext.current
    var prefs by remember { mutableStateOf(LyricsStyleStore.read(context)) }
    val latest = rememberUpdatedState(prefs)

    fun update(transform: (LyricsStylePreferences) -> LyricsStylePreferences, persist: Boolean = false) {
        val next = transform(latest.value).normalized()
        prefs = next
        if (persist) LyricsStyleStore.write(context, next)
    }

    TeakSettingsPage(title = "歌词") {
        item(key = "lyrics_style_preview") {
            TeakSettingsCard(title = "Apple Music 歌词样式预览") {
                LyricStylePreview(prefs)
            }
        }
        item(key = "lyrics_layout") {
            TeakSettingsGroupCard(title = "排版") {
                item("font_size") {
                    TeakPreferenceSlider(
                        title = "字号",
                        value = prefs.fontSizeSp,
                        valueText = "${prefs.fontSizeSp.roundToInt()} sp",
                        valueRange = LYRIC_FONT_SIZE_MIN_SP..LYRIC_FONT_SIZE_MAX_SP,
                        keyPoints = listOf(LYRIC_FONT_SIZE_DEFAULT_SP),
                        // 磁吸阈值是区间比例：0.6f 会覆盖 18..36 的整个范围导致字号永远锁在默认值。
                        magnetThreshold = 0.6f / (LYRIC_FONT_SIZE_MAX_SP - LYRIC_FONT_SIZE_MIN_SP),
                        onValueChange = { value -> update({ it.copy(fontSizeSp = value) }) },
                        onValueChangeFinished = { update({ it }, persist = true) },
                    )
                }
                item("line_height") {
                    TeakPreferenceSlider(
                        title = "行距",
                        value = prefs.lineHeight,
                        valueText = "${(prefs.lineHeight * 10f).roundToInt() / 10f}×",
                        valueRange = LYRIC_LINE_HEIGHT_MIN..LYRIC_LINE_HEIGHT_MAX,
                        keyPoints = listOf(LYRIC_LINE_HEIGHT_DEFAULT),
                        magnetThreshold = 0.04f,
                        onValueChange = { value -> update({ it.copy(lineHeight = value) }) },
                        onValueChangeFinished = { update({ it }, persist = true) },
                    )
                }
                item("align_position") {
                    TeakPreferenceSlider(
                        title = "当前行位置",
                        value = prefs.alignPosition,
                        valueText = "${(prefs.alignPosition * 100f).roundToInt()}%",
                        valueRange = LYRIC_ALIGN_POSITION_MIN..LYRIC_ALIGN_POSITION_MAX,
                        keyPoints = listOf(LYRIC_ALIGN_POSITION_DEFAULT),
                        magnetThreshold = 0.02f,
                        onValueChange = { value -> update({ it.copy(alignPosition = value) }) },
                        onValueChangeFinished = { update({ it }, persist = true) },
                    )
                }
                item("alignment") {
                    TeakSettingsDropdownRow(
                        title = "对齐方式",
                        description = "默认置左，与 Apple Music 歌词样式一致",
                        options = listOf("置左", "居中", "置右"),
                        selected = when (prefs.position) {
                            Md3LyricPosition.Left -> 0
                            Md3LyricPosition.Center -> 1
                            Md3LyricPosition.Right -> 2
                        },
                        onSelected = { index ->
                            update({
                                it.copy(
                                    position = when (index) {
                                        0 -> Md3LyricPosition.Left
                                        1 -> Md3LyricPosition.Center
                                        else -> Md3LyricPosition.Right
                                    },
                                )
                            }, persist = true)
                        },
                    )
                }
            }
        }
        item(key = "lyrics_dynamics") {
            TeakSettingsGroupCard(title = "显示效果") {
                item("blur") {
                    TeakSettingsSwitchRow(
                        title = "非当前行模糊",
                        description = "非当前行歌词柔和模糊，当前行更突出",
                        checked = prefs.blurEnabled,
                        onCheckedChange = { enabled ->
                            update({ it.copy(blurEnabled = enabled) }, persist = true)
                        },
                    )
                }
                item("glow") {
                    TeakSettingsSwitchRow(
                        title = "逐字渐变高亮与辉光",
                        description = "Apple Music 同款逐字扫光；关闭后为静态聚焦样式",
                        checked = prefs.glowEnabled,
                        onCheckedChange = { enabled ->
                            update({ it.copy(glowEnabled = enabled) }, persist = true)
                        },
                    )
                }
            }
        }
        item(key = "lyrics_aux") {
            TeakSettingsGroupCard(title = "辅助歌词与词幕") {
                item("show_aux") {
                    TeakSettingsSwitchRow(
                        title = "翻译 / 罗马音副行",
                        description = "仅当前句展开显示",
                        checked = prefs.showAux,
                        onCheckedChange = { enabled ->
                            update({ it.copy(showAux = enabled) }, persist = true)
                        },
                    )
                }
                if (prefs.showAux) {
                    item("aux_mode") {
                        TeakSettingsDropdownRow(
                            title = "副行内容",
                            description = "翻译与罗马音二选一",
                            options = listOf("翻译", "罗马音"),
                            selected = if (prefs.showRomanization) 1 else 0,
                            onSelected = { index ->
                                update({ it.copy(showRomanization = index == 1) }, persist = true)
                            },
                        )
                    }
                }
                item("lyric_info") {
                    TeakSettingsSwitchRow(
                        title = "LyricInfo 词幕推送",
                        description = if (prefs.lyricInfoEnabled) "已向系统媒体会话提供歌词" else "已关闭系统歌词元数据",
                        checked = prefs.lyricInfoEnabled,
                        onCheckedChange = { enabled ->
                            update({ it.copy(lyricInfoEnabled = enabled) }, persist = true)
                            MusicPlayback.setLyricInfoEnabled(context, enabled)
                        },
                    )
                }
            }
        }
        item(key = "lyrics_reset") {
            TeakSettingsCard(title = "重置") {
                TeakSettingsActionRow(
                    title = "恢复 Apple Music 默认样式",
                    leading = {
                        AppGlyph(teakIcons.Reset, MiuixTheme.colorScheme.primary, size = 20.dp)
                    },
                    onClick = {
                        val defaults = LyricsStylePreferences(lyricInfoEnabled = prefs.lyricInfoEnabled)
                        update({ defaults }, persist = true)
                        MusicPlayback.setLyricInfoEnabled(context, defaults.lyricInfoEnabled)
                    },
                )
            }
        }
    }
}

@Composable
private fun LyricStylePreview(prefs: LyricsStylePreferences) {
    val activeSize by animateFloatAsState(
        targetValue = prefs.fontSizeSp * 0.62f,
        animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
        label = "lyric_preview_size",
    )
    val inactiveSize = activeSize * 25f / 30f
    val inactiveBlur by animateDpAsState(
        targetValue = if (prefs.blurEnabled) 1.8.dp else 0.dp,
        animationSpec = tween(220),
        label = "lyric_preview_blur",
    )
    val glowScale by animateFloatAsState(
        targetValue = if (prefs.glowEnabled) 1.025f else 1f,
        animationSpec = tween(220),
        label = "lyric_preview_glow",
    )
    val auxAlpha by animateFloatAsState(
        targetValue = if (prefs.showAux) 1f else 0f,
        animationSpec = tween(180),
        label = "lyric_preview_aux",
    )
    val textAlign = when (prefs.position) {
        Md3LyricPosition.Left -> TextAlign.Start
        Md3LyricPosition.Center -> TextAlign.Center
        Md3LyricPosition.Right -> TextAlign.End
    }
    val lineHeight = activeSize * prefs.lineHeight
    val inactiveColor = Color.White.copy(alpha = 0.86f)
    Box(
        Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFFFFDDE1), Color(0xFFEE9CA7))))
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            PreviewLyricLine(
                text = "一阵微风卷起记忆",
                fontSize = inactiveSize,
                lineHeight = inactiveSize * prefs.lineHeight,
                textAlign = textAlign,
                color = inactiveColor,
                blurRadius = inactiveBlur,
            )
            PreviewLyricLine(
                text = "吹过森林篝火的痕迹",
                fontSize = inactiveSize,
                lineHeight = inactiveSize * prefs.lineHeight,
                textAlign = textAlign,
                color = inactiveColor,
                blurRadius = inactiveBlur,
            )
            Text(
                text = "不禁笑这异世之旅",
                color = Color.White,
                fontSize = activeSize.sp,
                lineHeight = lineHeight.sp,
                fontWeight = FontWeight.Bold,
                textAlign = textAlign,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().graphicsLayer {
                    scaleX = glowScale
                    scaleY = glowScale
                },
            )
            if (prefs.showAux) {
                Text(
                    text = if (prefs.showRomanization) "bu jin xiao zhe yi shi zhi lv" else "我不禁笑这异世之旅",
                    color = Color.White.copy(alpha = 0.64f * auxAlpha),
                    fontSize = (inactiveSize * 0.8f).sp,
                    lineHeight = (inactiveSize * 1.2f).sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = textAlign,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            PreviewLyricLine(
                text = "又从零开始",
                fontSize = inactiveSize,
                lineHeight = inactiveSize * prefs.lineHeight,
                textAlign = textAlign,
                color = inactiveColor,
                blurRadius = inactiveBlur,
            )
        }
    }
}

@Composable
private fun PreviewLyricLine(
    text: String,
    fontSize: Float,
    lineHeight: Float,
    textAlign: TextAlign,
    color: Color,
    blurRadius: Dp,
) {
    Text(
        text = text,
        color = color,
        fontSize = fontSize.sp,
        lineHeight = lineHeight.sp,
        fontWeight = FontWeight.Bold,
        textAlign = textAlign,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth()
            .then(if (blurRadius.value > 0.01f) Modifier.blur(blurRadius) else Modifier),
    )
}
