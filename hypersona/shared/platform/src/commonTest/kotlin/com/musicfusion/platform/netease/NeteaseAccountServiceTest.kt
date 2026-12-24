package com.musicfusion.platform.netease

import com.musicfusion.core.model.SafeCode
import com.musicfusion.core.security.CredentialId
import com.musicfusion.core.security.CredentialStore
import com.musicfusion.core.security.CredentialStoreResult
import com.musicfusion.core.security.CredentialStoreStatus
import com.musicfusion.core.security.SecretValue
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class NeteaseAccountServiceTest {
    @Test
    fun importRequiresMusicUAndSurvivesColdStart() {
        val store = MemoryStore()
        val service = NeteaseAccountService(store)
        val invalid = service.importCookie("__csrf=only")
        assertEquals(NeteaseAccountState.INVALID_COOKIE, invalid.state)
        assertFalse(store.contains(CredentialId.NETEASE_COOKIE))

        val imported = service.importCookie(
            "MUSIC_U=TEST_COOKIE_SECRET; __csrf=TEST_CSRF; NMTID=TEST_NMTID"
        )
        assertEquals(NeteaseAccountState.STORED_UNVERIFIED, imported.state)
        assertEquals(3, imported.descriptor?.fieldNames?.size)
        assertTrue(store.contains(CredentialId.NETEASE_COOKIE))
        assertFalse(imported.toString().contains("TEST_COOKIE_SECRET"))

        val cold = NeteaseAccountService(store)
        assertEquals(NeteaseAccountState.STORED_UNVERIFIED, cold.snapshot().state)
        assertEquals(NeteaseAccountState.CLEARED, cold.clear().state)
        assertEquals(NeteaseAccountState.NOT_CONNECTED, cold.snapshot().state)
    }

    @Test
    fun validateOnlyConnectsAfterVerifierConfirmsProfile() = runBlocking {
        val store = MemoryStore()
        var seenHeader = ""
        val service = NeteaseAccountService(
            store,
            verifier = object : NeteaseAccountVerifier {
                override suspend fun verify(cookieHeader: String): NeteaseVerificationResult {
                    seenHeader = cookieHeader
                    return NeteaseVerificationResult.Verified(
                        displayName = "测试用户",
                        avatarUrl = "https://example.invalid/avatar.jpg",
                        maskedUserId = "12***89"
                    )
                }
            }
        )
        service.importCookie("MUSIC_U=TEST_ONLY_SECRET; __csrf=TEST_CSRF")
        val verified = service.validate()
        assertEquals(NeteaseAccountState.CONNECTED, verified.state)
        assertEquals("测试用户", verified.verifiedDisplayName)
        assertEquals("12***89", verified.maskedUserId)
        assertTrue(seenHeader.contains("MUSIC_U=TEST_ONLY_SECRET"))
        assertTrue(!verified.toString().contains("TEST_ONLY_SECRET"))
    }

    @Test
    fun rejectedVerifierDoesNotProduceConnected() = runBlocking {
        val service = NeteaseAccountService(
            MemoryStore(),
            verifier = object : NeteaseAccountVerifier {
                override suspend fun verify(cookieHeader: String): NeteaseVerificationResult =
                    NeteaseVerificationResult.InvalidCredential
            }
        )
        service.importCookie("MUSIC_U=TEST_ONLY")
        assertEquals(NeteaseAccountState.CREDENTIAL_REJECTED, service.validate().state)
    }

    private class MemoryStore : CredentialStore {
        private val values = mutableMapOf<CredentialId, SecretValue>()

        override fun save(id: CredentialId, value: SecretValue): CredentialStoreResult<Unit> {
            values[id] = value
            return CredentialStoreResult.Success(Unit)
        }

        override fun load(id: CredentialId): CredentialStoreResult<SecretValue> {
            val value = values[id]
                ?: return CredentialStoreResult.Failure(
                    SafeCode.STORAGE_NOT_FOUND,
                    CredentialStoreStatus.READY
                )
            return CredentialStoreResult.Success(value)
        }

        override fun delete(id: CredentialId): CredentialStoreResult<Unit> {
            values.remove(id)
            return CredentialStoreResult.Success(Unit)
        }

        override fun contains(id: CredentialId): Boolean = values.containsKey(id)

        override fun getStorageStatus(): CredentialStoreStatus = CredentialStoreStatus.READY
    }
}
