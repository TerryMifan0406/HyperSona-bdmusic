package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable

/**
 * 大卡自动播放的内嵌画面与静音入口。
 *
 * 打包成一个参数：`VideoLargeCard` 原本已经接近尺寸审计的参数上限，
 * 再摊开 media / muted / onToggleMute 三项会直接超标。
 */
@Immutable
class LargeCardAutoPlayUi(
    /** 正在播放时的内嵌画面；只画在封面之上、压暗与信息层之下。 */
    val media: (@Composable BoxScope.() -> Unit)? = null,
    val muted: Boolean = true,
    /** 静音切换入口；null 表示这张卡没有在播放，不显示喇叭。 */
    val onToggleMute: (() -> Unit)? = null,
)
