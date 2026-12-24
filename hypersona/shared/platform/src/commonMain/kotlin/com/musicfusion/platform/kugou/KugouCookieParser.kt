package com.musicfusion.platform.kugou

import com.musicfusion.auth.AuthenticationProvider
import com.musicfusion.core.model.SafeCode
import com.musicfusion.core.security.CookieBundle
import com.musicfusion.core.security.CookieImportResult
import com.musicfusion.core.security.CookieImportService
import com.musicfusion.core.security.SecretValue
import com.musicfusion.platform.PlatformCookieParser
import com.musicfusion.platform.PlatformCredentialFields
import com.musicfusion.platform.PlatformFailureKind
import com.musicfusion.platform.PlatformResult

enum class KugouCredentialKind {
    API_TOKEN,
    WEB_COOKIE,
    UNKNOWN
}

class KugouCookieDescriptor(
    val kind: KugouCredentialKind,
    val fieldNames: Set<String>,
    val hasToken: Boolean,
    val hasUserId: Boolean,
    val hasDeviceId: Boolean,
    val hasWebMarker: Boolean
) {
    fun safeString(): String =
        "KugouCookieDescriptor(kind=$kind,fields=${fieldNames.size}," +
            "token=$hasToken,userId=$hasUserId,device=$hasDeviceId,web=$hasWebMarker)"

    override fun toString(): String = safeString()
}

sealed interface KugouCookieParseResult {
    class Success(
        val bundle: CookieBundle,
        val descriptor: KugouCookieDescriptor
    ) : KugouCookieParseResult

    class Failure(val code: SafeCode) : KugouCookieParseResult {
        fun safeString(): String = "KugouCookieParseFailure(code=$code)"
        override fun toString(): String = safeString()
    }
}

/**
 * The single Kugou-specific parser used both by [KugouAccountService] and
 * [KugouAdapter]. It classifies credentials but never treats a web cookie as
 * an API token or a server-verified user id.
 */
class KugouCookieParser(
    private val syntaxParser: CookieImportService = CookieImportService()
) : PlatformCookieParser() {

    fun parseRaw(rawCookie: SecretValue): KugouCookieParseResult =
        when (val parsed = syntaxParser.parse(rawCookie)) {
            is CookieImportResult.Success -> KugouCookieParseResult.Success(
                bundle = parsed.bundle,
                descriptor = describe(parsed.bundle)
            )
            is CookieImportResult.Failure -> KugouCookieParseResult.Failure(parsed.code)
        }

    fun describe(bundle: CookieBundle): KugouCookieDescriptor {
        val names = bundle.fieldNames()
        val lower = names.map { it.lowercase() }.toSet()
        val hasToken = lower.any { it in TOKEN_FIELDS }
        val hasUserId = lower.any { it in USER_ID_FIELDS }
        val hasDeviceId = lower.any { it in DEVICE_FIELDS }
        val hasWebMarker = lower.any { it in WEB_MARKER_FIELDS }
        val kind = when {
            hasToken -> KugouCredentialKind.API_TOKEN
            hasWebMarker -> KugouCredentialKind.WEB_COOKIE
            hasUserId -> KugouCredentialKind.API_TOKEN
            else -> KugouCredentialKind.UNKNOWN
        }
        return KugouCookieDescriptor(
            kind = kind,
            fieldNames = names,
            hasToken = hasToken,
            hasUserId = hasUserId,
            hasDeviceId = hasDeviceId,
            hasWebMarker = hasWebMarker
        )
    }

    override fun parse(bundle: CookieBundle): PlatformResult<PlatformCredentialFields> {
        val descriptor = describe(bundle)
        if (descriptor.kind != KugouCredentialKind.API_TOKEN) {
            return PlatformResult.Failure(SafeCode.INPUT_INVALID, PlatformFailureKind.UNSUPPORTED)
        }
        if (!descriptor.hasToken || !descriptor.hasUserId) {
            return PlatformResult.Failure(SafeCode.INPUT_INVALID, PlatformFailureKind.PARSE)
        }
        val mapped = linkedMapOf<String, SecretValue>()
        for (name in bundle.fieldNames()) {
            if (name.lowercase() in API_FIELDS) {
                bundle.field(name)?.let { mapped[name] = it.value }
            }
        }
        return PlatformResult.Success(
            PlatformCredentialFields(AuthenticationProvider.KUGOU, mapped)
        )
    }

    private companion object {
        val TOKEN_FIELDS = setOf("token", "usertoken", "kugou_api_token")
        val USER_ID_FIELDS = setOf("userid", "kugouid", "kugoo", "kugou_api_userid")
        val DEVICE_FIELDS = setOf(
            "dfid", "kg_dfid", "mid", "kg_mid", "kg_mid_temp",
            "kugou_api_mid", "kugou_api_guid"
        )
        val WEB_MARKER_FIELDS = setOf(
            "t", "kugooid", "kugouid", "username", "kg_open_key", "kg_mid_temp"
        )
        val API_FIELDS = TOKEN_FIELDS + USER_ID_FIELDS + DEVICE_FIELDS
    }
}
