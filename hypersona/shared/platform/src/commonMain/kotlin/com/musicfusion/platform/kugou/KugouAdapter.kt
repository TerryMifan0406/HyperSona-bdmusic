package com.musicfusion.platform.kugou

import com.musicfusion.auth.AuthenticationProvider
import com.musicfusion.platform.CapabilitySupport
import com.musicfusion.platform.PlatformAccountClient
import com.musicfusion.platform.PlatformAdapter
import com.musicfusion.platform.PlatformCapabilities
import com.musicfusion.platform.PlatformCookieParser
import com.musicfusion.platform.PlatformResponseParser
import com.musicfusion.platform.PlatformSearchResult

class KugouAdapter(
    responseParser: PlatformResponseParser<PlatformSearchResult>? = null,
    cookieParser: PlatformCookieParser? = KugouCookieParser(),
    val accountClient: PlatformAccountClient = com.musicfusion.platform.UnsupportedPlatformAccountClient
) : PlatformAdapter(
    provider = AuthenticationProvider.KUGOU,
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
