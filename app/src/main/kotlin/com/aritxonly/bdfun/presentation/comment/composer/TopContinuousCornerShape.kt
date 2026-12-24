package com.aritxonly.bdfun.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import top.yukonga.miuix.kmp.squircle.addSquircleRect

/** 将底部圆角放到裁剪区域之外，顶部仍使用应用的连续曲率。 */
internal class TopContinuousCornerShape(private val radius: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = with(density) { radius.toPx() }
        return Outline.Generic(Path().apply {
            addSquircleRect(width = size.width, height = size.height + r * 2, cornerRadius = r)
        })
    }
}
