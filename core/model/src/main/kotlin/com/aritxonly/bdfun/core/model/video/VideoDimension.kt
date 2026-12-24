package com.aritxonly.bdfun.core.model.video

/** 视频画面实际宽高（已按 rotate 归一化）；与播放清晰度无关，仅用于加载前判断横竖屏。 */
data class VideoDimension(val width: Int = 0, val height: Int = 0)
