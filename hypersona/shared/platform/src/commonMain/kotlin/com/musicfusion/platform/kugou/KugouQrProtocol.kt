package com.musicfusion.platform.kugou

import com.musicfusion.network.JsonParseResult
import com.musicfusion.network.JsonParser
import com.musicfusion.network.JsonValue

/**
 * Kugou QR login wire contract, aligned with md3Music
 * (commit 64dfea776d238ca6e4970c9a97078213977bea7d, AGPL-3.0):
 *
 * - `handle_qr_key`    GET https://login-user.kugou.com/v2/qrcode
 * - `handle_qr_check`  GET https://login-user.kugou.com/v2/get_userinfo_qrcode
 * - `handle_qr_create` builds the scannable H5 URL locally, it is not a server
 *   response field.
 *
 * Every request also carries the `create_request` defaults (dfid / mid / uuid /
 * appid / clientver / clienttime) and a web `signature`; see [KugouQrRequests].
 *
 * Status semantics (read from `data.status`, falling back to the root `status`):
 * 0 expired, 1 waiting for scan, 2 scanned/awaiting confirmation, 4 confirmed
 * with token + userid (+ optional vip_token / vip_type).
 *
 * The values 800/803 are mapped by md3Music's Flutter client as
 * expired/scanned. Kugou itself answers 0/2; they are tolerated for
 * compatibility only.
 *
 * No token, user id or session key is ever stringified by this file.
 */
internal object KugouQrWire {
    const val HOST = "login-user.kugou.com"
    const val CREATE_PATH = "/v2/qrcode"
    const val POLL_PATH = "/v2/get_userinfo_qrcode"

    const val STATUS_EXPIRED = 0
    const val STATUS_WAITING_SCAN = 1
    const val STATUS_SCANNED = 2
    const val STATUS_CONFIRMED = 4
    const val STATUS_SCANNED_COMPAT = 803
    const val STATUS_EXPIRED_COMPAT = 800

    private val SAFE_VALUE = Regex("[A-Za-z0-9._~+/=:-]{1,512}")

    /** Rejects values that would break the persisted cookie syntax or a URL. */
    fun isSafeValue(value: String): Boolean = SAFE_VALUE.matches(value)
}

internal enum class KugouQrMalformedReason {
    INVALID_JSON,
    MISSING_STATUS,
    MISSING_SESSION_KEY,
    MISSING_CREDENTIAL_FIELDS,
    UNSAFE_VALUE
}

internal sealed interface KugouQrCreateResponse {
    class Created(
        val sessionKey: String,
        val expiresInSeconds: Int?
    ) : KugouQrCreateResponse

    class Rejected(val errorCode: Int) : KugouQrCreateResponse

    class Malformed(val reason: KugouQrMalformedReason) : KugouQrCreateResponse
}

internal sealed interface KugouQrPollResponse {
    data object WaitingScan : KugouQrPollResponse

    data object ScannedWaitingConfirmation : KugouQrPollResponse

    class Confirmed(
        val token: String,
        val userId: String,
        val vipToken: String?,
        val vipType: Int?,
        val avatarUrl: String?,
    ) : KugouQrPollResponse

    data object Expired : KugouQrPollResponse

    class Rejected(val statusCode: Int) : KugouQrPollResponse

    class Malformed(val reason: KugouQrMalformedReason) : KugouQrPollResponse
}

/**
 * Query parameters exactly as the reference builds them.
 *
 * The reference forwards module params on top of `create_request` defaults and
 * signs the merged map; this object does the same in one place so the two
 * endpoints cannot drift apart.
 */
internal object KugouQrRequests {

    /** H5 page that the Kugou app opens after scanning. */
    const val QR_PAGE = "https://h5.kugou.com/apps/loginQRCode/html/index.html"

    /** `qrcode_txt` embeds the concept-version appid in the reference. */
    const val QR_CONTENT_APP_ID = 3116

    fun create(identity: KugouQrClientIdentity, clienttimeSeconds: Long): List<Pair<String, String>> =
        signed(
            identity,
            clienttimeSeconds,
            listOf(
                "type" to "1",
                "plat" to identity.plat.toString(),
                "qrcode_txt" to "$QR_PAGE?appid=$QR_CONTENT_APP_ID&",
                "srcappid" to identity.srcAppId.toString(),
                "appid" to identity.appId.toString()
            )
        )

    fun poll(
        identity: KugouQrClientIdentity,
        sessionKey: String,
        clienttimeSeconds: Long
    ): List<Pair<String, String>> =
        signed(
            identity,
            clienttimeSeconds,
            listOf(
                "plat" to identity.plat.toString(),
                "appid" to identity.pollAppId.toString(),
                "srcappid" to identity.srcAppId.toString(),
                "qrcode" to sessionKey
            )
        )

    /** Scannable payload: `...?qrcode=<key>` (built locally, like handle_qr_create). */
    fun qrContent(sessionKey: String): String = "$QR_PAGE?qrcode=$sessionKey"

    private fun signed(
        identity: KugouQrClientIdentity,
        clienttimeSeconds: Long,
        extra: List<Pair<String, String>>
    ): List<Pair<String, String>> {
        val params = LinkedHashMap<String, String>()
        params["dfid"] = identity.deviceId
        params["mid"] = identity.machineId
        params["uuid"] = "-"
        params["clientver"] = identity.clientVer.toString()
        params["clienttime"] = clienttimeSeconds.toString()
        params["appid"] = identity.appId.toString()
        for ((key, value) in extra) params[key] = value
        params["signature"] = KugouWebSignature.sign(params)
        return params.map { it.key to it.value }
    }
}

