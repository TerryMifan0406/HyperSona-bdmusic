package com.aritxonly.bdfun.feature.message.application

import com.aritxonly.bdfun.core.model.message.MessageItem
import java.net.URLDecoder

internal sealed interface MessageOpenTarget {
    data class Feed(
        val id: String?, val rootRpid: Long, val targetRpid: Long, val albumId: String? = null,
    ) : MessageOpenTarget
    data object MissingVideo : MessageOpenTarget
    data class Video(val rootRpid: Long, val targetRpid: Long) : MessageOpenTarget
}

internal fun messageOpenTarget(item: MessageItem, kind: MessageFeedKind): MessageOpenTarget {
    val looksLikeVideo = item.aid in 1L..9_999_999_999L
    val comment = messageCommentLink(item.nativeUri)
    val dynamicId = messageDynamicLinkId(item.nativeUri, comment)
    val albumId = albumPath.find(item.nativeUri)?.groupValues?.get(1)
        ?: comment?.id?.takeIf { dynamicId == null && comment.type == 11 }
    val feedBusiness = item.businessId != 0 && item.businessId != 1
    val focus = if (kind == MessageFeedKind.Like) {
        item.targetRpid.takeIf { it > 0L } ?: item.sourceRpid
    } else {
        item.targetRpid.takeIf { it > 0L }
            ?: item.sourceRpid.takeIf { it > 0L }
            ?: item.rootRpid
    }
    val root = item.rootRpid.takeIf { it > 0L }
        ?: item.targetRpid.takeIf { it > 0L }
        ?: focus
    // 动态评论的 subject_id 只在类型 17 下就是动态 ID；相簿或专栏要靠跳转链接。
    val commentType = comment?.type ?: item.businessId
    if (dynamicId != null || albumId != null || commentType in setOf(11, 12, 17)) {
        val id = dynamicId ?: item.aid.takeIf { commentType == 17 && it > 0 }?.toString()
        return MessageOpenTarget.Feed(id, root, focus.takeIf { it > 0 } ?: root, albumId)
    }
    if (feedBusiness && !looksLikeVideo) {
        return MessageOpenTarget.Feed(item.aid.takeIf { it > Int.MAX_VALUE }?.toString(), root, focus)
    }
    if (item.aid <= 0L && item.bvid.isBlank()) return MessageOpenTarget.MissingVideo
    return MessageOpenTarget.Video(root, focus)
}

/** 通知有时把稿件和评论标识包在客户端路由中。 */
internal fun normalizeMessageLink(item: MessageItem): MessageItem {
    val uri = item.nativeUri.trim()
    val comment = messageCommentLink(uri)
    val aid = comment?.id?.takeIf { comment.type == 1 }?.toLongOrNull()
    val videoId = videoPath.find(uri)?.groupValues?.drop(1)?.firstOrNull(String::isNotBlank)
    val nativeAid = aid ?: videoId?.let { id ->
        (if (id.startsWith("av", ignoreCase = true)) id.drop(2) else id).toLongOrNull()
    }
    val nativeBvid = videoId?.takeIf { it.startsWith("BV", ignoreCase = true) }
        ?.let { "BV" + it.drop(2) }
    val root = comment?.root ?: numericMessageParameter(uri, "comment_root_id")
    val anchor = comment?.anchor ?: numericMessageParameter(uri, "comment_secondary_id")
    val dynamicComment = comment?.type in setOf(11, 12, 17) || dynamicPath.containsMatchIn(uri) ||
        albumPath.containsMatchIn(uri)
    return item.copy(navigation = item.navigation.copy(
        aid = nativeAid ?: item.aid,
        bvid = nativeBvid ?: if (nativeAid != null && nativeAid != item.aid) "" else item.bvid,
        businessId = if (nativeAid != null || nativeBvid != null) 1 else comment?.type ?: item.businessId,
        nativeUri = uri,
        rootRpid = root ?: item.rootRpid,
        targetRpid = anchor ?: root?.takeIf { dynamicComment } ?: item.targetRpid,
    ))
}

private val videoPath = Regex(
    "^(?:bilibili://video/(BV[0-9A-Za-z]{10}|(?:av)?[0-9]+)|https?://(?:(?:www|m)\\.)?bilibili\\.com/video/(BV[0-9A-Za-z]{10}|av[0-9]+))(?=[/?#]|$)",
    RegexOption.IGNORE_CASE,
)

private val commentPath = Regex(
    "^bilibili://comment/(?:detail|msg_fold)/([0-9]+)/([0-9]+)/([0-9]+)(?=[/?#]|$)",
    RegexOption.IGNORE_CASE,
)

private val h5CommentPath = Regex(
    "^https?://(?:(?:www|m)\\.)?bilibili\\.com/h5/comment/sub/?(?=[?#]|$)",
    RegexOption.IGNORE_CASE,
)

private data class MessageCommentLink(val type: Int, val id: String, val root: Long?, val anchor: Long?)

private fun messageCommentLink(uri: String): MessageCommentLink? {
    commentPath.find(uri)?.destructured?.let { (type, oid, root) ->
        return MessageCommentLink(
            type.toIntOrNull() ?: return null, oid,
            root.toLongOrNull()?.takeIf { it > 0 },
            numericMessageParameter(uri, "anchor"),
        )
    }
    if (!h5CommentPath.containsMatchIn(uri)) return null
    return MessageCommentLink(
        messageParameter(uri, "pageType")?.toIntOrNull() ?: return null,
        numericMessageParameter(uri, "oid")?.toString() ?: return null,
        numericMessageParameter(uri, "root"),
        numericMessageParameter(uri, "comment_secondary_id"),
    )
}

private fun messageParameter(link: String, key: String): String? {
    val raw = link.substringBefore('#').substringAfter('?', "").split('&')
        .firstOrNull { it.substringBefore('=') == key }
        ?.substringAfter('=', "") ?: return null
    return try {
        URLDecoder.decode(raw, Charsets.UTF_8.name())
    } catch (_: IllegalArgumentException) {
        null
    }
}

private fun numericMessageParameter(link: String, key: String): Long? =
    messageParameter(link, key)?.toLongOrNull()?.takeIf { it > 0L }

private val dynamicPath = Regex(
    "^(?:bilibili://(?:dynamic|opus|following)/(?:detail/)?|https?://(?:(?:www\\.|m\\.)?bilibili\\.com/opus/|t\\.bilibili\\.com/))([0-9]+)(?=[/?#]|$)",
    RegexOption.IGNORE_CASE,
)

private val albumPath = Regex("^bilibili://album/([0-9]+)(?=[/?#]|$)", RegexOption.IGNORE_CASE)

private fun messageDynamicLinkId(link: String, comment: MessageCommentLink?): String? {
    dynamicPath.find(link)?.groupValues?.get(1)?.let { return it }
    if (comment != null) {
        if (comment.type == 17) return comment.id
        if (comment.type == 11 || comment.type == 12) {
            // PiliPlus 的折叠评论用 enterUri 保存动态 ID，外层 oid 是相簿或文章 ID。
            if (comment.type == 12 && h5CommentPath.containsMatchIn(link)) return comment.id
            return messageParameter(link, "enterUri")?.let { dynamicPath.find(it)?.groupValues?.get(1) }
        }
        return null
    }
    return numericMessageParameter(link, "dynamic_id")?.toString() ?: numericMessageParameter(link, "oid")
        ?.takeIf { (messageParameter(link, "type") ?: messageParameter(link, "comment_type")) == "17" }
        ?.toString()
}
