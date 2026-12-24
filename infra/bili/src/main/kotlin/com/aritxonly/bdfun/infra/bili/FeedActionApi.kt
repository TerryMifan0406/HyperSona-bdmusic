package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.infra.bili.BILI_API as API
import com.aritxonly.bdfun.infra.bili.BILI_UA as UA
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

internal suspend fun BiliApiContext.favoriteDynamic(id: String, saved: Boolean) {
    val entity = JSONObject().put("object_id_str", id).put("type", JSONObject().put("biz", 2))
    postFeedAction(
        "/x/community/cosmo/interface/simple_action",
        JSONObject().put("entity", entity).put("action", if (saved) 3 else 4),
    )
}

internal suspend fun BiliApiContext.repostDynamic(id: String, message: String) {
    val contents = JSONArray().put(
        JSONObject().put("raw_text", message.ifBlank { "转发动态" }).put("type", 1).put("biz_id", ""),
    )
    val dynamic = JSONObject()
        .put("content", JSONObject().put("contents", contents))
        .put("scene", 4)
        .put("upload_id", "${mid}_${System.currentTimeMillis() / 1000}_${Random.nextInt(1000, 10000)}")
        .put("meta", JSONObject().put("app_meta", JSONObject().put("from", "create.dynamic.web").put("mobi_app", "web")))
    postFeedAction(
        "/x/dynamic/feed/create/dyn",
        JSONObject().put("dyn_req", dynamic).put("web_repost_src", JSONObject().put("dyn_id_str", id)),
        mapOf(
            "platform" to "web",
            "x-bili-device-req-json" to """{"platform":"web","device":"pc"}""",
            "x-bili-web-req-json" to """{"spm_id":"333.999"}""",
        ),
    )
}

private suspend fun BiliApiContext.postFeedAction(
    path: String,
    body: JSONObject,
    params: Map<String, String> = emptyMap(),
) = withContext(Dispatchers.IO) {
    if (csrf.isBlank()) throw BiliException(-101, "请先登录")
    ensureBuvid()
    val url = "$API$path".toHttpUrl().newBuilder().addQueryParameter("csrf", csrf).apply {
        params.forEach { (key, value) -> addQueryParameter(key, value) }
    }.build()
    val request = Request.Builder()
        .url(url)
        .header("User-Agent", UA)
        .header("Referer", "https://www.bilibili.com/")
        .header("Origin", "https://www.bilibili.com")
        .post(body.toString().toRequestBody("application/json".toMediaType()))
        .build()
    http.await(request).use { response ->
        val json = JSONObject(response.body?.string().orEmpty())
        val code = json.optInt("code", -1)
        if (code != 0) throw BiliException(code, apiMessage(code, json.optString("message")))
    }
}
