package com.musicfusion.platform.kugou

import com.musicfusion.network.HttpHeader
import com.musicfusion.network.HttpRequest
import com.musicfusion.network.HttpUrl
import com.musicfusion.network.JsonParseResult
import com.musicfusion.network.JsonParser
import com.musicfusion.network.JsonValue
import com.musicfusion.network.NetworkClient
import com.musicfusion.network.NetworkResult
import com.musicfusion.network.createPlatformHttpTransport
import kotlin.test.Test

/** Env-gated: verifies the android-signature pipeline against the real gateway. */
class KugouCloudSignatureProbeTest {

    @Test
    fun probeDailyRecommendationSignature() {
        if (System.getenv("KUGOU_QR_PROBE") != "1") return
        val client = NetworkClient(createPlatformHttpTransport())
        val body = "{\"platform\":\"android\",\"userid\":\"0\"}"
        val params = linkedMapOf(
            "dfid" to "-",
            "mid" to "-",
            "uuid" to "-",
            "clienttime" to (System.currentTimeMillis() / 1000L).toString(),
            "token" to "",
            "userid" to "0",
            "appid" to "3116",
            "clientver" to "11440"
        )
        val signed = LinkedHashMap(params)
        signed["signature"] = KugouAndroidSignature.sign(signed, body)
        val url = HttpUrl.https(
            "gateway.kugou.com",
            "/everyday_song_recommend",
            signed.map { it.key to it.value }
        )
        val request = HttpRequest.post(
            url,
            listOf(HttpHeader.of("x-router", "everydayrec.service.kugou.com")),
            body.encodeToByteArray(),
            "application/json"
        )
        when (val result = client.execute(request)) {
            is NetworkResult.Success -> {
                val parsed = JsonParser.parse(result.value.bodyBytes().decodeToString())
                if (parsed !is JsonParseResult.Success) {
                    println("PROBE3 daily=bad_json")
                    return
                }
                val root = parsed.value as? JsonValue.ObjectValue
                val status = (root?.get("status") as? JsonValue.NumberValue)?.value
                val error = (root?.get("error_code") as? JsonValue.NumberValue)?.value
                val keys = root?.keys()?.take(6)
                println("PROBE3 daily=http=${result.value.statusCode} status=$status error=$error keys=$keys")
            }
            is NetworkResult.Failure -> println("PROBE3 daily=net kind=${result.kind} http=${result.httpStatus}")
        }
    }
}