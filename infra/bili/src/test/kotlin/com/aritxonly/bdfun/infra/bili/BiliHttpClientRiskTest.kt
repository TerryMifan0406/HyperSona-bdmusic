package com.aritxonly.bdfun.infra.bili

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

class BiliHttpClientRiskTest {
    @Test fun http412IsReportedAsRiskWithoutRetry() = runBlocking {
        var calls = 0
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            calls++
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(412).message("Precondition Failed").body("".toResponseBody()).build()
        }.build()
        val http = BiliHttpClient(client, false) { _, _ -> }
        try {
            http.execute(Request.Builder().url("https://example.test/").build(), "GET", false)
            fail("Expected risk control error")
        } catch (e: BiliException) {
            assertEquals(-412, e.code)
            assertEquals(apiMessage(-412, ""), e.message)
        }
        assertEquals(1, calls)
    }
}
