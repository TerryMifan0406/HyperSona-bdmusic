package com.musicfusion.platform.kugou

import com.musicfusion.auth.AuthenticationResult
import com.musicfusion.auth.QrLoginSession
import com.musicfusion.core.security.CredentialId
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KugouQrLoginCoordinatorTest {

    private val transport = FakeKugouQrTransport()
    private val clock = FakeKugouClock()
    private val store = FakeKugouCredentialStore()
    private val account = KugouAccountService(store)
    private val coordinator = KugouQrLoginCoordinator(
        KugouQrAuthProvider(transport = transport, clock = clock),
        account
    )

    private fun started(): QrLoginSession {
        val started = coordinator.start()
        assertTrue(started is AuthenticationResult.QrSessionStarted)
        return (started as AuthenticationResult.QrSessionStarted).session
    }

    @Test
    fun confirmedScanPersistsCredentialAndDoesNotClaimConnected() {
        val session = started()
        transport.pollBodies = ArrayDeque(listOf(scannedBody(), confirmedBody()))

        assertEquals(KugouQrLoginUpdate.ScannedWaitingConfirmation, coordinator.poll(session))

        val update = coordinator.poll(session)
        assertTrue(update is KugouQrLoginUpdate.Confirmed)
        val confirmed = update as KugouQrLoginUpdate.Confirmed

        assertEquals(KugouAccountState.IDENTITY_VERIFIED, confirmed.snapshot.state)
        assertEquals(KugouIdentityState.VERIFIED, confirmed.snapshot.identityState)
        assertEquals(KugouLoginState.UNKNOWN, confirmed.snapshot.loginState)
        assertEquals(
            KugouPlaybackAuthorization.NOT_CHECKED,
            confirmed.snapshot.playbackAuthorization
        )
        assertTrue(store.contains(CredentialId.KUGOU_COOKIE))

        val text = confirmed.snapshot.toString() + confirmed.snapshot.safeString() +
            confirmed.facts.toString()
        assertFalse(text.contains(QR_TEST_TOKEN))
        assertFalse(text.contains(QR_TEST_USER))
        assertFalse(text.contains(QR_TEST_KEY))
    }

    @Test
    fun storedCredentialReloadsAsStoredUnverifiedAfterRestart() {
        val session = started()
        transport.pollBodies = ArrayDeque(listOf(confirmedBody()))
        coordinator.poll(session)

        // A fresh service over the same store never reports a cached CONNECTED.
        assertEquals(
            KugouAccountState.STORED_UNVERIFIED,
            KugouAccountService(store).snapshot().state
        )
    }

    @Test
    fun serverValidationStillFailsClosedWithoutVerifier() = runBlocking {
        val session = started()
        transport.pollBodies = ArrayDeque(listOf(confirmedBody()))
        coordinator.poll(session)

        val validated = coordinator.validate()
        assertEquals(KugouAccountState.PROTOCOL_UNKNOWN, validated.state)
        assertEquals(KugouIdentityState.UNKNOWN, validated.identityState)
    }

    @Test
    fun storageFailureNeverProducesAnAccountState() {
        val failingStore = FakeKugouCredentialStore(failSave = true)
        val failingCoordinator = KugouQrLoginCoordinator(
            KugouQrAuthProvider(transport = transport, clock = clock),
            KugouAccountService(failingStore)
        )
        val session = (failingCoordinator.start() as AuthenticationResult.QrSessionStarted).session
        transport.pollBodies = ArrayDeque(listOf(confirmedBody()))

        val update = failingCoordinator.poll(session)
        assertTrue(update is KugouQrLoginUpdate.Confirmed)
        val snapshot = (update as KugouQrLoginUpdate.Confirmed).snapshot

        assertEquals(KugouAccountState.STORAGE_UNAVAILABLE, snapshot.state)
        assertEquals(KugouIdentityState.UNKNOWN, snapshot.identityState)
        assertFalse(failingStore.contains(CredentialId.KUGOU_COOKIE))
    }

    @Test
    fun networkFailureSurfacesAsRetryableUpdate() {
        val session = started()
        transport.failureOnce = com.musicfusion.network.NetworkResult.Failure(
            com.musicfusion.core.model.SafeCode.NETWORK_UNAVAILABLE,
            com.musicfusion.network.NetworkFailureKind.REQUEST_TIMEOUT
        )

        val update = coordinator.poll(session)
        assertTrue(update is KugouQrLoginUpdate.Network)
        assertEquals(
            com.musicfusion.network.NetworkFailureKind.REQUEST_TIMEOUT,
            (update as KugouQrLoginUpdate.Network).failure
        )
        assertFalse(store.contains(CredentialId.KUGOU_COOKIE))
    }

    @Test
    fun cancelAfterStartClosesWithoutPersisting() {
        val session = started()
        val cancelled = coordinator.cancel(session)
        assertEquals(com.musicfusion.auth.AuthenticationStatus.CANCELLED, cancelled.status)
        assertEquals(KugouQrLoginUpdate.Closed, coordinator.poll(session))
        assertFalse(store.contains(CredentialId.KUGOU_COOKIE))
    }
}