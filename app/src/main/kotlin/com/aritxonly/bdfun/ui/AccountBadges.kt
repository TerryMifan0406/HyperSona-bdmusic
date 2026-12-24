package com.aritxonly.bdfun.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.BrandPink
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.PI
import kotlin.math.sin

/** 个人空间与「我的」页共用的大会员胶囊：粉底白字，非会员为灰色。 */
@Composable
internal fun AccountVipBadge(text: String, active: Boolean = true, modifier: Modifier = Modifier) {
    val colors = MiuixTheme.colorScheme
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(if (active) BrandPink else colors.onBackground.copy(alpha = 0.10f))
            .padding(horizontal = 5.dp, vertical = 1.dp),
    ) {
        Text(
            text = text,
            color = if (active) Color.White else colors.onBackgroundVariant,
            fontSize = 8.5.sp,
            lineHeight = 11.sp,
            maxLines = 1,
        )
    }
}

/**
 * 头像右侧的弧线 + 小圆点点缀。
 *
 * 所有尺寸按头像外径等比缩放，个人空间（96dp）和「我的」页（76dp）共用同一份绘制，
 * 不需要再维护两套 dp 常量。调用方负责头像圆环和头像本体，这里只画点缀。
 */
@Composable
internal fun BoxScope.AvatarAccent(outerSize: Dp, liveProgress: State<Float>? = null) {
    val accent = MiuixTheme.colorScheme.primary
    val color = accent.copy(alpha = 0.45f)
    Canvas(Modifier.align(Alignment.Center).size(outerSize - 2.dp)) {
        // 弧线在约 35° 处被小圆点断开，两段都用圆角收尾；角度不随尺寸变化。
        val diameter = outerSize.toPx()
        val stroke = diameter * 0.03125f
        drawArc(
            color = color,
            startAngle = -90f,
            sweepAngle = 115f,
            useCenter = false,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        drawArc(
            color = color,
            startAngle = 45f,
            sweepAngle = 15f,
            useCenter = false,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        val progress = liveProgress?.value
        val dotBeat = if (progress == null) 0f else {
            val t = ((progress - 0.49f) / 0.24f).coerceIn(0f, 1f)
            sin(PI * t).toFloat().coerceAtLeast(0f)
        }
        drawCircle(
            color = accent.copy(alpha = 0.45f + 0.55f * dotBeat),
            radius = diameter * (0.04165f + 0.012f * dotBeat),
            center = center + Offset(diameter * 0.401f, diameter * 0.281f),
        )
        if (progress != null) {
            // 亮段走完长弧后点亮圆点，再接到短弧。三段稍有重叠，接力时不会断帧。
            drawAccentSweep(accent, -90f, 115f, 40f, stroke, progress / 0.62f)
            drawAccentSweep(accent, 45f, 15f, 8f, stroke, (progress - 0.61f) / 0.22f)
        }
    }
}

private fun DrawScope.drawAccentSweep(
    color: Color, start: Float, sweep: Float, tail: Float, stroke: Float, progress: Float,
) {
    if (progress <= 0f || progress >= 1f) return
    val distance = progress * (sweep + tail)
    val head = distance.coerceAtMost(sweep)
    val fade = (distance / tail).coerceAtMost(1f) * ((sweep + tail - distance) / tail).coerceAtMost(1f)
    for (index in 0..2) {
        val from = (distance - tail * (1f - index / 3f)).coerceAtLeast(0f)
        if (from < head) {
            drawArc(
                color = color.copy(alpha = fade * (0.32f + index * 0.2f)),
                startAngle = start + from,
                sweepAngle = head - from,
                useCenter = false,
                style = Stroke(stroke * 1.2f, cap = StrokeCap.Round),
            )
        }
    }
}
