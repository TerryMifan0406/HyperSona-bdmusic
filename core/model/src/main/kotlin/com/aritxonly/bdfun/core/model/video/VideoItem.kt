package com.aritxonly.bdfun.core.model.video

data class VideoItem(
    val bvid: String,
    val aid: Long,
    val title: String,
    val cover: String,
    val ownerName: String,
    val ownerFace: String,
    val ownerMid: Long,
    val play: Long,
    val danmaku: Long,
    val duration: Int,
    val pubdate: Long,
    val extras: VideoItemExtras = VideoItemExtras(),
) {
    val cid get() = extras.cid
    val reason get() = extras.reason
    val isFollowed get() = extras.isFollowed
    val startPositionMs get() = extras.startPositionMs
    val categoryName get() = extras.categoryName
    val recommendationTrackId get() = extras.recommendationTrackId
    val appRecommendation get() = extras.appRecommendation
    val recommendationEpisodeId get() = extras.recommendationEpisodeId
    val dislikeReasons get() = extras.dislikeReasons
    val isCharge get() = extras.isCharge
    val videoWidth get() = extras.videoDimension.width
    val videoHeight get() = extras.videoDimension.height
}

/** 列表来源/跳转与推荐扩展；不改变各字段的存储键与默认值。 */
data class VideoItemExtras(
    val cid: Long = 0L,
    val reason: String = "",
    val isFollowed: Boolean = false,
    /** 从「我的评论与弹幕」等入口跳转时，进入视频后直接定位到这个时间点。 */
    val startPositionMs: Long = 0L,
    /** 预览交接使用显式定位，优先于续播设置和历史记录。 */
    val startPositionIsExplicit: Boolean = false,
    val categoryName: String = "",
    val recommendationTrackId: String = "",
    val appRecommendation: Boolean = false,
    val dislikeReasons: List<RecommendationReason> = emptyList(),
    /** 包月充电专属视频：列表封面显示黄色「充电」标识。 */
    val isCharge: Boolean = false,
    /** 首页 App 推荐的番剧卡片以剧集 ID 打开。 */
    val recommendationEpisodeId: Long = 0L,
    /** 列表接口下发的画面宽高（已按 rotate 归一化）；缺失为 0，进详情页可先按它排竖屏布局。 */
    val videoDimension: VideoDimension = VideoDimension(),
)
