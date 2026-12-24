package com.musicfusion.platform.netease

import com.musicfusion.auth.AuthenticationProvider
import com.musicfusion.core.model.SafeCode
import com.musicfusion.core.security.CookieBundle
import com.musicfusion.network.HttpResponse
import com.musicfusion.platform.CapabilitySupport
import com.musicfusion.platform.PlatformAdapter
import com.musicfusion.platform.PlatformCapabilities
import com.musicfusion.platform.PlatformCookieParser
import com.musicfusion.platform.PlatformFailureKind
import com.musicfusion.platform.PlatformResponseParser
import com.musicfusion.platform.PlatformResult
import com.musicfusion.platform.PlatformSearchResult

class NeteaseAdapter(
    responseParser: PlatformResponseParser<PlatformSearchResult>? = null,
    cookieParser: PlatformCookieParser? = NeteaseCookieParser()
) : PlatformAdapter(
    provider = AuthenticationProvider.NETEASE_CLOUD,
    capabilities = PlatformCapabilities(
        passwordLogin = CapabilitySupport.UNKNOWN,
        qrLogin = CapabilitySupport.UNKNOWN,
        cookieImport = CapabilitySupport.SUPPORTED,
        credentialRefresh = CapabilitySupport.UNKNOWN,
        userProfile = CapabilitySupport.SUPPORTED,
        search = CapabilitySupport.UNKNOWN,
        playlist = CapabilitySupport.SUPPORTED,
        favorites = CapabilitySupport.SUPPORTED,
        playbackSource = CapabilitySupport.SUPPORTED
    ),
    searchPath = "/search",
    responseParser = responseParser,
    cookieParser = cookieParser
)

object NeteaseUnsupportedCookieParser : PlatformCookieParser() {
    override fun parse(bundle: CookieBundle): PlatformResult<com.musicfusion.platform.PlatformCredentialFields> =
        PlatformResult.Failure(SafeCode.INPUT_INVALID, PlatformFailureKind.UNSUPPORTED)
}
