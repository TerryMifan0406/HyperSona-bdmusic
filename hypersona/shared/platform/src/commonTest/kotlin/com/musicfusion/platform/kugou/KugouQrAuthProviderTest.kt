package com.musicfusion.platform.kugou

import com.musicfusion.auth.AuthenticationMethod
import com.musicfusion.auth.AuthenticationResult
import com.musicfusion.auth.AuthenticationState
import com.musicfusion.auth.AuthenticationStatus
import com.musicfusion.auth.CredentialKind
import com.musicfusion.auth.QrLoginSession
import com.musicfusion.core.model.SafeCode
import com.musicfusion.core.security.CredentialId
import com.musicfusion.network.NetworkFailureKind
import com.musicfusion.network.NetworkResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KugouQrAuthProviderTest {

    private val transport = FakeKugouQrTransport()
    private val clock = FakeKugouClock()

    private fun provider(
        identity: KugouQrClientIdentity = KugouQrClientIdentity.DOCUMENTED
    ): KugouQrAuthProvider = KugouQrAuthProvider(
        transport = transport,
        identity = identity,
        clock = clock
    )

    private fun started(provider: KugouQrAuthProvider): QrLoginSession {
        val started = provider.startQrLogin()
        assertTrue(started is AuthenticationResult.QrSessionStarted)
        return (started as AuthenticationResult.QrSessionStarted).session
    }

    @Test
    fun startUsesHttpsAndDocumentedIdentityWithoutLeakingKey() {
        val session = started(provider())

        assertEquals(AuthenticationState.QR_WAITING_FOR_SCAN, session.state)
        assertEquals(1, transport.requests.size)
        val request = transport.requests.first()
        assertEquals("https", request.url.scheme)
        assertEquals("login-user.kugou.com", request.url.host)
        assertEquals("/v2/qrcode", request.url.path)
        val names = request.url.queryNames()
        for (expected in listOf(
            "dfid", "mid", "uuid", "clientver", "clienttime",
            "appid", "type", "plat", "qrcode_txt", "srcappid", "signature"
        )) {
            assertTrue(expected in names, "missing query parameter: $expected")
        }

        assertFalse(session.toString().contains(QR_TEST_KEY))
        assertFalse(session.safeString().contains(QR_TEST_KEY))
    }

    @Test
    fun configuredDeviceIdentityIsUsedForDfidAndMid() {
        started(
            provider(
                KugouQrClientIdentity(deviceId = "devtest0123", machineId = "midtest456")
            )
        )
        val names = transport.requests.first().url.queryNames()
        assertTrue("dfid" in names)
        assertTrue("mid" in names)
        assertFalse(KugouQrClientIdentity().safeString().contains("devtest0123"))
    }

    @Test
    fun webSignatureMatchesReferenceVector() {
        val params = linkedMapOf(
            "dfid" to "-",
            "mid" to "-",
            "uuid" to "-",
            "clientver" to "11440",
            "clienttime" to "1700000000",
            "appid" to "3116",
            "plat" to "4",
            "qrcode" to QR_TEST_KEY,
            "srcappid" to "2919"
        )
        assertEquals("b13bd8590265e7621b0a939016aeb21a", KugouWebSignature.sign(params))
    }

    @Test
    fun qrContentUsesTheDocumentedH5Page() {
        assertEquals(
            "https://h5.kugou.com/apps/loginQRCode/html/index.html?qrcode=$QR_TEST_KEY",
            KugouQrRequests.qrContent(QR_TEST_KEY)
        )
    }

    @Test
    fun dataStatusIsPreferredOverRootStatus() {
        val provider = provider()
        val session = started(provider)
        transport.pollBodies = ArrayDeque(
            listOf(
                """{"status":1,"error_code":0,"data":{"status":4,"token":"$QR_TEST_TOKEN","userid":"$QR_TEST_USER"}}"""
            )
        )
        assertTrue(provider.pollStatus(session) is KugouQrPollStatus.Confirmed)
    }

    @Test
    fun compatScanStatusIsTreatedAsScanned() {
        val provider = provider()
        val session = started(provider)
        transport.pollBodies = ArrayDeque(listOf("""{"status":803,"error_code":0}"""))
        assertEquals(
            KugouQrPollStatus.ScannedWaitingConfirmation,
            provider.pollStatus(session)
        )
    }

    @Test
    fun pollMapsWaitingScannedAndConfirmed() {
        val provider = provider()
        val session = started(provider)
        transport.pollBodies = ArrayDeque(listOf(waitingBody(), scannedBody(), confirmedBody()))

        val waiting = provider.pollQrLogin(session)
        assertTrue(waiting is AuthenticationResult.Pending)
        assertEquals(
            AuthenticationState.QR_WAITING_FOR_SCAN,
            (waiting as AuthenticationResult.Pending).state
        )

        val scanned = provider.pollQrLogin(session)
        assertTrue(scanned is AuthenticationResult.Pending)
        assertEquals(
            AuthenticationState.QR_SCANNED_WAITING_CONFIRMATION,
            (scanned as AuthenticationResult.Pending).state
        )

        val confirmed = provider.pollQrLogin(session)
        assertTrue(confirmed is AuthenticationResult.Success)
        val credential = (confirmed as AuthenticationResult.Success).credential
        assertEquals(CredentialKind.QR_LOGIN_CREDENTIAL, credential.metadata.kind)
        assertEquals(CredentialId.KUGOU_COOKIE, credential.metadata.credentialId)
        assertTrue(session.isTerminal())
        assertEquals(AuthenticationState.AUTHENTICATED, session.state)

        assertFalse(credential.toString().contains(QR_TEST_TOKEN))
        assertFalse(credential.metadata.toString().contains(QR_TEST_USER))
        assertFalse(session.toString().contains(QR_TEST_TOKEN))
    }

    @Test
    fun confirmedFactsCarryVipPresenceAndMaskedUserIdOnly() {
        val provider = provider()
        val session = started(provider)
        transport.pollBodies = ArrayDeque(listOf(scannedBody(), confirmedBody()))

        provider.pollStatus(session)
        val status = provider.pollStatus(session)
        assertTrue(status is KugouQrPollStatus.Confirmed)
        val facts = (status as KugouQrPollStatus.Confirmed).facts

        assertTrue(facts.hasVipToken)
        assertTrue(facts.sessionCookie.contains("vip_token=$QR_TEST_VIP"))
        assertTrue(facts.sessionCookie.contains("vip_type=6"))
        assertEquals(1001, facts.appId)
        assertTrue(facts.maskedUserId.contains("***"))
        val text = facts.toString() + facts.safeString()
        assertFalse(text.contains(QR_TEST_TOKEN))
        assertFalse(text.contains(QR_TEST_USER))
        assertFalse(text.contains(QR_TEST_VIP))
    }

    @Test
    fun missingVipTokenIsReportedAsAbsent() {
        val provider = provider()
        val session = started(provider)
        transport.pollBodies = ArrayDeque(listOf(confirmedBody(vipToken = null)))
        val status = provider.pollStatus(session)
        assertTrue(status is KugouQrPollStatus.Confirmed)
        assertFalse((status as KugouQrPollStatus.Confirmed).facts.hasVipToken)
    }

    @Test
    fun statusZeroExpiresAndClosesSession() {
        val provider = provider()
        val session = started(provider)
        transport.pollBodies = ArrayDeque(listOf(expiredBody()))

        val poll = provider.pollQrLogin(session)
        assertTrue(poll is AuthenticationResult.Failure)
        assertEquals(AuthenticationStatus.EXPIRED, (poll as AuthenticationResult.Failure).status)
        assertEquals(SafeCode.AUTH_QR_EXPIRED, poll.error.code)
        assertEquals(AuthenticationState.EXPIRED, session.state)
        assertTrue(session.isTerminal())
        assertEquals(KugouQrPollStatus.Closed, provider.pollStatus(session))
    }

    @Test
    fun unknownServerStatusFailsClosedInsteadOfSucceeding() {
        val provider = provider()
        val session = started(provider)
        transport.pollBodies = ArrayDeque(listOf("""{"status":9,"error_code":0}"""))

        val poll = provider.pollQrLogin(session)
        assertTrue(poll is AuthenticationResult.Failure)
        assertEquals(SafeCode.AUTH_DENIED, (poll as AuthenticationResult.Failure).error.code)
        assertTrue(session.isTerminal())
        assertEquals(AuthenticationState.FAILED, session.state)
    }

    @Test
    fun confirmedWithoutTokenOrUserIdFailsClosed() {
        val provider = provider()
        val session = started(provider)
        transport.pollBodies = ArrayDeque(
            listOf("""{"status":4,"error_code":0,"data":{"userid":"123456"}}""")
        )

        val poll = provider.pollQrLogin(session)
        assertTrue(poll is AuthenticationResult.Failure)
        assertEquals(SafeCode.INTERNAL_ERROR, (poll as AuthenticationResult.Failure).error.code)
        assertTrue(session.isTerminal())
        assertEquals(AuthenticationState.FAILED, session.state)
    }

    @Test
    fun malformedCreateResponseFailsClosed() {
        transport.createBody = "<html>not json</html>"
        val result = provider().startQrLogin()
        assertTrue(result is AuthenticationResult.Failure)
        assertEquals(SafeCode.INTERNAL_ERROR, (result as AuthenticationResult.Failure).error.code)
        assertEquals(1, transport.requests.size)
    }

    @Test
    fun transientNetworkFailureKeepsSessionAliveAndRetryWorks() {
        val provider = provider()
        val session = started(provider)
        transport.failureOnce = NetworkResult.Failure(
            SafeCode.NETWORK_UNAVAILABLE,
            NetworkFailureKind.UNREACHABLE
        )

        val status = provider.pollStatus(session)
        assertTrue(status is KugouQrPollStatus.Network)
        assertEquals(NetworkFailureKind.UNREACHABLE, (status as KugouQrPollStatus.Network).failure)
        assertFalse(session.isTerminal())

        transport.pollBodies = ArrayDeque(listOf(confirmedBody()))
        val retried = provider.pollStatus(session)
        assertTrue(retried is KugouQrPollStatus.Confirmed)
    }

    @Test
    fun localClockExpiryStopsPollingWithoutRequest() {
        val provider = provider()
        val session = started(provider)
        clock.now += 181_000L

        val status = provider.pollStatus(session)
        assertEquals(KugouQrPollStatus.Expired, status)
        assertEquals(AuthenticationState.EXPIRED, session.state)
        assertEquals(1, transport.requests.size)
    }

    @Test
    fun cancelClosesSessionAndStopsPolling() {
        val provider = provider()
        val session = started(provider)

        val cancelled = provider.cancelQrLogin(session)
        assertEquals(AuthenticationStatus.CANCELLED, cancelled.status)
        assertTrue(session.isTerminal())
        assertEquals(AuthenticationState.CANCELLED, session.state)
        assertEquals(KugouQrPollStatus.Closed, provider.pollStatus(session))
        assertEquals(1, transport.requests.size)
    }

    @Test
    fun nonQrMethodIsNotSupported() {
        val result = provider().startQrLogin(AuthenticationMethod.COOKIE_IMPORT)
        assertTrue(result is AuthenticationResult.NotSupported)
        assertEquals(0, transport.requests.size)
    }
}
