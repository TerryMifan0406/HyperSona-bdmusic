package com.aritxonly.bdfun.core.domain

/**
 * 首页大卡自动播放的清晰度口径。
 *
 * 和动态页预览一样只提供三档（数值沿用 B 站 qn：480P/720P/1080P），
 * 上限固定 1080P，不暴露 4K/HDR，避免预览自动播放把流量拉满。
 */
val HomeLargeAutoPlayQualities = intArrayOf(32, 64, 80)

const val DefaultHomeLargeAutoPlayQuality = 64
