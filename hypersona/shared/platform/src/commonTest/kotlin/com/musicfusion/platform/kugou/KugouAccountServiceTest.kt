package com.musicfusion.platform.kugou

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
import kotlin.test.assertTrue

class KugouAccountServiceTest {

    private val cookie =
        "token=TEST_TOKEN_DO_NOT_LOG_8c31; userid=TEST_USER_DO_NOT_LOG_4a62; " +
            "dfid=device; KUGOU_API_MID=mid; KugouID=TEST_USER_DO_NOT_LOG_4a62"

    @Test
    fun importsValidCookieIntoEncryptedStoreAndSurvivesNewService() {
        val store = MemoryStore()
        val first = KugouAccountService(store)
        val imported = first.importCookie(cookie)
        assertEquals(KugouAccountState.STORED_UNVERIFIED, imported.state)
        assertEquals(KugouCredentialKind.API_TOKEN, imported.descriptor?.kind)
        assertTrue(imported.descriptor?.hasToken == true)
        assertTrue(imported.descriptor?.hasUserId == true)
        assertTrue(imported.descriptor?.hasDeviceId == true)
        assertEquals(1, store.values.size)
        assertTrue(store.contains(CredentialId.KUGOU_COOKIE))
        assertFalse(imported.safeString().contains("TEST_TOKEN_DO_NOT_LOG_8c31"))
        assertFalse(imported.toString().contains("TEST_USER_DO_NOT_LOG_4a62"))

        val second = KugouAccountService(store)
        assertEquals(KugouAccountState.STORED_UNVERIFIED, second.snapshot().state)
    }

    @Test
    fun rejectsMalformedAndMissingRequiredFields() {
        val service = KugouAccountService(MemoryStore())
        assertEquals(KugouAccountState.INVALID_COOKIE, service.importCookie("").state)
        assertEquals(KugouAccountState.INVALID_COOKIE, service.importCookie("not-a-cookie").state)
        val missingToken = service.importCookie("userid=1; dfid=d")
        assertEquals(KugouAccountState.INVALID_COOKIE, missingToken.state)
        assertTrue(missingToken.detail?.contains("token") == true)
        val missingUser = service.importCookie("token=abc; dfid=d")
        assertEquals(KugouAccountState.INVALID_COOKIE, missingUser.state)
        assertTrue(missingUser.detail?.contains("userid") == true)
    }

    @Test
    fun webCookieIsClassifiedButNeverStoredAsApiToken() = runBlocking {
        val webCookie =
            "t=TEST_ONLY_WEB_T; KugooID=TEST_ONLY_WEB_ID; UserName=TEST_ONLY_WEB_NAME; " +
                "kg_mid=TEST_ONLY_WEB_MID; mid=TEST_ONLY_WEB_MID2; dfid=TEST_ONLY_WEB_DFID; " +
                "kg_dfid=TEST_ONLY_WEB_DFID2; kg_open_key=TEST_ONLY_WEB_OPEN_KEY"
        val store = MemoryStore()
        val service = KugouAccountService(store)
        val imported = service.importCookie(webCookie)
        assertEquals(KugouAccountState.WEB_COOKIE_UNSUPPORTED, imported.state)
        assertEquals(KugouCredentialKind.WEB_COOKIE, imported.descriptor?.kind)
        assertEquals(8, imported.descriptor?.fieldNames?.size)
        assertFalse(imported.descriptor?.hasToken == true)
        assertFalse(imported.descriptor?.hasUserId == true)
        assertTrue(imported.descriptor?.hasDeviceId == true)
        assertTrue(imported.detail?.contains("网页 Cookie") == true)
        assertFalse(imported.detail?.contains("TEST_ONLY") == true)
        assertFalse(store.contains(CredentialId.KUGOU_COOKIE))
        assertEquals(KugouAccountState.NOT_CONNECTED, service.validate().state)
        assertFalse(store.contains(CredentialId.KUGOU_COOKIE))
    }

    @Test
    fun unknownCookieGetsExplicitUnknownCredentialState() {
        val store = MemoryStore()
        val imported = KugouAccountService(store).importCookie("unknown_field=TEST_ONLY_VALUE")
        assertEquals(KugouAccountState.UNKNOWN_CREDENTIAL, imported.state)
        assertEquals(KugouCredentialKind.UNKNOWN, imported.descriptor?.kind)
        assertTrue(imported.detail?.contains("无法识别") == true)
        assertFalse(imported.detail?.contains("TEST_ONLY") == true)
        assertFalse(store.contains(CredentialId.KUGOU_COOKIE))
    }

