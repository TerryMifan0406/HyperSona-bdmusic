package com.musicfusion.auth

import com.musicfusion.core.model.SafeCode
import com.musicfusion.core.security.CredentialId
import com.musicfusion.core.security.CredentialStore
import com.musicfusion.core.security.CredentialStoreResult
import com.musicfusion.core.security.CredentialStoreStatus
import com.musicfusion.core.security.SecretValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AuthCredentialRepositoryTest {

    @Test
    fun onlyAllowedCredentialKindsPersist() {
        val store = FakeCredentialStore()
        val repo = AuthCredentialRepository(store)
        val allowed = AuthenticationCredential(
            metadata(CredentialKind.QR_LOGIN_CREDENTIAL, CredentialId.TEST_PRIMARY),
            SecretValue.fromUtf8("TEST_TOKEN_DO_NOT_LOG_8c31")
        )
        val raw = AuthenticationCredential(
            metadata(CredentialKind.RAW_COOKIE, CredentialId.TEST_SECONDARY),
            SecretValue.fromUtf8("TEST_COOKIE_DO_NOT_LOG_7f29")
        )
        val unknown = AuthenticationCredential(
            metadata(CredentialKind.UNKNOWN, CredentialId.TEST_SECONDARY),
            SecretValue.fromUtf8("TEST_SESSION_ID_DO_NOT_LOG_9d18")
        )
        assertTrue(repo.save(allowed) is CredentialStoreResult.Success)
        assertTrue(repo.save(raw) is CredentialStoreResult.Failure)
        assertEquals(SafeCode.STORAGE_ACCESS_DENIED, (repo.save(raw) as CredentialStoreResult.Failure).code)
        assertTrue(repo.save(unknown) is CredentialStoreResult.Failure)
        assertTrue(store.contains(CredentialId.TEST_PRIMARY))
        assertFalse(store.contains(CredentialId.TEST_SECONDARY))
    }

    @Test
    fun logoutDeletesCredentialThroughStore() {
        val store = FakeCredentialStore()
        val repo = AuthCredentialRepository(store)
        val credential = AuthenticationCredential(
            metadata(CredentialKind.QR_LOGIN_CREDENTIAL, CredentialId.TEST_PRIMARY),
            SecretValue.fromUtf8("TEST_QR_CONTENT_DO_NOT_LOG_4a62")
        )
        repo.save(credential)
        assertTrue(store.contains(CredentialId.TEST_PRIMARY))
        assertTrue(repo.delete(CredentialId.TEST_PRIMARY) is CredentialStoreResult.Success)
        assertFalse(store.contains(CredentialId.TEST_PRIMARY))
    }

    @Test
    fun storeFailureIsMappedWithoutRawCredential() {
        val store = FakeCredentialStore(failOnSave = true)
        val repo = AuthCredentialRepository(store)
        val credential = AuthenticationCredential(
            metadata(CredentialKind.QR_LOGIN_CREDENTIAL, CredentialId.TEST_PRIMARY),
            SecretValue.fromUtf8("TEST_TOKEN_DO_NOT_LOG_8c31")
        )
        val result = repo.save(credential)
        assertTrue(result is CredentialStoreResult.Failure)
        assertFalse(result.safeString().contains("TEST_TOKEN_DO_NOT_LOG_8c31"))
    }

    private fun metadata(kind: CredentialKind, id: CredentialId): CredentialMetadata =
        CredentialMetadata(
            provider = AuthenticationProvider.TEST_PROVIDER,
            kind = kind,
            credentialId = id,
            issuedAtEpochMillis = 1_000,
            expiry = CredentialExpiry(2_000),
            refreshCapable = false
        )

    private class FakeCredentialStore(
        private val failOnSave: Boolean = false
    ) : CredentialStore {
        private val values = mutableMapOf<CredentialId, SecretValue>()

        override fun save(id: CredentialId, value: SecretValue): CredentialStoreResult<Unit> =
            if (failOnSave) {
                CredentialStoreResult.Failure(SafeCode.STORAGE_UNAVAILABLE, CredentialStoreStatus.UNAVAILABLE)
            } else {
                values[id] = value
                CredentialStoreResult.Success(Unit)
            }

        override fun load(id: CredentialId): CredentialStoreResult<SecretValue> =
            values[id]?.let { CredentialStoreResult.Success(it) }
                ?: CredentialStoreResult.Failure(SafeCode.STORAGE_NOT_FOUND, CredentialStoreStatus.READY)

        override fun delete(id: CredentialId): CredentialStoreResult<Unit> {
            values.remove(id)
            return CredentialStoreResult.Success(Unit)
        }

        override fun contains(id: CredentialId): Boolean = values.containsKey(id)

        override fun getStorageStatus(): CredentialStoreStatus = CredentialStoreStatus.READY
    }
}
