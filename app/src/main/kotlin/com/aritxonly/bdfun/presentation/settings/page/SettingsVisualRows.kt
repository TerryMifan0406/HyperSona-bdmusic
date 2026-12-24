package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.sp
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.icons.AppGlyph
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun DeveloperRow(
    name: String,
    avatar: Int,
    url: String,
    onOpen: (String) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val hasLink = url.isNotBlank()
    Row(
        Modifier.fillMaxWidth()
            .then(if (hasLink) Modifier.clickable { onOpen(url) } else Modifier)
            .heightIn(min = 64.dp).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        androidx.compose.foundation.Image(
            painter = androidx.compose.ui.res.painterResource(avatar),
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = Modifier.size(42.dp).clip(CircleShape).background(colors.surfaceContainerHigh),
        )
        top.yukonga.miuix.kmp.basic.Text(name, modifier = Modifier.weight(1f),
            color = colors.onSurface, fontSize = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
        if (hasLink) {
            AppGlyph(teakIcons.ChevronForward, colors.onBackgroundVariant, size = 18.dp)
        }
    }
}

@Composable
internal fun GlobalFontScaleRow(value: Float, onValueChange: (Float) -> Unit, title: String = "全局字号") {
    val min = 0.8f
    val max = 1.2f
    val ui = remember(value) { SettingsFontScalePresentationStateHolder(value) }
    com.aritxonly.teakui.settings.TeakPreferenceSlider(
        value = ui.value,
        onValueChange = {
            ui.value = if (kotlin.math.abs(it - 1f) < 0.025f) 1f else it
        },
        title = title,
        valueText = "${(ui.value * 100).toInt()}%",
        valueRange = min..max,
        keyPoints = listOf(1f),
        magnetThreshold = 0.035f,
        onValueChangeFinished = { onValueChange(ui.value) },
    )
}