    @Test
    fun storageFailuresFailClosedAndClearRemovesCredential() {
        val failing = MemoryStore(failSave = true)
        val failingService = KugouAccountService(failing)
        assertEquals(KugouAccountState.STORAGE_UNAVAILABLE, failingService.importCookie(cookie).state)

        val store = MemoryStore()
        val service = KugouAccountService(store)
        service.importCookie(cookie)
        assertEquals(KugouAccountState.CLEARED, service.clear().state)
        assertEquals(KugouAccountState.NOT_CONNECTED, service.snapshot().state)
        assertFalse(store.contains(CredentialId.KUGOU_COOKIE))
    }

    @Test
    fun corruptedStoredSecretIsReportedWithoutCrash() {
        val store = MemoryStore(storedOverride = SecretValue.fromUtf8("broken-cookie"))
        val snapshot = KugouAccountService(store).snapshot()
        assertEquals(KugouAccountState.STORAGE_CORRUPTED, snapshot.state)
        assertFalse(snapshot.safeString().contains("broken-cookie"))
    }

    @Test
    fun validationIsExplicitlyUnknownWithoutVerifiedProtocol() = runBlocking {
        val store = MemoryStore()
        val service = KugouAccountService(store)
        service.importCookie(cookie)
        val result = service.validate()
        assertEquals(KugouAccountState.PROTOCOL_UNKNOWN, result.state)
        assertTrue(result.detail?.contains("协议尚未验证") == true)
    }

    @Test
    fun validationMapsVerifiedExpiredAndNetworkResults() = runBlocking {
        val verified = KugouAccountService(
            MemoryStore().also { it.values[CredentialId.KUGOU_COOKIE] = SecretValue.fromUtf8(cookie) },
            verifier = FakeVerifier(KugouVerificationResult.Verified("昵称"))
        ).validate()
        assertEquals(KugouAccountState.CONNECTED, verified.state)
        assertEquals("昵称", verified.verifiedDisplayName)

        val expired = KugouAccountService(
            MemoryStore().also { it.values[CredentialId.KUGOU_COOKIE] = SecretValue.fromUtf8(cookie) },
            verifier = FakeVerifier(KugouVerificationResult.Expired)
        ).validate()
        assertEquals(KugouAccountState.EXPIRED, expired.state)

        val network = KugouAccountService(
            MemoryStore().also { it.values[CredentialId.KUGOU_COOKIE] = SecretValue.fromUtf8(cookie) },
            verifier = FakeVerifier(KugouVerificationResult.NetworkError)
        ).validate()
        assertEquals(KugouAccountState.NETWORK_ERROR, network.state)
    }

    private class FakeVerifier(private val result: KugouVerificationResult) : KugouAccountVerifier {
        override suspend fun verify(cookieHeader: String): KugouVerificationResult = result
    }

    private class MemoryStore(
        private val failSave: Boolean = false,
        private val storedOverride: SecretValue? = null
    ) : CredentialStore {
        val values = mutableMapOf<CredentialId, SecretValue>()

        override fun save(id: CredentialId, value: SecretValue): CredentialStoreResult<Unit> {
            if (failSave) {
                return CredentialStoreResult.Failure(SafeCode.STORAGE_UNAVAILABLE, CredentialStoreStatus.UNAVAILABLE)
            }
            values[id] = value
            return CredentialStoreResult.Success(Unit)
        }

        override fun load(id: CredentialId): CredentialStoreResult<SecretValue> {
            if (id == CredentialId.KUGOU_COOKIE && storedOverride != null) {
                return CredentialStoreResult.Success(storedOverride)
            }
            return values[id]?.let { CredentialStoreResult.Success(it) }
                ?: CredentialStoreResult.Failure(SafeCode.STORAGE_NOT_FOUND, CredentialStoreStatus.READY)
        }

        override fun delete(id: CredentialId): CredentialStoreResult<Unit> {
            values.remove(id)
            return CredentialStoreResult.Success(Unit)
        }

        override fun contains(id: CredentialId): Boolean =
            id == CredentialId.KUGOU_COOKIE && storedOverride != null || values.containsKey(id)

        override fun getStorageStatus(): CredentialStoreStatus =
            if (failSave) CredentialStoreStatus.UNAVAILABLE else CredentialStoreStatus.READY
    }
}
