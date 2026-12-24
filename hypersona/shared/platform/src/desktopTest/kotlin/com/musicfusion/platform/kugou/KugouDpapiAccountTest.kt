package com.musicfusion.platform.kugou

import com.musicfusion.core.security.CredentialId
import com.musicfusion.core.security.CredentialStoreStatus
import com.musicfusion.core.security.WindowsDpapiCredentialStore
import java.nio.file.Files
import kotlin.io.path.readBytes
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Windows-side integration: the shared Kugou credential manager over the real
 * CurrentUser DPAPI store. Every value is TEST_ONLY data; no network request
 * is made.
 */
class KugouDpapiAccountTest {

    private val store = WindowsDpapiCredentialStore()
    private val id = CredentialId.TEST_PRIMARY
    private val token = "TEST_ONLY_M15B_DPAPI_TOKEN"
    private val cookie = "token=$token; userid=TEST_ONLY_M15B_DPAPI_USER; dfid=TEST_ONLY_M15B_DPAPI_DEVICE"

    @BeforeTest
    fun setUp() {
        store.delete(id)
    }

    @AfterTest
    fun tearDown() {
        store.delete(id)
    }

    @Test
    fun apiCredentialIsEncryptedByDpapiAndRestoredByANewService() {
        val service = KugouAccountService(store, credentialId = id)
        assertEquals(CredentialStoreStatus.READY, store.getStorageStatus())

        val imported = service.importCookie(cookie)
        assertEquals(KugouAccountState.STORED_UNVERIFIED, imported.state)
        assertTrue(store.contains(id))
        assertNoPlaintextOnDisk()

        val restarted = KugouAccountService(store, credentialId = id)
        assertEquals(KugouAccountState.STORED_UNVERIFIED, restarted.snapshot().state)
        assertEquals(KugouAccountState.CLEARED, restarted.clear().state)
        assertFalse(store.contains(id))
    }

    @Test
    fun webCookieIsNeverStoredByDpapi() {
        val service = KugouAccountService(store, credentialId = id)
        val result = service.importCookie(
            "t=TEST_ONLY_M15B_WEB_T; KugooID=TEST_ONLY_M15B_WEB_ID; " +
                "kg_open_key=TEST_ONLY_M15B_WEB_OPEN_KEY"
        )
        assertEquals(KugouAccountState.WEB_COOKIE_UNSUPPORTED, result.state)
        assertFalse(store.contains(id))
    }

    @Test
    fun defaultVerifierFailsClosedAndNeverClaimsConnected() = kotlinx.coroutines.runBlocking {
        val service = KugouAccountService(store, credentialId = id)
        service.importCookie(cookie)
        val result = service.validate()
        assertEquals(KugouAccountState.PROTOCOL_UNKNOWN, result.state)
        assertFalse(result.state == KugouAccountState.CONNECTED)
        assertEquals(KugouPlaybackAuthorization.NOT_CHECKED, result.playbackAuthorization)
    }

    private fun assertNoPlaintextOnDisk() {
        val base = WindowsDpapiCredentialStore.defaultBaseDirectory()
        if (!Files.isDirectory(base)) return
        Files.walk(base).use { stream ->
            stream.filter { Files.isRegularFile(it) }.forEach { file ->
                val text = String(file.readBytes(), Charsets.UTF_8)
                assertFalse(text.contains(token), "plaintext token in ${file.fileName}")
                assertFalse(
                    text.contains("TEST_ONLY_M15B_DPAPI_USER"),
                    "plaintext cookie in ${file.fileName}"
                )
            }
        }
    }
}
