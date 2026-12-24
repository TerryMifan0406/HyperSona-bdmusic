package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.teakui.icons.AppGlyph
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun CommentPreviewLinks(replyCount: Int, allVisible: Boolean, actions: CommentPreviewActions, expandedProgress: () -> Float) {
    val haptics = rememberTeakHaptics()
    val open = { haptics.tap(); actions.onOpen() }
    val tint = MiuixTheme.colorScheme.onBackgroundVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp)
            // 这一行的中间空白原来是死区，点下去会冒泡到整行去开「回复」输入框。
            // 现在整行接和左边「共 x 条回复」相同的动作（打开楼中楼）；两个内层链接仍是子节点，
            // 会先消费自己的点击，不会被这里重复触发。
            .clip(RoundedCornerShape(8.dp))
            .clickable(interactionSource = null, indication = null, onClick = open),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!allVisible) Row(Modifier.commentPreviewLink(open), verticalAlignment = Alignment.CenterVertically) {
            Text("共 $replyCount 条回复", color = tint, fontSize = 12.sp)
            Spacer(Modifier.width(2.dp))
            AppGlyph(teakIcons.ArrowRight, size = 11.dp, tint = tint)
        }

    }
}

private fun Modifier.commentPreviewLink(onClick: () -> Unit): Modifier =
    clip(RoundedCornerShape(8.dp))
        .clickable(interactionSource = null, indication = null, onClick = onClick)
        .padding(vertical = 3.dp)
