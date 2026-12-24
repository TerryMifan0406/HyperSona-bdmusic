package com.aritxonly.bdfun.infra.bili.rollout

import com.aritxonly.bdfun.core.domain.rollout.RemoteSettingsCodec
import com.aritxonly.bdfun.core.domain.rollout.RemoteSettingsConfig
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test

class RepositorySettingsSourceTest {
    private val github = "https://raw.githubusercontent.com/team/client/main/config.json"
    private val gitee = "https://gitee.com/team/client/raw/main/config.json"
    private val codec = RemoteSettingsCodec { body -> body.toIntOrNull()?.let { RemoteSettingsConfig(it, emptyMap()) } }

    @Test fun fallsBackToGiteeForAnOutdatedOrInvalidGithubConfig() = runBlocking {
        for (primary in listOf("1", "<html>offline</html>", "1".repeat(66_000))) {
            val seen = mutableListOf<String>()
            val client = client(seen) { if (it == "gitee.com") "3" else primary }
            val source = RepositorySettingsSource(github, gitee, codec, client)
            val result = source.fetch(RemoteSettingsConfig(2, emptyMap()))
            assertEquals(3, result?.config?.revision)
            assertEquals("3", result?.content)
            assertEquals(listOf("raw.githubusercontent.com", "gitee.com"), seen)
        }
    }

    @Test fun prefersGithubAndSkipsInvalidOrUnconfiguredUrls() = runBlocking {
        val seen = mutableListOf<String>()
        val client = client(seen) { "1" }
        assertNotNull(RepositorySettingsSource(github, gitee, codec, client).fetch(null))
        assertEquals(listOf("raw.githubusercontent.com"), seen)
        seen.clear()
        assertNotNull(RepositorySettingsSource("", gitee, codec, client).fetch(null))
        assertEquals(listOf("gitee.com"), seen)
        seen.clear()
        assertNull(RepositorySettingsSource("http://raw.githubusercontent.com/a", "https://gitee.com/team/client", codec, client).fetch(null))
        assertTrue(seen.isEmpty())
    }

    private fun client(seen: MutableList<String>, payload: (String) -> String): OkHttpClient =
        OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val host = request.url.host
            seen += host
            assertNull(request.header("Cookie"))
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body(payload(host).toResponseBody()).build()
        }.build()
}
