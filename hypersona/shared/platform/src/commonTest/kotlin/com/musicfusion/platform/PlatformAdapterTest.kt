package com.musicfusion.platform

import com.musicfusion.auth.AuthenticationMethod
import com.musicfusion.auth.AuthenticationProvider
import com.musicfusion.auth.AuthenticationResult
import com.musicfusion.core.model.SafeCode
import com.musicfusion.core.security.CookieBundle
import com.musicfusion.core.security.CookieImportResult
import com.musicfusion.core.security.CookieImportService
import com.musicfusion.core.security.SecretValue
import com.musicfusion.network.HttpResponse
import com.musicfusion.network.HttpUrl
import com.musicfusion.platform.kugou.KugouAdapter
import com.musicfusion.platform.kugou.KugouCookieParser
import com.musicfusion.platform.netease.NeteaseAdapter
import com.musicfusion.platform.netease.NeteaseCookieParser
import com.musicfusion.platform.qqmusic.QqMusicAdapter
import com.musicfusion.platform.qqmusic.QqMusicCookieParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlatformAdapterTest {

    @Test
    fun neteaseCapabilitiesMatchImplementedCookiePath() {
        val adapter = NeteaseAdapter()
        assertEquals(CapabilitySupport.SUPPORTED, adapter.capabilities.cookieImport)
        assertEquals(CapabilitySupport.SUPPORTED, adapter.capabilities.playlist)
        assertEquals(CapabilitySupport.SUPPORTED, adapter.capabilities.favorites)
        assertEquals(CapabilitySupport.SUPPORTED, adapter.capabilities.playbackSource)
        assertEquals(CapabilitySupport.UNKNOWN, adapter.capabilities.search)
        assertEquals(CapabilitySupport.UNKNOWN, adapter.capabilities.qrLogin)
        assertEquals(CapabilitySupport.UNKNOWN, adapter.capabilities.supports(AuthenticationMethod.QR_CODE))
    }

    @Test
    fun searchRequestIsConstructedWithoutSensitiveQueryLogging() {
        val adapter = QqMusicAdapter()
        val result = adapter.buildSearchRequest(
            HttpUrl.https("fixture.invalid", "/ignored"),
            "a b&c"
        )
        assertTrue(result is PlatformResult.Success)
        val request = (result as PlatformResult.Success).value
        assertEquals("https://fixture.invalid/search", request.url.safeString())
        assertFalse(request.toString().contains("a b&c"))
        assertFalse(request.toString().contains("q="))
    }

    @Test
    fun responseParserIsOptionalAndFakeCanBeInjected() {
        val adapter = NeteaseAdapter(responseParser = object : PlatformResponseParser<PlatformSearchResult> {
            override fun parse(response: HttpResponse): PlatformResult<PlatformSearchResult> =
                if (response.statusCode == 200) {
                    PlatformResult.Success(PlatformSearchResult(emptyList()))
                } else {
                    PlatformResult.Failure(SafeCode.NETWORK_UNAVAILABLE, PlatformFailureKind.HTTP)
                }
        })
        val ok = adapter.parseSearchResponse(HttpResponse(200, "application/json", emptyList(), "{}".encodeToByteArray()))
        assertTrue(ok is PlatformResult.Success)
        val bad = NeteaseAdapter().parseSearchResponse(HttpResponse(200, "application/json", emptyList(), "{}".encodeToByteArray()))
        assertTrue(bad is PlatformResult.Failure)
    }

    @Test
    fun qqSixFieldsRemainIndependent() {
        val service = CookieImportService()
        val raw = SecretValue.fromUtf8(
            "uin=u1; wxuin=u2; qqmusicUin=u3; qm_keyst=k1; qqmusic_key=k2; musickey=k3"
        )
        val bundle = (service.parse(raw) as CookieImportResult.Success).bundle
        val parsed = QqMusicCookieParser.parse(bundle)
        assertTrue(parsed is PlatformResult.Success)
        val fields = (parsed as PlatformResult.Success).value
        assertEquals(
            setOf("uin", "wxuin", "qqmusicUin", "qm_keyst", "qqmusic_key", "musickey"),
            fields.fieldNames()
        )
        assertEquals("SecretValue(redacted)", fields.field("uin").toString())
        assertEquals("SecretValue(redacted)", fields.field("wxuin").toString())
        assertEquals("SecretValue(redacted)", fields.field("qqmusicUin").toString())
        assertEquals("SecretValue(redacted)", fields.field("qm_keyst").toString())
        assertEquals("SecretValue(redacted)", fields.field("qqmusic_key").toString())
        assertEquals("SecretValue(redacted)", fields.field("musickey").toString())
        assertFalse(fields.toString().contains("u1"))
        assertFalse(fields.toString().contains("k1"))
    }

    @Test
    fun qqFieldsWithNoRecognizedCookiesAreRejected() {
        val bundle = (CookieImportService().parse(SecretValue.fromUtf8("unrelated=value")) as CookieImportResult.Success).bundle
        val parsed = QqMusicCookieParser.parse(bundle)
        assertTrue(parsed is PlatformResult.Failure)
    }

    @Test
    fun neteaseAndKugouUnknownCookiesAreUnsupportedWithoutProtocolEvidence() {
        val bundle = (CookieImportService().parse(SecretValue.fromUtf8("uin=u1")) as CookieImportResult.Success).bundle
        assertTrue(NeteaseCookieParser().parse(bundle) is PlatformResult.Failure)
        assertTrue(KugouCookieParser().parse(bundle) is PlatformResult.Failure)
    }

    @Test
    fun neteaseCookieKeepsMusicUAndCsrfRedacted() {
        val bundle = (
            CookieImportService().parse(
                SecretValue.fromUtf8("MUSIC_U=TEST_NET_EASE_SECRET; __csrf=TEST_CSRF")
            ) as CookieImportResult.Success
            ).bundle
        val parsed = NeteaseCookieParser().parse(bundle)
        assertTrue(parsed is PlatformResult.Success)
        val fields = (parsed as PlatformResult.Success).value
        assertEquals(setOf("MUSIC_U", "__csrf"), fields.fieldNames())
        assertFalse(fields.toString().contains("TEST_NET_EASE_SECRET"))
        assertFalse(fields.toString().contains("TEST_CSRF"))
    }

    @Test
    fun authProviderBridgeDoesNotClaimRealQrSupport() {
        val bridge = object : PlatformAuthProvider(AuthenticationProvider.TEST_PROVIDER, QqMusicAdapter()) {}
        assertTrue(bridge.startQrLogin() is AuthenticationResult.NotSupported)
        assertTrue(bridge.logout() is AuthenticationResult.LoggedOut)
    }
}
