package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.model.video.VideoDetail
import com.aritxonly.bdfun.infra.bili.mapper.readCastPlayUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * 投屏地址：B 站 TV 端 playurl（`/x/tv/playurl`）。
 *
 * 普通 playurl 的 fnval=1 已经能给带音 durl，这里只在它拿不到时兜底：
 * 投屏设备不能播 DASH 分轨，没有单文件地址就只能投出无声画面。
 * 参数照 PiliPlus 的 VideoHttp.tvPlayUrl：playurl_type 1=UGC / 2=PGC，
 * protocol=0 取 durl 渐进流，qn 为请求画质；返回 data.durl[].url。
 */
internal suspend fun BiliApiContext.tvCastUrl(
    detail: VideoDetail,
    cid: Long,
    preferredQuality: Int,
): String = withContext(Dispatchers.IO) {
    val params = mutableMapOf(
        "actionKey" to "appkey",
        "cid" to cid.toString(),
        // UGC 按 aid、PGC 按 epId；这是 TV 接口区分稿件与番剧的唯一标识。
        "object_id" to (if (detail.isPgc) detail.epId else detail.aid).toString(),
        "playurl_type" to if (detail.isPgc) "2" else "1",
        "protocol" to "0",
        "qn" to castQuality(preferredQuality).toString(),
        "fourk" to "1",
        "is_proj" to "1",
        "mobi_app" to "android",
        "platform" to "android",
    )
    // PiliPlus 登录后同时带 access_key 与 mobile_access_key；未登录时两项都不出现。
    cookieJar.value("access_key").takeIf { it.isNotBlank() }
        ?.let { params["mobile_access_key"] = it }
    signAppParams(params)
    val root = cancellableCatching { rawRequest("/x/tv/playurl", params) }.getOrNull()
        ?: return@withContext ""
    if (root.optInt("code", 0) != 0) return@withContext ""
    val dto = readCastPlayUrl(root.optJSONObject("data") ?: JSONObject())
    dto.url.ifBlank { dto.backups.firstOrNull().orEmpty() }
}

/**
 * protocol=0 只出渐进 MP4，HDR/杜比/4K 这些档位在 TV 端会退档或直接报错，
 * 超过 1080P60 时按 1080P 请求，和 PiliPlus 默认 qn=80 的口径一致。
 */
private fun castQuality(preferred: Int): Int = when {
    preferred in 16..116 -> preferred
    else -> 80
}
