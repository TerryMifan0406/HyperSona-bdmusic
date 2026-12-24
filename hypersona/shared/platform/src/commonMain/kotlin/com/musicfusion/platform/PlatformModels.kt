package com.musicfusion.platform

import com.musicfusion.auth.AuthenticationMethod
import com.musicfusion.auth.AuthenticationProvider
import com.musicfusion.core.model.SafeCode
import com.musicfusion.core.security.CookieBundle
import com.musicfusion.core.security.CookieField
import com.musicfusion.core.security.SecretValue
import com.musicfusion.network.HttpRequest
import com.musicfusion.network.HttpResponse
import com.musicfusion.network.HttpUrl

enum class CapabilitySupport {
    SUPPORTED,
    UNSUPPORTED,
    UNKNOWN
}

class PlatformCapabilities(
    val passwordLogin: CapabilitySupport = CapabilitySupport.UNKNOWN,
    val qrLogin: CapabilitySupport = CapabilitySupport.UNKNOWN,
    val cookieImport: CapabilitySupport = CapabilitySupport.UNKNOWN,
    val credentialRefresh: CapabilitySupport = CapabilitySupport.UNKNOWN,
    val userProfile: CapabilitySupport = CapabilitySupport.UNKNOWN,
    val search: CapabilitySupport = CapabilitySupport.UNKNOWN,
    val playlist: CapabilitySupport = CapabilitySupport.UNKNOWN,
    val favorites: CapabilitySupport = CapabilitySupport.UNKNOWN,
    val recentPlayed: CapabilitySupport = CapabilitySupport.UNKNOWN,
    val history: CapabilitySupport = CapabilitySupport.UNKNOWN,
    val playbackSource: CapabilitySupport = CapabilitySupport.UNKNOWN,
    val playbackReport: CapabilitySupport = CapabilitySupport.UNKNOWN
) {
    fun supports(method: AuthenticationMethod): CapabilitySupport = when (method) {
        AuthenticationMethod.QR_CODE -> qrLogin
        AuthenticationMethod.COOKIE_IMPORT -> cookieImport
        AuthenticationMethod.CREDENTIAL_RESTORE -> CapabilitySupport.UNKNOWN
        AuthenticationMethod.UNKNOWN -> CapabilitySupport.UNKNOWN
    }

    fun safeString(): String =
        "PlatformCapabilities(password=$passwordLogin,qr=$qrLogin,cookie=$cookieImport," +
            "refresh=$credentialRefresh,profile=$userProfile,search=$search,playlist=$playlist," +
            "favorites=$favorites,recent=$recentPlayed,history=$history," +
            "source=$playbackSource,report=$playbackReport)"

    override fun toString(): String = safeString()
}

enum class PlatformFailureKind {
    NETWORK,
    HTTP,
    PARSE,
    UNSUPPORTED,
    UNKNOWN
}

sealed interface PlatformResult<out T> {
    class Success<T>(val value: T) : PlatformResult<T>

    class Failure(
        val code: SafeCode,
        val kind: PlatformFailureKind
    ) : PlatformResult<Nothing> {
        fun safeString(): String = "PlatformFailure(code=$code,kind=$kind)"
        override fun toString(): String = safeString()
    }

    object Unsupported : PlatformResult<Nothing> {
        override fun toString(): String = "PlatformResult.Unsupported"
    }
}

class PlatformSearchItem(
    val itemId: String,
    val title: String
) {
    fun safeString(): String = "PlatformSearchItem(idLength=${itemId.length},titleLength=${title.length})"
    override fun toString(): String = safeString()
}

class PlatformSearchResult(val items: List<PlatformSearchItem>) {
    fun safeString(): String = "PlatformSearchResult(items=${items.size})"
    override fun toString(): String = safeString()
}

interface PlatformResponseParser<T> {
    fun parse(response: HttpResponse): PlatformResult<T>
}

/**
 * Platform credential fields are secret values keyed by provider-specific field
 * names. The field names are metadata; values are never in toString.
 */
class PlatformCredentialFields internal constructor(
    val provider: AuthenticationProvider,
    private val fields: Map<String, SecretValue>
) {
    fun field(name: String): SecretValue? = fields[name]
    fun fieldNames(): Set<String> = fields.keys
    fun safeString(): String = "PlatformCredentialFields(provider=$provider,fields=${fields.keys.sorted()})"
    override fun toString(): String = safeString()
}

abstract class PlatformCookieParser {
    abstract fun parse(bundle: CookieBundle): PlatformResult<PlatformCredentialFields>
}

abstract class PlatformAdapter(
    val provider: AuthenticationProvider,
    val capabilities: PlatformCapabilities,
    protected val searchPath: String,
    protected val responseParser: PlatformResponseParser<PlatformSearchResult>? = null,
    val cookieParser: PlatformCookieParser? = null
) {
    fun buildSearchRequest(baseUrl: HttpUrl, query: String): PlatformResult<HttpRequest> {
        if (!baseUrl.isSecure) {
            return PlatformResult.Failure(SafeCode.INPUT_INVALID, PlatformFailureKind.UNSUPPORTED)
        }
        val url = HttpUrl.https(baseUrl.host, searchPath, listOf("q" to query))
        return PlatformResult.Success(HttpRequest.get(url))
    }

    fun parseSearchResponse(response: HttpResponse): PlatformResult<PlatformSearchResult> =
        responseParser?.parse(response)
            ?: PlatformResult.Failure(SafeCode.INPUT_INVALID, PlatformFailureKind.UNSUPPORTED)
}

/**
 * Bridge to the M0.7 AuthProvider domain. No real QR/network implementation is
 * enabled until a platform protocol is verified.
 */
abstract class PlatformAuthProvider(
    provider: AuthenticationProvider,
    val adapter: PlatformAdapter
) : com.musicfusion.auth.AuthProvider(provider) {
    override fun startQrLogin(method: AuthenticationMethod): com.musicfusion.auth.AuthenticationResult =
        com.musicfusion.auth.AuthenticationResult.NotSupported

    override fun pollQrLoginWithSessionId(
        sessionId: SecretValue,
        session: com.musicfusion.auth.QrLoginSession
    ): com.musicfusion.auth.AuthenticationResult =
        com.musicfusion.auth.AuthenticationResult.NotSupported

    override fun logout(): com.musicfusion.auth.AuthenticationResult =
        com.musicfusion.auth.AuthenticationResult.LoggedOut
}

internal fun cookieFieldMap(
    bundle: CookieBundle,
    names: Set<String>
): Map<String, SecretValue> {
    val result = linkedMapOf<String, SecretValue>()
    for (name in names) {
        val field: CookieField = bundle.field(name) ?: continue
        result[name] = field.value
    }
    return result
}
