package com.musicfusion.platform.qqmusic

import com.musicfusion.auth.AuthenticationProvider
import com.musicfusion.core.security.CookieBundle
import com.musicfusion.platform.CapabilitySupport
import com.musicfusion.platform.PlatformAdapter
import com.musicfusion.platform.PlatformCapabilities
import com.musicfusion.platform.PlatformCookieParser
import com.musicfusion.platform.PlatformCredentialFields
import com.musicfusion.platform.PlatformResponseParser
import com.musicfusion.platform.PlatformResult
import com.musicfusion.platform.PlatformSearchResult
import com.musicfusion.platform.cookieFieldMap

class QqMusicAdapter(
    responseParser: PlatformResponseParser<PlatformSearchResult>? = null,
    cookieParser: PlatformCookieParser = QqMusicCookieParser
) : PlatformAdapter(
    provider = AuthenticationProvider.QQ_MUSIC,
    capabilities = PlatformCapabilities(
        passwordLogin = CapabilitySupport.UNKNOWN,
        qrLogin = CapabilitySupport.UNKNOWN,
        cookieImport = CapabilitySupport.UNKNOWN,
        credentialRefresh = CapabilitySupport.UNKNOWN,
        userProfile = CapabilitySupport.UNKNOWN,
        search = CapabilitySupport.UNKNOWN,
        playlist = CapabilitySupport.UNKNOWN
    ),
    searchPath = "/search",
    responseParser = responseParser,
    cookieParser = cookieParser
)

/**
 * Preserves the six QQ field names as separate SecretValue entries.
 * No field is treated as a synonym for another, and no authentication/persistence
 * decision is made until the protocol is verified.
 */
object QqMusicCookieParser : PlatformCookieParser() {
    private val fields = setOf("uin", "wxuin", "qqmusicUin", "qm_keyst", "qqmusic_key", "musickey")

    override fun parse(bundle: CookieBundle): PlatformResult<PlatformCredentialFields> {
        val mapped = cookieFieldMap(bundle, fields)
        if (mapped.isEmpty()) {
            return PlatformResult.Failure(com.musicfusion.core.model.SafeCode.INPUT_INVALID, com.musicfusion.platform.PlatformFailureKind.PARSE)
        }
        return PlatformResult.Success(
            PlatformCredentialFields(AuthenticationProvider.QQ_MUSIC, mapped)
        )
    }
}
