package com.aritxonly.bdfun.feature.comment.application

import com.aritxonly.bdfun.core.model.comment.CommentExtras
import com.aritxonly.bdfun.core.model.comment.CommentItem
import com.aritxonly.bdfun.core.model.comment.CommentMention
import com.aritxonly.bdfun.core.model.user.UserProfile

/**
 * 本地乐观评论/回复的唯一构造点。
 *
 * 主评论区和楼中楼在发送成功后都要先显示一条本地条目；字段一旦两边各写一份，
 * 迟早会出现头像、父级或 rpid 兜底规则不一致，所以统一放在这里。
 */
internal fun localCommentItem(
    rpid: Long,
    text: String,
    profile: UserProfile?,
    oid: Long,
    root: Long,
    parent: Long,
    nowMs: Long,
    /** 回复楼里某人时，本地条目也要带上提及，否则刚发出去的 @ 点不开。 */
    mentions: List<CommentMention> = emptyList(),
): CommentItem = CommentItem(
    rpid = if (rpid > 0) rpid else nowMs,
    uname = profile?.name ?: "我",
    avatar = profile?.face.orEmpty(),
    message = text,
    like = 0,
    ctime = nowMs / 1000,
    level = profile?.level ?: 0,
    replyCount = 0,
    isUp = false,
    isTop = false,
    extras = CommentExtras(
        mid = profile?.mid ?: 0L,
        oid = oid,
        root = root,
        parent = parent,
        mentions = mentions,
    ),
)

/** 本地回复追加在已有预览之后，重复 rpid 只显示一次。 */
internal fun mergePreviewReplies(
    server: List<CommentItem>,
    local: List<CommentItem>,
): List<CommentItem> = (server + local).distinctBy { it.rpid }
