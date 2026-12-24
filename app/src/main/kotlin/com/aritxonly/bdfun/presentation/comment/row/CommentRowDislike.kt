package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.icons.AppGlyph
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun CommentRowDislike(disliked: Boolean, onDislike: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    val tint = if (disliked) colors.primary else colors.onBackgroundVariant
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clickable(
                interactionSource = null,
                indication = null,
                onClick = onDislike,
            ),
    ) {
        AppGlyph(
            teakIcons.drawables.dislike(disliked),
            modifier = Modifier.offset(y = 3.dp),
            tint = tint,
            size = 16.dp,
            contentDescription = if (disliked) "取消点踩" else "点踩",
        )
    }
}
