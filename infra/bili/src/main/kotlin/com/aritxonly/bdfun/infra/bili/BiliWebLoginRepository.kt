package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.model.user.UserProfile
import com.aritxonly.bdfun.infra.bili.mapper.mapAccountProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.CookieJar
import okhttp3.Request

/** 验证独立网页登录会话，成功前不修改应用当前登录凭证。 */
class BiliWebLoginRepository(private val backend: BiliBackend) {
    private val verifier = BiliHttpClient(
        backend.api.client.newBuilder()
            .cookieJar(CookieJar.NO_COOKIES)
            .followRedirects(false)
            .build(),
        debug = false,
        log = { _, _ -> },
    )

    suspend fun complete(header: String): Outcome<UserProfile> {
        val cookies = webLoginCookies(header)
        if (cookies["SESSDATA"].isNullOrBlank() || cookies["bili_jct"].isNullOrBlank()) {
            return Outcome.Failure(AppError.LoginExpired)
        }
        return biliOutcome {
            val profile = withContext(Dispatchers.IO) {
                val request = Request.Builder()
                    .url("$BILI_API/x/web-interface/nav")
                    .header("Cookie", cookies.entries.joinToString("; ") { (name, value) -> "$name=$value" })
                    .header("User-Agent", BILI_UA)
                    .header("Referer", "https://www.bilibili.com/")
                    .build()
                val response = verifier.execute(request, "GET", tolerateEmptyBody = false)
                response.optJSONObject("data")?.let(::mapAccountProfile)?.takeIf { it.mid > 0 }
                    ?: throw BiliException(-101, "网页尚未登录")
            }
            backend.cookieJar.replaceWebSession(cookies, profile.mid)
            profile
        }
    }
}

internal fun webLoginCookies(header: String): Map<String, String> = buildMap {
    header.split(';').forEach { part ->
        val name = part.substringBefore('=').trim()
        val value = part.substringAfter('=', "").trim()
        if (name in webLoginCookieNames && value.isNotEmpty() && value.all { it in '!'..'~' }) {
            put(name, value)
        }
    }
}

private val webLoginCookieNames = setOf(
    "SESSDATA", "bili_jct", "DedeUserID", "DedeUserID__ckMd5", "sid", "buvid3", "buvid4", "b_nut",
)
