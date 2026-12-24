package com.musicfusion.core.security

import com.musicfusion.core.model.SafeCode
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CredentialStoreContractTest {

    private class InMemoryCredentialStore : CredentialStore {
        private val values = mutableMapOf<CredentialId, SecretValue>()

        override fun save(id: CredentialId, value: SecretValue): CredentialStoreResult<Unit> {
            values[id] = value
            return CredentialStoreResult.Success(Unit)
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

    @Test
    fun p2T01_storeContractSupportsSaveLoadDeleteAndContains() {
        val store = InMemoryCredentialStore()
        val id = CredentialId.TEST_PRIMARY
        val secret = SecretValue.fromUtf8("TEST_TOKEN_DO_NOT_LOG_8c31")

        assertTrue(store.save(id, secret) is CredentialStoreResult.Success)
        assertTrue(store.contains(id))
        assertEquals(CredentialStoreStatus.READY, store.getStorageStatus())
        val loaded = store.load(id)
        assertTrue(loaded is CredentialStoreResult.Success)
        assertEquals("SecretValue(redacted)", (loaded as CredentialStoreResult.Success).value.toString())
        assertTrue(store.delete(id) is CredentialStoreResult.Success)
        assertFalse(store.contains(id))
    }

    @Test
    fun p2T02_credentialIdsAreFixedAndUnique() {
        val ids = CredentialId.entries
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ids.contains(CredentialId.TEST_PRIMARY))
        assertTrue(ids.contains(CredentialId.TEST_SECONDARY))
    }

    @Test
    fun p2T03_credentialRecordToStringIsRedacted() {
        val record = CredentialRecord(
            CredentialId.TEST_PRIMARY,
            SecretValue.fromUtf8("TEST_COOKIE_DO_NOT_LOG_7f29")
        )
        assertEquals("CredentialRecord(id=TEST_PRIMARY,secret=redacted)", record.toString())
        assertFalse(record.toString().contains("TEST_COOKIE_DO_NOT_LOG_7f29"))
    }

    @Test
    fun p2T04_secretValueIsReturnedAndCanBeCleared() {
        SecretRevealPolicy.resetForTest()
        SecretRevealPolicy.allow(RevealPurpose.TEST_ONLY)
        val store = InMemoryCredentialStore()
        val id = CredentialId.TEST_PRIMARY
        val secret = SecretValue.fromUtf8("TEST_QR_CONTENT_DO_NOT_LOG_4a62")
        store.save(id, secret)
        val loaded = (store.load(id) as CredentialStoreResult.Success).value
        assertContentEquals(
            "TEST_QR_CONTENT_DO_NOT_LOG_4a62".toByteArray(),
            loaded.reveal(RevealPurpose.TEST_ONLY)
        )
        loaded.clear()
        assertTrue(loaded.isCleared())
    }

    @Test
    fun p2T05_missingCredentialIsAnExplicitFailure() {
        val store = InMemoryCredentialStore()
        val result = store.load(CredentialId.TEST_SECONDARY)
        assertTrue(result is CredentialStoreResult.Failure)
        assertEquals(SafeCode.STORAGE_NOT_FOUND, (result as CredentialStoreResult.Failure).code)
        assertEquals(CredentialStoreStatus.READY, result.status)
    }

    @Test
    fun p2T06_failureSafeStringDoesNotCarryCredentialValues() {
        val failure = CredentialStoreResult.Failure(
            SafeCode.STORAGE_CORRUPTED,
            CredentialStoreStatus.CORRUPTED
        )
        val rendered = failure.safeString()
        assertEquals("CredentialStoreFailure(code=STORAGE_CORRUPTED,status=CORRUPTED)", rendered)
        assertFalse(rendered.contains("TEST_TOKEN_DO_NOT_LOG_8c31"))
        assertFalse(rendered.contains("TEST_COOKIE_DO_NOT_LOG_7f29"))
    }

    @Test
    fun p2T07_credentialRecordsDoNotEnterLogs() {
        val record = CredentialRecord(
            CredentialId.TEST_PRIMARY,
            SecretValue.fromUtf8("TEST_SESSION_ID_DO_NOT_LOG_9d18")
        )
        assertFalse(record.toString().contains("TEST_SESSION_ID_DO_NOT_LOG_9d18"))
        assertFalse(record.safeString().contains("TEST_SESSION_ID_DO_NOT_LOG_9d18"))
    }

    @Test
    fun p2T08_multipleCredentialsRemainIsolated() {
        val store = InMemoryCredentialStore()
        val first = SecretValue.fromUtf8("TEST_COOKIE_DO_NOT_LOG_7f29")
        val second = SecretValue.fromUtf8("TEST_TOKEN_DO_NOT_LOG_8c31")
        store.save(CredentialId.TEST_PRIMARY, first)
        store.save(CredentialId.TEST_SECONDARY, second)
        assertTrue(store.contains(CredentialId.TEST_PRIMARY))
        assertTrue(store.contains(CredentialId.TEST_SECONDARY))
        store.delete(CredentialId.TEST_PRIMARY)
        assertFalse(store.contains(CredentialId.TEST_PRIMARY))
        assertTrue(store.contains(CredentialId.TEST_SECONDARY))
    }
}
