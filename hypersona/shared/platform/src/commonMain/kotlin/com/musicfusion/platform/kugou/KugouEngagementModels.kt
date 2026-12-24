package com.musicfusion.platform.kugou

class KugouPersonalFmRequest(
    val mode: String = "normal",
    val songPoolId: Int = 0,
    val action: String = "play",
    val hash: String? = null,
    val songId: String? = null,
    val curMark: String? = null,
    val playtimeSeconds: Int? = null,
    val isOverplay: Boolean = false,
    val remainSongCount: Int = 0,
    val vipType: Int? = null
) {
    fun safeString(): String =
        "KugouPersonalFmRequest(mode=$mode,pool=$songPoolId,action=$action)"

    override fun toString(): String = safeString()
}

class KugouCommentPage(
    val comments: List<KugouComment>,
    val hotComments: List<KugouComment>,
    val total: Int,
    val childrenId: String?
) {
    fun safeString(): String =
        "KugouCommentPage(comments=${comments.size},hot=${hotComments.size},total=$total)"

    override fun toString(): String = safeString()
}

class KugouComment(
    val id: String,
    val username: String,
    val avatarUrl: String?,
    val content: String,
    val createdSeconds: Long?,
    val likes: Int,
    val replies: Int,
    val isHot: Boolean = false,
    val isArtist: Boolean = false,
    val userId: String? = null,
    val specialId: String? = null,
    val topCommentId: String? = null,
    val mixSongId: String? = null,
    val code: String? = null,
) {
    fun safeString(): String =
        "KugouComment(idLength=${id.length},contentLength=${content.length},likes=$likes)"

    override fun toString(): String = safeString()
}

class KugouCommentPostRequest(
    val content: String,
    val mixSongId: String,
    val songTitle: String,
    val specialId: String? = null,
    val title: String? = null,
) {
    fun safeString(): String =
        "KugouCommentPostRequest(contentLength=${content.length},hasSpecialId=${!specialId.isNullOrBlank()})"

    override fun toString(): String = safeString()
}

class KugouCommentReplyRequest(
    val content: String,
    val mixSongId: String,
    val songTitle: String,
    val specialId: String? = null,
    val topCommentId: String,
    val replyCommentId: String? = null,
    val replyUserName: String = "",
    val replyContent: String = "",
) {
    fun safeString(): String =
        "KugouCommentReplyRequest(contentLength=${content.length},nested=${!replyCommentId.isNullOrBlank()})"

    override fun toString(): String = safeString()
}

class KugouCommentDeleteRequest(
    val commentId: String,
    val mixSongId: String,
    val specialId: String? = null,
    val topCommentId: String? = null,
) {
    fun safeString(): String =
        "KugouCommentDeleteRequest(commentIdLength=${commentId.length},hasTop=${!topCommentId.isNullOrBlank()})"

    override fun toString(): String = safeString()
}

class KugouCommentWriteReceipt(
    val verificationEventId: String? = null,
) {
    val needsVerification: Boolean get() = !verificationEventId.isNullOrBlank()

    fun safeString(): String =
        "KugouCommentWriteReceipt(needsVerification=$needsVerification)"

    override fun toString(): String = safeString()
}
