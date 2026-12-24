package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.graphics.vector.group
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Reply

/** MIUIX 的气泡轮廓在翻转组内，保留组变换，只填充第一条闭合外轮廓。 */
@Composable
internal fun filledReplyIcon(): ImageVector = remember {
    val icon = MiuixIcons.Regular.Reply
    val transform = icon.root[0] as VectorGroup
    val path = transform[0] as VectorPath
    val end = path.pathData.indexOfFirst { it is PathNode.Close }
    ImageVector.Builder("FilledReply", icon.defaultWidth, icon.defaultHeight, icon.viewportWidth, icon.viewportHeight)
        .apply {
            group(scaleY = transform.scaleY, translationY = transform.translationY) {
                addPath(pathData = path.pathData.take(end + 1), fill = SolidColor(Color.White))
            }
        }.build()
}
