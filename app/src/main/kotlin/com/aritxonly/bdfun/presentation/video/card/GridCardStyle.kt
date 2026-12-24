package com.aritxonly.bdfun.ui

import androidx.compose.runtime.staticCompositionLocalOf

/** 热门区小卡片与普通网格卡的差异；不传时完全保持原样。 */
internal data class GridCardStyle(
    val textScale: Float = 1f,
    val metricsScale: Float = 1f,
    val showDanmaku: Boolean = true,
)

internal val LocalGridCardStyle = staticCompositionLocalOf { GridCardStyle() }
