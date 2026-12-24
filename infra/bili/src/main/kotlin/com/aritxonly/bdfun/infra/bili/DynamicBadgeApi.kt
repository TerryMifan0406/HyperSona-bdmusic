package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.infra.bili.message.grpcRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** PiliPlus DynRed；无 App 凭证时调用方可使用 Web 更新基线。 */
internal suspend fun BiliApiContext.dynamicRedCount(): Int {
    val result = grpcRequest("bilibili.app.dynamic.v1.Dynamic", "DynRed",
        "bilibili.app.dynamic.v1.DynRedReq", "bilibili.app.dynamic.v1.DynRedReply",
        JSONObject().put("tab_offset", JSONArray().put(JSONObject().put("tab", 1))))
    return result.optJSONObject("dyn_red_item")?.optLong("count", 0)?.coerceIn(0, Int.MAX_VALUE.toLong())?.toInt() ?: 0
}

internal suspend fun BiliApiContext.dynamicUpdateBaseline(): String = withContext(Dispatchers.IO) {
    val data = dataRequest("/x/polymer/web-dynamic/v1/feed/all", mapOf("type" to "all", "offset" to "", "web_location" to "333.1365"))
    data.optString("update_baseline").takeUnless { it == "null" }.orEmpty()
}

internal suspend fun BiliApiContext.dynamicUpdateCount(baseline: String): Int = withContext(Dispatchers.IO) {
    require(baseline.isNotBlank())
    val data = dataRequest("/x/polymer/web-dynamic/v1/feed/all/update", mapOf(
        "type" to "all", "update_baseline" to baseline, "web_location" to "333.1365"))
    check(data.has("update_num"))
    data.optInt("update_num").coerceAtLeast(0)
}
