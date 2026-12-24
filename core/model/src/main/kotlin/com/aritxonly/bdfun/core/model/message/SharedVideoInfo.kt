package com.aritxonly.bdfun.core.model.message

/** 站内视频卡片与旧版私信文本共用的分享快照。 */
data class SharedVideoInfo(
    val bvid: String, val title: String, val cover: String,
    val play: Long, val danmaku: Long, val desc: String,
    val aid: Long = 0L, val epId: Long = 0L, val author: String = "",
)
