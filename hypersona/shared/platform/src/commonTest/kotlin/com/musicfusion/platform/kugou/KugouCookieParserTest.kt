package com.musicfusion.platform.kugou

import com.musicfusion.core.security.CookieImportResult
import com.musicfusion.core.security.CookieImportService
import com.musicfusion.core.security.SecretValue
import com.musicfusion.platform.PlatformResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KugouCookieParserTest {

    private val webCookie =
        "t=TEST_ONLY_T; KugooID=TEST_ONLY_ID; UserName=TEST_ONLY_NAME; " +
            "kg_mid=TEST_ONLY_MID; mid=TEST_ONLY_MID2; dfid=TEST_ONLY_DFID; " +
            "kg_dfid=TEST_ONLY_DFID2; kg_open_key=TEST_ONLY_OPEN_KEY"

    private fun bundle(raw: String) =
        (CookieImportService().parse(SecretValue.fromUtf8(raw)) as CookieImportResult.Success).bundle

    @Test
    fun classifiesWebCookieWithoutClaimingApiTokenOrUserId() {
        val descriptor = KugouCookieParser().describe(bundle(webCookie))
        assertEquals(KugouCredentialKind.WEB_COOKIE, descriptor.kind)
        assertEquals(8, descriptor.fieldNames.size)
        assertFalse(descriptor.hasToken)
        // KugooID lowercases to "kugooid", not the API alias "kugouid".
        assertFalse(descriptor.hasUserId)
        assertTrue(descriptor.hasDeviceId)
        assertTrue(descriptor.hasWebMarker)
        assertFalse(descriptor.safeString().contains("TEST_ONLY"))
    }

    @Test
    fun classifiesApiTokenAndMapsOnlyKnownApiFields() {
        val parser = KugouCookieParser()
        val parsed = bundle("token=TEST_ONLY_TOKEN; userid=TEST_ONLY_USER; dfid=TEST_ONLY_DFID")
        val descriptor = parser.describe(parsed)
        assertEquals(KugouCredentialKind.API_TOKEN, descriptor.kind)
        assertTrue(descriptor.hasToken)
        assertTrue(descriptor.hasUserId)
        assertTrue(descriptor.hasDeviceId)

        val fields = parser.parse(parsed)
        assertTrue(fields is PlatformResult.Success)
        assertEquals(
            setOf("token", "userid", "dfid"),
            (fields as PlatformResult.Success).value.fieldNames()
        )
        assertFalse(fields.value.toString().contains("TEST_ONLY"))
    }

    @Test
    fun recognizesUsertokenAliasAndRejectsMissingUserId() {
        val parser = KugouCookieParser()
        val tokenOnly = parser.describe(bundle("usertoken=TEST_ONLY_TOKEN; dfid=TEST_ONLY_DFID"))
        assertEquals(KugouCredentialKind.API_TOKEN, tokenOnly.kind)
        assertTrue(tokenOnly.hasToken)
        assertFalse(tokenOnly.hasUserId)
        assertTrue(parser.parse(bundle("usertoken=TEST_ONLY_TOKEN; dfid=TEST_ONLY_DFID")) is PlatformResult.Failure)
    }

    @Test
    fun unknownCookieIsNotMisclassifiedAsWebOrApi() {
        val parser = KugouCookieParser()
        val descriptor = parser.describe(bundle("unknown_field=TEST_ONLY_VALUE"))
        assertEquals(KugouCredentialKind.UNKNOWN, descriptor.kind)
        assertFalse(descriptor.hasToken)
        assertFalse(descriptor.hasUserId)
        assertFalse(descriptor.hasDeviceId)
        assertFalse(descriptor.hasWebMarker)
        assertTrue(parser.parse(bundle("unknown_field=TEST_ONLY_VALUE")) is PlatformResult.Failure)
    }

    @Test
    fun adapterUsesTheSameKugouCookieParser() {
        val adapter = KugouAdapter()
        assertTrue(adapter.cookieParser is KugouCookieParser)
    }
}
