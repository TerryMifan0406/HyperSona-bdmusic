package com.aritxonly.bdfun.feature.home.presentation

import androidx.compose.runtime.Immutable
import com.aritxonly.bdfun.core.domain.DefaultHomeLargeAutoPlayQuality

/**
 * 首页大卡自动播放的展示投影。
 *
 * 业务判断（滚到中间、延迟多久）在页面作用域完成；卡片只读 [playing]，
 * 所以选中项变化时只有旧/新两张卡会重组，不会带着整张网格一起失效。
 */
@Immutable
data class HomeLargeCardAutoPlay(
    val enabled: Boolean = false,
    val playing: Boolean = false,
    val muted: Boolean = true,
    val quality: Int = DefaultHomeLargeAutoPlayQuality,
    val onToggleMuted: () -> Unit = {},
)
