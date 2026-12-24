package com.musicfusion.platform.kugou

internal data class KugouCommentHttpSpec(
    val method: String,
    val params: LinkedHashMap<String, String>,
    val body: String? = null,
)

internal fun buildPersonalFmBody(
    clienttime: Long,
    identity: KugouQrClientIdentity,
    credential: KugouApiCredential?,
    request: KugouPersonalFmRequest,
): String {
    val paramsKey = KugouAndroidSignature.paramsKey(
        data = clienttime.toString(),
        appid = identity.pollAppId.toString(),
        clientver = identity.clientVer.toString(),
    )
    return buildString {
        append("{\"appid\":")
        append(identity.pollAppId)
        append(",\"clienttime\":")
        append(clienttime)
        append(",\"mid\":\"")
        append(jsonEscapeForKugou(credential?.mid ?: identity.machineId))
        append("\",\"action\":\"")
        append(jsonEscapeForKugou(request.action))
        append("\",\"recommend_source_locked\":0,\"song_pool_id\":")
        append(request.songPoolId.coerceAtLeast(0))
        append(",\"callerid\":0,\"m_type\":1,\"platform\":\"ios\",")
        append("\"area_code\":1,\"remain_songcnt\":")
        append(request.remainSongCount.coerceAtLeast(0))
        append(",\"clientver\":")
        append(identity.clientVer)
        append(",\"is_overplay\":")
        append(if (request.isOverplay) 1 else 0)
        append(",\"mode\":\"")
        append(jsonEscapeForKugou(request.mode))
        append("\",\"fakem\":\"ca981cfc583a4c37f28d2d49000013c16a0a\",")
        append("\"key\":\"")
        append(paramsKey)
        append("\"")
        credential?.userId?.takeIf { it.isNotBlank() && it != "0" }?.let {
            append(",\"userid\":\"")
            append(jsonEscapeForKugou(it))
            append("\",\"kguid\":\"")
            append(jsonEscapeForKugou(it))
            append("\"")
        }
        credential?.token?.takeIf { it.isNotBlank() }?.let {
            append(",\"token\":\"")
            append(jsonEscapeForKugou(it))
            append("\"")
        }
        request.vipType?.takeIf { it != 0 }?.let {
            append(",\"vip_type\":")
            append(it)
        }
        request.hash?.takeIf { it.isNotBlank() }?.let {
            append(",\"hash\":\"")
            append(jsonEscapeForKugou(it))
            append("\"")
        }
        request.songId?.takeIf { it.isNotBlank() }?.let {
            append(",\"songid\":\"")
            append(jsonEscapeForKugou(it))
            append("\"")
        }
        request.playtimeSeconds?.let {
            append(",\"playtime\":")
            append(it.coerceAtLeast(0))
        }
        request.curMark?.takeIf { it.isNotBlank() }?.let {
            append(",\"cur_mark\":\"")
            append(jsonEscapeForKugou(it))
            append("\"")
        }
        append("}")
    }
}

/**
 * Pure request contracts copied from md3Music `comment_send.rs`.
 * Write calls deliberately omit `signature`; only `key` is signed.
 */
internal object KugouCommentProtocol {
    const val APP_ID = "3116"
    const val CLIENT_VER = "11440"
    const val SONG_CODE = "fc4be23b4e972707f36b8a828a93ba8a"
    const val COMMENT_ROUTER = "m.comment.service.kugou.com"
    const val INDEX_PATH = "/index.php"
    const val VERSION = "6"