internal object KugouQrResponseParser {

    fun parseCreate(body: String): KugouQrCreateResponse {
        val root = parseObject(body)
            ?: return KugouQrCreateResponse.Malformed(KugouQrMalformedReason.INVALID_JSON)
        val data = root.get("data") as? JsonValue.ObjectValue
        val errorCode = root.intField("error_code") ?: 0
        val sessionKey = data?.stringField("qrcode")
            ?: data?.stringField("qrcode_key")
            ?: root.stringField("qrcode")
        if (sessionKey.isNullOrBlank()) {
            return KugouQrCreateResponse.Malformed(KugouQrMalformedReason.MISSING_SESSION_KEY)
        }
        if (!KugouQrWire.isSafeValue(sessionKey)) {
            return KugouQrCreateResponse.Malformed(KugouQrMalformedReason.UNSAFE_VALUE)
        }
        if (errorCode != 0) return KugouQrCreateResponse.Rejected(errorCode)
        val expiresInSeconds = data?.intField("expire_time")
            ?: data?.intField("expires_in")
            ?: data?.intField("expire_in")
        return KugouQrCreateResponse.Created(
            sessionKey = sessionKey,
            expiresInSeconds = expiresInSeconds?.takeIf { it in MIN_TTL_SECONDS..MAX_TTL_SECONDS }
        )
    }

    fun parsePoll(body: String): KugouQrPollResponse {
        val root = parseObject(body)
            ?: return KugouQrPollResponse.Malformed(KugouQrMalformedReason.INVALID_JSON)
        val data = root.get("data") as? JsonValue.ObjectValue
        // The reference reads data.status; the root field is a tolerated fallback.
        val status = data?.intField("status") ?: root.intField("status")
            ?: return KugouQrPollResponse.Malformed(KugouQrMalformedReason.MISSING_STATUS)
        val errorCode = root.intField("error_code") ?: 0
        return when (status) {
            KugouQrWire.STATUS_EXPIRED, KugouQrWire.STATUS_EXPIRED_COMPAT ->
                KugouQrPollResponse.Expired
            KugouQrWire.STATUS_WAITING_SCAN ->
                if (errorCode == 0) {
                    KugouQrPollResponse.WaitingScan
                } else {
                    KugouQrPollResponse.Rejected(errorCode)
                }
            KugouQrWire.STATUS_SCANNED, KugouQrWire.STATUS_SCANNED_COMPAT ->
                if (errorCode == 0) {
                    KugouQrPollResponse.ScannedWaitingConfirmation
                } else {
                    KugouQrPollResponse.Rejected(errorCode)
                }
            KugouQrWire.STATUS_CONFIRMED -> confirmed(data, errorCode)
            else -> KugouQrPollResponse.Rejected(status)
        }
    }

    private fun confirmed(
        data: JsonValue.ObjectValue?,
        errorCode: Int
    ): KugouQrPollResponse {
        if (errorCode != 0) return KugouQrPollResponse.Rejected(errorCode)
        val token = data?.stringField("token") ?: data?.stringField("user_token")
        val userId = data?.stringField("userid") ?: data?.stringField("user_id")
        if (token.isNullOrBlank() || userId.isNullOrBlank()) {
            return KugouQrPollResponse.Malformed(KugouQrMalformedReason.MISSING_CREDENTIAL_FIELDS)
        }
        if (!KugouQrWire.isSafeValue(token) || !KugouQrWire.isSafeValue(userId)) {
            return KugouQrPollResponse.Malformed(KugouQrMalformedReason.UNSAFE_VALUE)
        }
        val vipToken = data?.stringField("vip_token")?.takeIf { it.isNotBlank() }
        if (vipToken != null && !KugouQrWire.isSafeValue(vipToken)) {
            return KugouQrPollResponse.Malformed(KugouQrMalformedReason.UNSAFE_VALUE)
        }
        val vipType = data?.intField("vip_type") ?: data?.intField("vipType")
        val avatarUrl = data?.stringField("avatar_url")
            ?: data?.stringField("avatar")
            ?: data?.stringField("user_pic")
            ?: data?.stringField("pic")
        return KugouQrPollResponse.Confirmed(token, userId, vipToken, vipType, avatarUrl)
    }

    private fun parseObject(body: String): JsonValue.ObjectValue? {
        val parsed = JsonParser.parse(body)
        if (parsed !is JsonParseResult.Success) return null
        return parsed.value as? JsonValue.ObjectValue
    }

    private fun JsonValue.ObjectValue.stringField(name: String): String? =
        when (val value = get(name)) {
            is JsonValue.StringValue -> value.value()
            is JsonValue.NumberValue -> numberToDigits(value.value)
            else -> null
        }

    private fun JsonValue.ObjectValue.intField(name: String): Int? =
        when (val value = get(name)) {
            is JsonValue.NumberValue -> value.value.toInt()
            is JsonValue.StringValue -> value.value().toIntOrNull()
            else -> null
        }

    private fun numberToDigits(value: Double): String? =
        if (value >= 0.0 && value <= MAX_EXACT_INTEGER && value % 1.0 == 0.0) {
            value.toLong().toString()
        } else {
            null
        }

    private const val MIN_TTL_SECONDS = 30
    private const val MAX_TTL_SECONDS = 900
    private const val MAX_EXACT_INTEGER = 9.007199254740992E15
}
