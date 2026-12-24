package com.aritxonly.bdfun.infra.bili

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val liveSendBase = "https://api.live.bilibili.com"

/**
 * 直播弹幕发送（和 PiliPlus 同一套网页端参数）。
 *
 * 表单里除消息本身，还必须带 csrf / csrf_token 和 web_location；接口按 WBI 校验。
 * 失败把服务端 message 原样抛出，页面只负责 toast，不再猜含义。
 */
internal suspend fun BiliApiContext.sendLiveDanmaku(roomId: Long, text: String): Unit =
    withContext(Dispatchers.IO) {
        if (!isLoggedIn) throw BiliException(-101, "请先登录")
        val token = csrf
        if (token.isBlank()) throw BiliException(-101, "登录状态已失效，请重新登录")
        val nowSec = System.currentTimeMillis() / 1000L
        val root = rawRequest(
            "/msg/send",
            mapOf(
                "bubble" to "0",
                "msg" to text,
                "color" to "16777215",
                "mode" to "1",
                "room_type" to "0",
                "jumpfrom" to "0",
                "reply_mid" to "0",
                "reply_attr" to "0",
                "replay_dmid" to "",
                "statistics" to "{\"appId\":100,\"platform\":5}",
                "reply_type" to "0",
                "reply_uname" to "",
                "fontsize" to "25",
                "rnd" to nowSec.toString(),
                "roomid" to roomId.toString(),
                "csrf" to token,
                "csrf_token" to token,
                "web_location" to "444.8",
            ),
            signed = true,
            base = liveSendBase,
            method = "POST",
            referer = "https://live.bilibili.com/$roomId",
            tolerateEmptyBody = false,
        )
        val code = root.optInt("code", 0)
        if (code != 0) throw BiliException(code, apiMessage(code, root.optString("message")))
    }

/** PiliPlus 使用 WBI 签名表单提交点赞次数。 */
internal suspend fun BiliApiContext.likeLiveRoom(roomId: Long, anchorId: Long, count: Int) = withContext(Dispatchers.IO) {
    if (!isLoggedIn || csrf.isBlank() || mid <= 0) throw BiliException(-101, "请先登录")
    val params = mutableMapOf("click_time" to count.toString(), "room_id" to roomId.toString(), "uid" to mid.toString(),
        "web_location" to "444.8", "csrf" to csrf)
    if (anchorId > 0) params["anchor_id"] = anchorId.toString()
    val root = rawRequest("/xlive/app-ucenter/v1/like_info_v3/like/likeReportV3", params,
        signed = true, base = liveSendBase, method = "POST", referer = "https://live.bilibili.com/$roomId",
        tolerateEmptyBody = false)
    val code = root.optInt("code", 0)
    if (code != 0) throw BiliException(code, apiMessage(code, root.optString("message")))
}

internal suspend fun BiliApiContext.liveSuperChats(roomId: Long): List<com.aritxonly.bdfun.core.model.live.LiveChatMessage> {
    val root = rawRequest("/av/v1/SuperChat/getMessageList", mapOf("room_id" to roomId.toString()), base = liveSendBase)
    val code = root.optInt("code", 0)
    if (code != 0) throw BiliException(code, apiMessage(code, root.optString("message")))
    val list = root.optJSONObject("data")?.optJSONArray("list") ?: return emptyList()
    val decoder = com.aritxonly.bdfun.infra.bili.mapper.BiliLiveMessageDecoder()
    return (0 until list.length()).mapNotNull { index ->
        val data = list.optJSONObject(index) ?: return@mapNotNull null
        decoder.decode(org.json.JSONObject().put("cmd", "SUPER_CHAT_MESSAGE").put("data", data).toString(), -(index + 1L))
    }
}
