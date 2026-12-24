package com.aritxonly.bdfun.infra.bili.rollout

import com.aritxonly.bdfun.core.domain.rollout.RemoteSettingsCodec
import com.aritxonly.bdfun.core.domain.rollout.RemoteSettingsConfig
import com.aritxonly.bdfun.core.domain.rollout.RemoteSettingsDocument
import com.aritxonly.bdfun.core.domain.rollout.RemoteSettingsSource
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

class RepositorySettingsSource internal constructor(
    githubUrl: String, giteeUrl: String, private val codec: RemoteSettingsCodec, private val client: OkHttpClient,
) : RemoteSettingsSource {
    constructor(githubUrl: String, giteeUrl: String, codec: RemoteSettingsCodec) : this(
        githubUrl, giteeUrl, codec,
        OkHttpClient.Builder()
            .followRedirects(false)
            .cookieJar(CookieJar.NO_COOKIES)
            .callTimeout(8, TimeUnit.SECONDS)
            .build(),
    )

    private val urls = listOfNotNull(
        githubUrl.rawUrl("raw.githubusercontent.com"),
        giteeUrl.rawUrl("gitee.com")?.takeIf { "raw" in it.pathSegments },
    )

    override suspend fun fetch(previous: RemoteSettingsConfig?): RemoteSettingsDocument? =
        withContext(Dispatchers.IO) {
            for (url in urls) {
                ensureActive()
                val content = load(url) ?: continue
                val config = codec.decode(content) ?: continue
                if (config.canReplace(previous)) return@withContext RemoteSettingsDocument(content, config)
            }
            null
        }

    private fun load(url: HttpUrl): String? {
        return try {
            val request = Request.Builder().url(url).header("Accept", "application/json").build()
            client.newCall(request).execute().use { response ->
                val body = response.body ?: return null
                if (!response.isSuccessful || body.contentLength() > MAX_BYTES) return null
                val bytes = body.source()
                if (bytes.request(MAX_BYTES + 1)) return null
                bytes.readUtf8()
            }
        } catch (_: IOException) {
            null
        }
    }

    private fun String.rawUrl(host: String): HttpUrl? = toHttpUrlOrNull()?.takeIf {
        it.isHttps && it.host == host && it.port == 443 && it.username.isEmpty() &&
            it.password.isEmpty() && it.query == null && it.fragment == null
    }

    private companion object {
        const val MAX_BYTES = 64 * 1024L
    }
}
