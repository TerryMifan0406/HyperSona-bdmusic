package com.aritxonly.bdfun

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.teakui.icons.AppGlyph
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun MessageCircleButton(onClick: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(Color.White)
            .border(1.dp, colors.onBackground.copy(alpha = 0.08f), CircleShape)
            .clickable(interactionSource = null, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = teakIcons.Messages,
            contentDescription = "私信",
            tint = BrandPink,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
internal fun ChargeGlyph(size: androidx.compose.ui.unit.Dp) {
    AppGlyph(teakIcons.drawables.ZapFilled, Color(0xFFFFC107), size = size)
}

@Composable
internal fun FollowCapsule(
    isSelf: Boolean,
    followed: Boolean,
    busy: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    com.aritxonly.bdfun.design.FollowChip(
        followed = followed, surface = colors.surfaceContainerHigh, accent = colors.primary,
        secondary = colors.onBackgroundVariant, modifier = modifier.height(34.dp), enabled = !busy,
        label = when { isSelf -> "编辑资料"; busy -> "处理中…"; followed -> "已关注"; else -> "关注" },
        showIcon = !isSelf && !followed && !busy, onClick = onClick,
    )
}
