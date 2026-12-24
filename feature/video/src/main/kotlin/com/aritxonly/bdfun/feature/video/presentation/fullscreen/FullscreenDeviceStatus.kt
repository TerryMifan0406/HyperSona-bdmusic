package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.teakui.icons.AppGlyph
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.glass.*

/**
 * 全屏顶栏右侧的网络与电量。
 *
 * 只占一行 20dp，字号 11sp：横屏标题是 `weight(1f)`，再宽就会把标题挤成省略号。
 * 状态由 app 侧订阅系统广播/回调后以 [FullscreenDeviceStatus] 传入，这里不碰 Android 服务。
 */
@Composable
internal fun FullscreenDeviceStatusBadge(status: FullscreenDeviceStatus, modifier: Modifier = Modifier) {
    if (status.network == null && status.batteryPercent < 0) return
    val tint = Color.White.copy(alpha = 0.92f)
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        status.network?.let { network ->
            QualityBadge(
                text = when (network) {
                    FullscreenNetwork.WiFi -> "WiFi"
                    FullscreenNetwork.Cellular -> "移动网络"
                },
                // 比画质角标大 10%：7sp → 7.7sp，行高同比。
                fontSize = 7.7.sp,
                lineHeight = 8.8.sp,
            )
        }
        if (status.batteryPercent >= 0) {
            AppGlyph(
                icon = batteryIcon(status.batteryPercent, status.charging),
                tint = tint,
                size = 16.5.dp,
            )
        }
    }
}

/** 图标集按 10% 一档提供；向下取档，99% 不会画成满电，0~9% 落到 Battery10。 */
private fun batteryIcon(percent: Int, charging: Boolean): ImageVector {
    val level = ((percent / 10).coerceIn(1, 10)) * 10
    return when (level) {
        10 -> if (charging) MiuixIcons.Glass.Battery10Charging else MiuixIcons.Glass.Battery10
        20 -> if (charging) MiuixIcons.Glass.Battery20Charging else MiuixIcons.Glass.Battery20
        30 -> if (charging) MiuixIcons.Glass.Battery30Charging else MiuixIcons.Glass.Battery30
        40 -> if (charging) MiuixIcons.Glass.Battery40Charging else MiuixIcons.Glass.Battery40
        50 -> if (charging) MiuixIcons.Glass.Battery50Charging else MiuixIcons.Glass.Battery50
        60 -> if (charging) MiuixIcons.Glass.Battery60Charging else MiuixIcons.Glass.Battery60
        70 -> if (charging) MiuixIcons.Glass.Battery70Charging else MiuixIcons.Glass.Battery70
        80 -> if (charging) MiuixIcons.Glass.Battery80Charging else MiuixIcons.Glass.Battery80
        90 -> if (charging) MiuixIcons.Glass.Battery90Charging else MiuixIcons.Glass.Battery90
        // 图标集里 100% 的充电档命名是 Battery1000Charging（不是 Battery100Charging）。
        else -> if (charging) MiuixIcons.Glass.Battery1000Charging else MiuixIcons.Glass.Battery100
    }
}
