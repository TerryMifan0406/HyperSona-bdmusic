package com.musicfusion.platform.kugou

import com.musicfusion.core.model.SafeCode
import com.musicfusion.core.security.CredentialId
import com.musicfusion.core.security.CredentialStore
import com.musicfusion.core.security.CredentialStoreResult
import com.musicfusion.core.security.CredentialStoreStatus
import com.musicfusion.core.security.SecretValue
import com.musicfusion.network.CancellationToken
import com.musicfusion.network.HttpRequest
import com.musicfusion.network.HttpResponse
import com.musicfusion.network.HttpTransport
import com.musicfusion.network.NetworkResult

internal const val QR_TEST_TOKEN = "TEST_TOKEN_DO_NOT_LOG_8c31"
internal const val QR_TEST_USER = "TEST_USER_DO_NOT_LOG_4a62"
internal const val QR_TEST_KEY = "TEST_QR_KEY_DO_NOT_LOG_9d18"
internal const val QR_TEST_VIP = "TEST_VIP_DO_NOT_LOG_2b7e"

/**
 * In-process stand-in for the two Kugou HTTPS endpoints. It records every
 * request, refuses unknown paths, and pins HTTPS so a provider bug that tried a
 * cleartext URL would fail loudly instead of silently degrading.
 */
internal class FakeKugouQrTransport : HttpTransport {
    val requests = mutableListOf<HttpRequest>()
    var createBody: String = createdBody()
    var pollBodies: ArrayDeque<String> = ArrayDeque()
    var failureOnce: NetworkResult.Failure? = null
    var persistentFailure: NetworkResult.Failure? = null

    override fun execute(
        request: HttpRequest,
        cancellation: CancellationToken
    ): NetworkResult<HttpResponse> {
        requests += request
        require(request.url.scheme == "https") { "provider must only use HTTPS" }
        require(request.url.host == "login-user.kugou.com") { "unexpected host" }
        persistentFailure?.let { return it }
        failureOnce?.let {
            failureOnce = null
            return it
        }
        val body = when (request.url.path) {
            "/v2/qrcode" -> createBody
            "/v2/get_userinfo_qrcode" -> pollBodies.removeFirstOrNull()
                ?: error("no scripted poll response")
            else -> error("unexpected path")
        }
        return NetworkResult.Success(
            HttpResponse(200, "application/json", emptyList(), body.encodeToByteArray())
        )
    }
}

internal fun createdBody(
    key: String = QR_TEST_KEY,
    expiresIn: Int = 180
): String =
    """{"status":1,"error_code":0,"error_msg":"","data":{"qrcode":"$key","expire_time":$expiresIn}}"""

internal fun waitingBody(): String = """{"status":1,"error_code":0}"""

internal fun scannedBody(): String = """{"status":2,"error_code":0}"""

internal fun expiredBody(): String = """{"status":0,"error_code":0}"""

internal fun confirmedBody(
    token: String = QR_TEST_TOKEN,
    userId: String = QR_TEST_USER,
    vipToken: String? = QR_TEST_VIP,
    vipType: Int? = 6,
): String {
    val vip = if (vipToken == null) "" else ",\"vip_token\":\"$vipToken\""
    val vipLevel = if (vipType == null) "" else ",\"vip_type\":$vipType"
    return """{"status":4,"error_code":0,"data":{"token":"$token","userid":"$userId"$vip$vipLevel}}"""
}

internal class FakeKugouClock(var now: Long = 1_700_000_000_000L) : KugouClock {
    override fun nowEpochMillis(): Long = now
}

internal class FakeKugouCredentialStore(
    private val failSave: Boolean = false
) : CredentialStore {
    val values = LinkedHashMap<CredentialId, SecretValue>()

    override fun save(id: CredentialId, value: SecretValue): CredentialStoreResult<Unit> {
        if (failSave) {
            return CredentialStoreResult.Failure(
                SafeCode.STORAGE_UNAVAILABLE,
                CredentialStoreStatus.UNAVAILABLE
            )
        }
        values[id] = value
        return CredentialStoreResult.Success(Unit)
    }

    override fun load(id: CredentialId): CredentialStoreResult<SecretValue> =
        values[id]?.let { CredentialStoreResult.Success(it) }
            ?: CredentialStoreResult.Failure(
                SafeCode.STORAGE_NOT_FOUND,
                CredentialStoreStatus.READY
            )

    override fun delete(id: CredentialId): CredentialStoreResult<Unit> {
        values.remove(id)
        return CredentialStoreResult.Success(Unit)
    }

    override fun contains(id: CredentialId): Boolean = values.containsKey(id)

    override fun getStorageStatus(): CredentialStoreStatus =
        if (failSave) CredentialStoreStatus.UNAVAILABLE else CredentialStoreStatus.READY
}
