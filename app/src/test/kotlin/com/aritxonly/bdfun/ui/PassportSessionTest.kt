package com.aritxonly.bdfun.ui

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class PassportSessionTest {
    @Test fun repeatLoginClearsOnlyAccountCookiesBeforeNavigation() = runBlocking {
        val shared = mutableSetOf("SESSDATA", "bili_jct", "buvid3")
        val local = mutableSetOf("SESSDATA", "sid", "locale")
        val ready = preparePassportSession({ url ->
            (shared + if (url.contains("passport.")) local else emptySet()).joinToString("; ") { "$it=value" }
        }) { url, cookie ->
            assertTrue(url.endsWith(".bilibili.com/"))
            assertTrue(cookie.contains("Max-Age=0"))
            val target = if (cookie.contains("Domain=")) shared else local
            target.remove(cookie.substringBefore('='))
        }
        assertTrue(ready)
        assertEquals(setOf("buvid3"), shared)
        assertEquals(setOf("locale"), local)
    }

    @Test fun oldSessionCannotBeImportedWhenExpiryFails() = runBlocking {
        assertFalse(preparePassportSession({ "SESSDATA=previous" }) { _, _ -> })
        assertTrue(preparePassportSession({ "" }) { _, _ -> fail("no cookie to expire") })
    }
}
