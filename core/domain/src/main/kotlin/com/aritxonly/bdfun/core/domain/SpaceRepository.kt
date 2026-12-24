package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.model.user.*
import com.aritxonly.bdfun.core.model.feed.FeedPage
import com.aritxonly.bdfun.core.model.video.VideoItem

interface SpaceRepository {
    suspend fun searchVideos(mid: Long, keyword: String, page: Int): Outcome<List<VideoItem>>
    suspend fun block(mid: Long): Outcome<Boolean>
    suspend fun profile(mid: Long): Outcome<SpaceInfo>
    suspend fun seasons(mid: Long): Outcome<List<SpaceSeason>>
    suspend fun dynamics(mid: Long, offset: String): Outcome<FeedPage>
    /** 给空间页里的动态点赞/取消赞，和首页动态走同一个接口。 */
    suspend fun likeFeed(id: String, liked: Boolean): Outcome<Boolean>
    /** 举报空间页里的动态：菜单和首页动态共用一套，举报目标也走同一条接口。 */
    suspend fun reportDynamic(dynamicId: String, accusedMid: Long, reason: DynamicReportReason): Outcome<Unit>
    suspend fun relation(mid: Long): Outcome<Int?>
    suspend fun videos(mid: Long, page: Int, byPlay: Boolean = false): Outcome<List<VideoItem>>
    suspend fun articles(mid: Long, page: Int): Outcome<List<SpaceArticle>>
    suspend fun bangumi(mid: Long, page: Int): Outcome<List<SpaceBangumi>>
    suspend fun shop(mid: Long): Outcome<List<SpaceShopItem>>
    suspend fun collection(mid: Long, collection: SpaceSeason): Outcome<List<VideoItem>>
    suspend fun follow(mid: Long, followed: Boolean): Outcome<Boolean>
}
