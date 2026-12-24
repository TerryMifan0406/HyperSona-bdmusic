package com.musicfusion.platform.kugou

import com.musicfusion.core.model.SafeCode
import com.musicfusion.core.security.CredentialId
import com.musicfusion.core.security.CredentialStore
import com.musicfusion.core.security.CredentialStoreResult
import com.musicfusion.core.security.CredentialStoreStatus
import com.musicfusion.core.security.SecretValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class KugouCredentialManagerTest {

    private val apiCookie =
        "token=TEST_ONLY_API_TOKEN; userid=TEST_ONLY_API_USER; dfid=TEST_ONLY_DEVICE"

    private val webCookie =
        "t=TEST_ONLY_WEB_T; KugooID=TEST_ONLY_WEB_ID; UserName=TEST_ONLY_WEB_NAME; " +
            "kg_mid=TEST_ONLY_WEB_MID; kg_open_key=TEST_ONLY_WEB_OPEN_KEY"

    @Test
    fun validApiTokenIsStoredAndLoadedOnlyAsApiToken() {
        val store = MemoryStore()
        val manager = KugouCredentialManager(store)

        val imported = manager.importCookie(apiCookie)
        assertIs<KugouCredentialImportResult.Stored>(imported)
        assertEquals(KugouCredentialKind.API_TOKEN, imported.descriptor.kind)
        assertTrue(store.values.containsKey(CredentialId.KUGOU_COOKIE))

        val loaded = manager.load()
        assertIs<KugouCredentialLoadResult.ApiToken>(loaded)
        assertEquals(apiCookie, loaded.cookieHeader)
        assertFalse(loaded.toString().contains("TEST_ONLY_API_TOKEN"))
    }

    @Test
    fun webCookieIsClassifiedButNeverStoredOrReturnedAsApiToken() {
        val store = MemoryStore()
        val manager = KugouCredentialManager(store)

        val imported = manager.importCookie(webCookie)
        assertIs<KugouCredentialImportResult.WebUnsupported>(imported)
        assertEquals(KugouCredentialKind.WEB_COOKIE, imported.descriptor.kind)
        assertFalse(imported.descriptor.hasToken)
        assertFalse(imported.descriptor.hasUserId)
        assertFalse(store.values.containsKey(CredentialId.KUGOU_COOKIE))
        assertIs<KugouCredentialLoadResult.Missing>(manager.load())
    }

    @Test
    fun unknownCookieIsNeverStored() {
        val store = MemoryStore()
        val imported = KugouCredentialManager(store).importCookie("unknown_field=TEST_ONLY_VALUE")
        assertIs<KugouCredentialImportResult.Unknown>(imported)
        assertFalse(store.values.containsKey(CredentialId.KUGOU_COOKIE))
    }

    @Test
    fun missingRequiredFieldsAreRejectedBeforeStorage() {
        val store = MemoryStore()
        val manager = KugouCredentialManager(store)
        val missingToken = manager.importCookie("userid=1; dfid=d")
        assertIs<KugouCredentialImportResult.Invalid>(missingToken)
        assertTrue(missingToken.detail.contains("token"))

        val missingUser = manager.importCookie("token=abc; dfid=d")
        assertIs<KugouCredentialImportResult.Invalid>(missingUser)
        assertTrue(missingUser.detail.contains("userid"))
        assertFalse(store.values.containsKey(CredentialId.KUGOU_COOKIE))
    }

    @Test
    fun storageFailureFailsClosed() {
        val manager = KugouCredentialManager(MemoryStore(failSave = true))
        val imported = manager.importCookie(apiCookie)
        assertIs<KugouCredentialImportResult.StorageFailure>(imported)
        assertEquals(CredentialStoreStatus.UNAVAILABLE, imported.failure.status)
    }

    @Test
    fun storedWebCookieIsReportedUnsupportedAndNeverApi() {
        val store = MemoryStore(
            stored = SecretValue.fromUtf8(webCookie)
        )
        val loaded = KugouCredentialManager(store).load()
        assertIs<KugouCredentialLoadResult.WebUnsupported>(loaded)
        assertEquals(KugouCredentialKind.WEB_COOKIE, loaded.descriptor.kind)
    }

    @Test
    fun storedUnknownOrIncompleteCredentialIsCorrupted() {
        val unknown = MemoryStore(stored = SecretValue.fromUtf8("unknown_field=TEST_ONLY_VALUE"))
        assertIs<KugouCredentialLoadResult.Corrupted>(KugouCredentialManager(unknown).load())

        val incomplete = MemoryStore(stored = SecretValue.fromUtf8("token=TEST_ONLY_ONLY_TOKEN"))
        assertIs<KugouCredentialLoadResult.Corrupted>(KugouCredentialManager(incomplete).load())
    }

    @Test
    fun clearRemovesOnlyTheConfiguredCredential() {
        val store = MemoryStore()
        val manager = KugouCredentialManager(store)
        manager.importCookie(apiCookie)
        assertIs<KugouCredentialClearResult.Cleared>(manager.clear())
        assertFalse(store.values.containsKey(CredentialId.KUGOU_COOKIE))
        assertIs<KugouCredentialLoadResult.Missing>(manager.load())
    }

    private class MemoryStore(
        private val failSave: Boolean = false,
        private val stored: SecretValue? = null
    ) : CredentialStore {
        val values = mutableMapOf<CredentialId, SecretValue>()

        init {
            if (stored != null) values[CredentialId.KUGOU_COOKIE] = stored
        }

        override fun save(id: CredentialId, value: SecretValue): CredentialStoreResult<Unit> {
            if (failSave) {
                return CredentialStoreResult.Failure(
                    SafeCode.STORAGE_UNAVAILABLE,
                    CredentialStoreStatus.UNAVAILABLE
                )
            }
            values[id] = value
            return CredentialStoreResult.Success(Unit)
        }

        override fun load(id: CredentialId): CredentialStoreResult<SecretValue> =
            values[id]?.let { CredentialStoreResult.Success(it) }
                ?: CredentialStoreResult.Failure(
                    SafeCode.STORAGE_NOT_FOUND,
                    CredentialStoreStatus.READY
                )

        override fun delete(id: CredentialId): CredentialStoreResult<Unit> {
            values.remove(id)
            return CredentialStoreResult.Success(Unit)
        }

        override fun contains(id: CredentialId): Boolean = values.containsKey(id)

        override fun getStorageStatus(): CredentialStoreStatus =
            if (failSave) CredentialStoreStatus.UNAVAILABLE else CredentialStoreStatus.READY
    }
}
