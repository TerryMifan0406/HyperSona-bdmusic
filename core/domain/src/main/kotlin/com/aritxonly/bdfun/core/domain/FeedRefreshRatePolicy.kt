package com.aritxonly.bdfun.core.domain

/**
 * 信息流窗口固定请求的刷新率。
 *
 * 「信息流帧率」设置项已移除：主界面始终请求 120Hz，60Hz 设备由系统自行降级；
 * 静止降帧/播放帧率由「智能刷新率」（Android 15+）单独处理。
 */
const val DEFAULT_FEED_REFRESH_RATE = 120
