package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.model.video.Quality
import com.aritxonly.bdfun.core.model.video.VideoDetail
import com.aritxonly.bdfun.core.model.video.VideoItem

/**
 * 判断竖屏视频用的画面宽高比（宽/高）。
 *
 * 按可信度依次取：当前清晰度（播放源已返回）→ 详情接口的 dimension → 入口快照带入的 dimension。
 * 入口快照在进入详情页的第一帧就可用，避免竖屏视频先按 16:9 排成横屏、加载完才跳成竖屏。
 */
fun resolveVideoAspectRatio(quality: Quality?, detail: VideoDetail?, video: VideoItem?): Float? {
    quality?.let { aspectRatioOf(it.width, it.height) }?.let { return it }
    detail?.let { aspectRatioOf(it.videoWidth, it.videoHeight) }?.let { return it }
    video?.let { aspectRatioOf(it.videoWidth, it.videoHeight) }?.let { return it }
    return null
}

/** 与半屏窗口判断竖屏视频的区间保持一致（正方形仍按横屏处理）。 */
fun isPortraitAspectRatio(aspectRatio: Float?): Boolean =
    aspectRatio != null && aspectRatio in 0.05f..0.999f

internal fun aspectRatioOf(width: Int, height: Int): Float? =
    if (width > 0 && height > 0) width.toFloat() / height.toFloat() else null
