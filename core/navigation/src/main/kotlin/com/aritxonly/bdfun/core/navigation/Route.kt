package com.aritxonly.bdfun.core.navigation

import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.core.model.feed.FeedItem

sealed interface Route {
    data class MessageInbox(val pageType: Int, val title: String) : Route
    data class MessageTools(val kind: String, val id: String = "", val type: Int = 0, val count: Int = 0,
        val navigation: com.aritxonly.bdfun.core.model.message.MessageNavigation = com.aritxonly.bdfun.core.model.message.MessageNavigation()) : Route
    data class Video(
        val bvid: String, val aid: Long = 0, val snapshot: VideoItem? = null,
        val fromVideoPage: Boolean = false,
        val commentRoot: Long = 0, val commentTarget: Long = 0, val seekMs: Long = 0,
        /** PGC 入口：ep_id 决定播放源与评论区身份；普通稿件为 0。 */
        val epId: Long = 0, val seasonId: Long = 0,
    ) : Route
    data class Space(val mid: Long, val submissions: Boolean = false) : Route
    data class Feed(
        val id: String, val snapshot: FeedItem? = null,
        /** 动态评论定位：消息中心点「评论被点赞/回复」时要滚到对应楼并闪灰。 */
        val commentRoot: Long = 0, val commentTarget: Long = 0,
    ) : Route
    data class PrivateChat(
        val talkerId: Long, val sessionType: Int = 1, val name: String = "", val avatar: String = "",
        val unread: Int = 0, val maxSeqno: Long = 0,
    ) : Route
}
