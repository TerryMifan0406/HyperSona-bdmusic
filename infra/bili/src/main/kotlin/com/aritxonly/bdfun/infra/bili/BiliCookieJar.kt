package com.aritxonly.bdfun.infra.bili

import android.content.Context
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl

class BiliCookieJar(context: Context) : CookieJar {
    init { context.getSharedPreferences("bili_session", Context.MODE_PRIVATE).edit().clear().apply() }

    override fun loadForRequest(url: HttpUrl): List<Cookie> = emptyList()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) = Unit

    fun put(name: String, value: String, domain: String = "bilibili.com") = Unit

    internal fun replaceWebSession(values: Map<String, String>, verifiedMid: Long) = Unit

    fun value(name: String): String = ""

    /** 拼成 Cookie 请求头；播放器直接拉流时也要带，否则部分 CDN 会 403。 */
    fun header(): String = ""

    val csrf: String get() = value("bili_jct")

    val hasSession: Boolean get() = value("SESSDATA").isNotBlank()

    val mid: Long get() = value("DedeUserID").toLongOrNull() ?: 0L

    fun clear() = Unit
}