    fun send(
        clienttime: Long,
        credential: KugouApiCredential,
        content: String,
        childrenId: String,
        songTitle: String,
        mixSongId: String,
        title: String? = null,
    ): KugouCommentHttpSpec {
        val body = buildString {
            append("{\"data\":{\"content\":\"")
            append(jsonEscapeForKugou(content))
            append("\",\"album_audio_id\":\"")
            append(jsonEscapeForKugou(mixSongId))
            append("\"")
            title?.takeIf { it.isNotBlank() }?.let {
                append(",\"title\":\"")
                append(jsonEscapeForKugou(it))
                append("\"")
            }
            append(",\"images\":[]}}")
        }
        val key = KugouAndroidSignature.paramsKey(
            data = "$clienttime${credential.mid}$body",
            appid = APP_ID,
            clientver = CLIENT_VER,
        )
        val params = authParams(clienttime, credential, key).apply {
            put("r", "commentsv3/add")
            put("code", SONG_CODE)
            if (childrenId.isNotBlank()) put("childrenid", childrenId)
            if (songTitle.isNotBlank()) put("childrenname", songTitle)
        }
        return KugouCommentHttpSpec("POST", params, body)
    }

    fun reply(
        clienttime: Long,
        credential: KugouApiCredential,
        content: String,
        childrenId: String,
        songTitle: String,
        topCommentId: String,
        replyCommentId: String?,
        replyUserName: String,
        replyContent: String,
    ): KugouCommentHttpSpec {
        val pid = replyCommentId?.takeIf { it.isNotBlank() } ?: "0"
        val key = KugouAndroidSignature.paramsKey(
            data = "$clienttime${credential.mid}",
            appid = APP_ID,
            clientver = CLIENT_VER,
        )
        val params = authParams(clienttime, credential, key).apply {
            put("r", "commentsv2/reply")
            put("code", SONG_CODE)
            if (childrenId.isNotBlank()) put("childrenid", childrenId)
            if (songTitle.isNotBlank()) put("childrenname", songTitle)
            put("content", withCommentQuote(content, replyUserName, replyContent))
            put("tid", topCommentId)
            put("is_t", if (pid == "0") "1" else "0")
            put("pid", pid)
        }
        return KugouCommentHttpSpec("POST", params)
    }

    fun delete(
        clienttime: Long,
        credential: KugouApiCredential,
        commentId: String,
        childrenId: String,
        topCommentId: String?,
    ): KugouCommentHttpSpec {
        val key = KugouAndroidSignature.paramsKey(
            data = "$clienttime${credential.mid}",
            appid = APP_ID,
            clientver = CLIENT_VER,
        )
        val params = authParams(clienttime, credential, key).apply {
            put("r", "commentsv2/delcomment")
            put("code", SONG_CODE)
            if (childrenId.isNotBlank()) put("childrenid", childrenId)
            put("cid", commentId)
            topCommentId?.takeIf { it.isNotBlank() }?.let { put("tid", it) }
        }
        return KugouCommentHttpSpec("GET", params)
    }

    fun withCommentQuote(content: String, userName: String, replyContent: String): String {
        if (userName.isBlank() || replyContent.isBlank() || content.contains("//@")) {
            return content
        }
        return "$content//@$userName:$replyContent"
    }

    fun stripReplyQuote(content: String): String {
        val index = content.lastIndexOf("//@")
        return if (index > 0) content.substring(0, index) else content
    }

    private fun authParams(
        clienttime: Long,
        credential: KugouApiCredential,
        key: String,
    ): LinkedHashMap<String, String> = linkedMapOf(
        "kugouid" to credential.userId,
        "ver" to VERSION,
        "clienttoken" to credential.token,
        "appid" to APP_ID,
        "clientver" to CLIENT_VER,
        "mid" to credential.mid,
        "clienttime" to clienttime.toString(),
        "key" to key,
        "uuid" to "-",
        "dfid" to credential.dfid,
    ).apply {
        if (credential.token.isBlank()) remove("clienttoken")
    }
}

internal fun jsonEscapeForKugou(value: String): String = buildString {
    for (ch in value) {
        when (ch) {
            '\\' -> append("\\\\")
            '"' -> append("\\\"")
            '\b' -> append("\\b")
            '\u000C' -> append("\\f")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> {
                if (ch.code < 0x20) {
                    append("\\u")
                    append(ch.code.toString(16).padStart(4, '0'))
                } else {
                    append(ch)
                }
            }
        }
    }
}
