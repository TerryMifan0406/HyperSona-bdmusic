package com.aritxonly.bdfun.infra.bili

import org.junit.Assert.assertEquals
import org.junit.Test

class WebLoginCookiesTest {
    @Test
    fun importsOnlyWebSessionCookiesAndPreservesEncodedValues() {
        val header = "SESSDATA=fake%2Ccookie=; bili_jct=csrf; DedeUserID=12; access_key=ignored; unrelated=ignored"
        assertEquals(
            mapOf("SESSDATA" to "fake%2Ccookie=", "bili_jct" to "csrf", "DedeUserID" to "12"),
            webLoginCookies(header),
        )
    }

    @Test
    fun ignoresEmptyOrMalformedFields() {
        assertEquals(emptyMap<String, String>(), webLoginCookies("SESSDATA=; bili_jct=with space; DedeUserID"))
    }
}
