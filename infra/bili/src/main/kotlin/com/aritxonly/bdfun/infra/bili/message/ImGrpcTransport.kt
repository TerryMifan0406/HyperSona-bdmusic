package com.aritxonly.bdfun.infra.bili.message

import com.aritxonly.bdfun.infra.bili.BiliApiContext
import com.aritxonly.bdfun.infra.bili.HdClientIdentity
import com.aritxonly.bdfun.infra.bili.ensureBuvid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.nio.ByteBuffer
import java.util.Base64
import java.util.zip.GZIPInputStream

internal val imCodec by lazy {
    val text = checkNotNull(ImProtoCodec::class.java.getResourceAsStream("/im-schema.json")).bufferedReader().use { it.readText() }
    ImProtoCodec(JSONObject(text))
}

internal suspend fun BiliApiContext.imRequest(method: String, requestType: String, replyType: String,
    value: JSONObject = JSONObject(), legacy: Boolean = false): JSONObject = withContext(Dispatchers.IO) {
    val prefix = if (legacy) "bilibili.im.interfaces.v1." else "bilibili.app.im.v1."
    val service = if (legacy) "bilibili.im.interface.v1.ImInterface" else "bilibili.app.im.v1.im"
    grpcRequest(service, method, prefix + requestType, prefix + replyType, value)
}

internal suspend fun BiliApiContext.grpcRequest(service: String, method: String, requestType: String, replyType: String,
    value: JSONObject): JSONObject = withContext(Dispatchers.IO) {
    val access = cookieJar.value("access_key")
    check(access.isNotBlank()) { "消息功能需要 App 登录凭证，请重新扫码登录" }
    ensureBuvid()
    val buvid = cookieJar.value("buvid3")
    val metadata = JSONObject().put("access_key", access).put("mobi_app", HdClientIdentity.mobiApp).put("device", "android")
        .put("build", HdClientIdentity.build).put("channel", "master").put("buvid", buvid).put("platform", "android")
    val device = JSONObject(metadata.toString()).apply { remove("access_key"); remove("device") }.put("app_id", 5).put("brand", "android").put("model", "android").put("osver", "15").put("version_name", "2.0.1")
    val bytes = imCodec.encode(requestType, value)
    val frame = ByteBuffer.allocate(5 + bytes.size).put(0).putInt(bytes.size).put(bytes).array()
    val request = Request.Builder().url("https://app.bilibili.com/$service/$method")
        .header("authorization", "identify_v1 $access").header("User-Agent", HdClientIdentity.userAgent)
        .header("te", "trailers").header("grpc-accept-encoding", "gzip,identity")
        .header("x-bili-metadata-bin", metadataHeader("bilibili.metadata.Metadata", metadata))
        .header("x-bili-device-bin", metadataHeader("bilibili.metadata.device.Device", device))
        .header("x-bili-network-bin", metadataHeader("bilibili.metadata.network.Network", JSONObject().put("type", 1)))
        .header("x-bili-fawkes-req-bin", metadataHeader("bilibili.metadata.fawkes.FawkesReq",
            JSONObject().put("appkey", HdClientIdentity.mobiApp).put("env", "prod").put("session_id", java.util.UUID.randomUUID().toString().take(8))))
        .header("buvid", buvid)
        .apply { imClientEnvironmentHeaders().forEach { (name, value) -> header(name, value) } }
        .post(frame.toRequestBody("application/grpc".toMediaType())).build()
    imHttp.await(request).use { response ->
        check(response.isSuccessful) { "消息服务 HTTP ${response.code}" }
        val body = checkNotNull(response.body) { "消息服务返回空响应" }.bytes()
        val trailers = response.trailers()
        val status = response.header("grpc-status") ?: trailers["grpc-status"]
        check(status == "0") {
            if (debug) log("MSG", "grpc method=$method status=$status")
            imGrpcFailureText(status, response.header("grpc-message") ?: trailers["grpc-message"],
                response.header("grpc-status-details-bin") ?: trailers["grpc-status-details-bin"])
        }
        imCodec.decode(replyType, decodeImFrame(body))
    }
}

private fun metadataHeader(type: String, value: JSONObject) = Base64.getEncoder().encodeToString(imCodec.encode(type, value))

internal fun decodeImFrame(bytes: ByteArray): ByteArray {
    require(bytes.size >= 5) { "消息服务响应被截断" }
    val length = ByteBuffer.wrap(bytes, 1, 4).int
    require(length >= 0 && length == bytes.size - 5 && length <= 16 * 1024 * 1024) { "无效消息响应长度" }
    val body = bytes.copyOfRange(5, bytes.size)
    return when (bytes[0].toInt()) {
        0 -> body
        1 -> GZIPInputStream(body.inputStream()).use { input ->
            input.readNBytes(16 * 1024 * 1024 + 1).also { require(it.size <= 16 * 1024 * 1024) }
        }
        else -> error("不支持的消息压缩格式")
    }
}
