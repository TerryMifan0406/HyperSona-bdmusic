package com.aritxonly.bdfun.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.icons.TeakIcons
import com.aritxonly.teakui.icons.lucide.FilePlay
import com.aritxonly.teakui.icons.lucide.UserRoundPlus

enum class UserStatKind(val label: String) { Fans("粉丝"), Videos("投稿") }

/** 图标与数字（以及调用方选择的单位）共用颜色和字号。 */
@Composable
fun UserStatValue(
    value: String,
    kind: UserStatKind,
    color: Color,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
) {
    val iconSize = with(LocalDensity.current) { fontSize.toDp() }
    Row(modifier.clearAndSetSemantics { contentDescription = "${kind.label} $value" }, horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        AppGlyph(if (kind == UserStatKind.Fans) TeakIcons.UserRoundPlus else TeakIcons.FilePlay,
            tint = color, size = iconSize)
        Text(value, color = color, fontSize = fontSize, fontWeight = fontWeight, lineHeight = lineHeight, maxLines = 1)
    }
}
