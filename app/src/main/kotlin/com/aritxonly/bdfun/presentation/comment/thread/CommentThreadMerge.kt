package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.model.comment.CommentItem

/**
 * 楼中楼展示顺序：服务端回复保持原顺序，本地刚发出的回复插到它回复的那条下面。
 * 回复根评论时父级不在回复列表里，追加到列表末尾。
 */
internal fun mergeThreadReplies(
    server: List<CommentItem>,
    local: List<CommentItem>,
    deleted: Set<Long>,
): List<CommentItem> {
    if (local.isEmpty()) return if (deleted.isEmpty()) server else server.filterNot { it.rpid in deleted }
    val localIds = local.mapTo(HashSet()) { it.rpid }
    val merged = server.filterNot { it.rpid in deleted || it.rpid in localIds }.toMutableList()
    local.filterNot { it.rpid in deleted }.forEach { reply ->
        if (merged.any { it.rpid == reply.rpid }) return@forEach
        val parentIndex = merged.indexOfFirst { it.rpid == reply.parent }
        if (parentIndex >= 0) merged.add(parentIndex + 1, reply) else merged.add(reply)
    }
    return merged
}

/** 接口按时间返回，热度仅对目前加载的回复按点赞数排序。 */
internal fun orderThreadReplies(server: List<CommentItem>, sortHot: Boolean): List<CommentItem> =
    if (sortHot) server.sortedByDescending { it.like } else server

internal fun threadListKeys(replies: List<CommentItem>): List<Any> =
    listOf("thread-op", "thread-head") + replies.map { it.rpid }

/** 回复根楼要定位到末尾；回复楼内评论保留用户当前视口。 */
internal fun shouldScrollToLocalThreadReply(reply: CommentItem, root: Long): Boolean =
    reply.parent == 0L || reply.parent == root
