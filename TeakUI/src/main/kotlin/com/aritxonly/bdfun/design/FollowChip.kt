package com.aritxonly.bdfun.design

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.kyant.shapes.Capsule

@Composable
fun FollowChip(followed: Boolean, surface: Color, accent: Color, secondary: Color,
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    label: String = if (followed) "已关注" else "关注", showIcon: Boolean = !followed,
) {
    Row(modifier.clip(Capsule()).background(if (followed) surface else accent)
        .clickable(interactionSource = null, indication = null, enabled = enabled, onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        if (showIcon) {
            AppGlyph(teakIcons.Add, Color.White, size = 12.dp)
            androidx.compose.foundation.layout.Spacer(Modifier.padding(start = 3.dp))
        }
        Text(label, color = if (followed) secondary else Color.White, fontSize = 12.sp)
    }
}
