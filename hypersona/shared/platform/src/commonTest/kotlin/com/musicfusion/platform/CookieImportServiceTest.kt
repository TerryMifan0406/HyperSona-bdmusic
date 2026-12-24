package com.musicfusion.platform

import com.musicfusion.core.security.CookieImportResult
import com.musicfusion.core.security.CookieImportService
import com.musicfusion.core.security.SecretValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CookieImportServiceTest {

    @Test
    fun normalFictionalCookieParsesFields() {
        val result = CookieImportService().parse(
            SecretValue.fromUtf8("MUSIC_U=TEST_COOKIE_DO_NOT_LOG_7f29; __csrf=csrf")
        )
        assertTrue(result is CookieImportResult.Success)
        val bundle = (result as CookieImportResult.Success).bundle
        assertEquals(setOf("MUSIC_U", "__csrf"), bundle.fieldNames())
        assertEquals("CookieBundle(fields=[MUSIC_U, __csrf])", bundle.toString())
        assertEquals("CookieField(name=MUSIC_U,value=redacted)", bundle.field("MUSIC_U").toString())
    }

    @Test
    fun emptyMalformedAndDuplicateCookiesAreRejected() {
        val service = CookieImportService()
        assertTrue(service.parse(SecretValue.fromUtf8("")) is CookieImportResult.Failure)
        assertTrue(service.parse(SecretValue.fromUtf8("broken")) is CookieImportResult.Failure)
        assertTrue(service.parse(SecretValue.fromUtf8("a=1; a=2")) is CookieImportResult.Failure)
        assertTrue(service.parse(SecretValue.fromUtf8("a=1; =2")) is CookieImportResult.Failure)
        assertTrue(service.parse(SecretValue.fromUtf8("a=1; b")) is CookieImportResult.Failure)
    }

    @Test
    fun unknownFieldsRemainOpaqueAndAreNotMappedAutomatically() {
        val bundle = (CookieImportService().parse(
            SecretValue.fromUtf8("unknown_field=TEST_TOKEN_DO_NOT_LOG_8c31; uin=u1")
        ) as CookieImportResult.Success).bundle
        assertTrue(bundle.fieldNames().contains("unknown_field"))
        assertEquals("CookieField(name=unknown_field,value=redacted)", bundle.field("unknown_field").toString())
        assertFalse(bundle.toString().contains("TEST_TOKEN_DO_NOT_LOG_8c31"))
    }

    @Test
    fun cookieFieldDoesNotExposeValueInToString() {
        val bundle = (CookieImportService().parse(
            SecretValue.fromUtf8("token=TEST_TOKEN_DO_NOT_LOG_8c31")
        ) as CookieImportResult.Success).bundle
        val field = bundle.field("token")!!
        assertEquals("CookieField(name=token,value=redacted)", field.toString())
        assertFalse(field.toString().contains("TEST_TOKEN_DO_NOT_LOG_8c31"))
    }
}
