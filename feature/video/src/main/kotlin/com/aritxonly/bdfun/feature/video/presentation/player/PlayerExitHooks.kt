package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.application.PlaybackController

/** 设置在退出事件中读取；原生交接继续由app捕获当前页面Context装配。 */
class PlayerExitHooks(
    val resumePlayback: () -> Boolean,
    /** 退出视频页后是否继续播放（开始页/设置页共用的那一个开关）。 */
    val continueAfterVideoExit: () -> Boolean,
    val shouldHandOff: () -> Boolean,
    val adopt: (PlaybackController) -> Unit,
    val cancelHandOff: () -> Unit,
)
