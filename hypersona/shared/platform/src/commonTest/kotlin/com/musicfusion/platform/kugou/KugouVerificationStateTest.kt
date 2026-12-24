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

class KugouVerificationStateTest {

    private val apiCookie =
        "token=TEST_ONLY_API_TOKEN; userid=TEST_ONLY_API_USER; dfid=TEST_ONLY_DEVICE"

    @Test
    fun invalidCredentialMapsToRejectedAndDoesNotEraseStorage() = runBlocking {
        val store = MemoryStore()
        val verifier = RecordingVerifier(KugouVerificationResult.InvalidCredential)
        val service = KugouAccountService(store, verifier = verifier)

        service.importCookie(apiCookie)
        val result = service.validate()

        assertEquals(KugouAccountState.CREDENTIAL_REJECTED, result.state)
        assertEquals(KugouIdentityState.REJECTED, result.identityState)
        assertEquals(KugouLoginState.REJECTED, result.loginState)
        assertTrue(store.contains(CredentialId.KUGOU_COOKIE))
    }

    @Test
    fun identityVerifiedWithUnknownLoginIsNotConnected() = runBlocking {
        val store = MemoryStore()
        val service = KugouAccountService(
            store,
            verifier = RecordingVerifier(
                KugouVerificationResult.Verified(
                    displayName = "TEST_ONLY_DISPLAY",
                    identityState = KugouIdentityState.VERIFIED,
                    loginState = KugouLoginState.UNKNOWN
                )
            )
        )
        service.importCookie(apiCookie)
        val result = service.validate()

        assertEquals(KugouAccountState.IDENTITY_VERIFIED, result.state)
        assertEquals(KugouIdentityState.VERIFIED, result.identityState)
        assertEquals(KugouLoginState.UNKNOWN, result.loginState)
        assertFalse(result.state == KugouAccountState.CONNECTED)
    }

    @Test
    fun playbackDeniedDoesNotBlockConnectedOrFakeAuthorization() = runBlocking {
        val store = MemoryStore()
        val service = KugouAccountService(
            store,
            verifier = RecordingVerifier(
                KugouVerificationResult.Verified(
                    identityState = KugouIdentityState.VERIFIED,
                    loginState = KugouLoginState.ACTIVE,
                    playbackAuthorization = KugouPlaybackAuthorization.DENIED
                )
            )
        )
        service.importCookie(apiCookie)
        val result = service.validate()

        assertEquals(KugouAccountState.CONNECTED, result.state)
        assertEquals(KugouPlaybackAuthorization.DENIED, result.playbackAuthorization)
    }

    @Test
    fun playbackAuthorizationIsNotCheckedByDefault() = runBlocking {
        val store = MemoryStore()
        val service = KugouAccountService(
            store,
            verifier = RecordingVerifier(KugouVerificationResult.Verified())
        )
        service.importCookie(apiCookie)
        val result = service.validate()

        assertEquals(KugouAccountState.CONNECTED, result.state)
        assertEquals(
            KugouPlaybackAuthorization.NOT_CHECKED,
            result.playbackAuthorization
        )
    }

    @Test
    fun expiredStoredCredentialCanBeRevalidatedAfterRefresh() = runBlocking {
        val store = MemoryStore()
        val verifier = RecordingVerifier(KugouVerificationResult.Expired)
        val service = KugouAccountService(store, verifier = verifier)
        service.importCookie(apiCookie)

        assertEquals(KugouAccountState.EXPIRED, service.validate().state)

        verifier.result = KugouVerificationResult.Verified()
        val retried = service.validate()
        assertEquals(KugouAccountState.CONNECTED, retried.state)
        assertEquals(2, verifier.calls)
    }

    @Test
    fun webAndUnknownCredentialsNeverReachTheVerifier() = runBlocking {
        val webStore = MemoryStore()
        val webVerifier = RecordingVerifier(KugouVerificationResult.Verified())
        val webService = KugouAccountService(webStore, verifier = webVerifier)
        webService.importCookie("t=TEST_ONLY_T; KugooID=TEST_ONLY_ID; kg_open_key=TEST_ONLY_KEY")
        assertEquals(KugouAccountState.NOT_CONNECTED, webService.validate().state)
        assertEquals(0, webVerifier.calls)

        val unknownStore = MemoryStore()
        val unknownVerifier = RecordingVerifier(KugouVerificationResult.Verified())
        val unknownService = KugouAccountService(unknownStore, verifier = unknownVerifier)
        unknownService.importCookie("unknown_field=TEST_ONLY_VALUE")
        assertEquals(KugouAccountState.NOT_CONNECTED, unknownService.validate().state)
        assertEquals(0, unknownVerifier.calls)
    }

    @Test
    fun unavailableDetailIsSanitizedAndNeverSetsConnected() = runBlocking {
        val store = MemoryStore()
        val service = KugouAccountService(
            store,
            verifier = RecordingVerifier(
                KugouVerificationResult.Unavailable("协议暂不可用\u0000\n请稍后重试")
            )
        )
        service.importCookie(apiCookie)
        val result = service.validate()

        assertEquals(KugouAccountState.PROTOCOL_UNKNOWN, result.state)
        assertFalse(result.detail?.contains('\u0000') == true)
        assertFalse(result.detail?.contains('\n') == true)
        assertFalse(result.state == KugouAccountState.CONNECTED)
    }

    @Test
    fun verifierExceptionFailsClosedInsteadOfCrashing() = runBlocking {
        val store = MemoryStore()
        val service = KugouAccountService(
            store,
            verifier = object : KugouAccountVerifier {
                override suspend fun verify(cookieHeader: String): KugouVerificationResult =
                    throw IllegalStateException("TEST_ONLY_VERIFIER_FAILURE")
            }
        )
        service.importCookie(apiCookie)
        val result = service.validate()

        assertEquals(KugouAccountState.PROTOCOL_UNKNOWN, result.state)
        assertFalse(result.state == KugouAccountState.CONNECTED)
        assertEquals(KugouPlaybackAuthorization.NOT_CHECKED, result.playbackAuthorization)
    }

    @Test
    fun verifiedDisplayNameAndMaskedUserIdAreLengthLimited() = runBlocking {
        val store = MemoryStore()
        val service = KugouAccountService(
            store,
            verifier = RecordingVerifier(
                KugouVerificationResult.Verified(
                    displayName = "名".repeat(200),
                    maskedUserId = "1".repeat(100)
                )
            )
        )
        service.importCookie(apiCookie)
        val result = service.validate()

        assertEquals(64, result.verifiedDisplayName?.length)
        assertEquals(32, result.maskedUserId?.length)
    }

    private class RecordingVerifier(var result: KugouVerificationResult) : KugouAccountVerifier {
        var calls = 0
            private set

        override suspend fun verify(cookieHeader: String): KugouVerificationResult {
            calls += 1
            return result
        }
    }

    private class MemoryStore : CredentialStore {
        private val values = mutableMapOf<CredentialId, SecretValue>()

        override fun save(id: CredentialId, value: SecretValue): CredentialStoreResult<Unit> {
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

        override fun getStorageStatus(): CredentialStoreStatus = CredentialStoreStatus.READY
    }
}
