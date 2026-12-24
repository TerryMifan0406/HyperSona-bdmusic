package com.musicfusion.auth

import com.musicfusion.core.security.AuthUserMessage
import com.musicfusion.core.security.CredentialId
import com.musicfusion.core.security.SecretValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class QrLoginSessionTest {

    @Test
    fun qrSessionToStringAndSafeStringAreRedacted() {
        val session = newSession()
        val text = session.toString() + "|" + session.safeString()
        assertFalse(text.contains(TEST_SESSION_ID))
        assertFalse(text.contains(TEST_QR_CONTENT))
        assertTrue(text.contains("QR_WAITING_FOR_SCAN"))
    }

    @Test
    fun qrMatrixToStringContainsOnlyDimensions() {
        val matrix = QrMatrix(21)
        assertEquals("QrMatrix(size=21)", matrix.toString())
        assertFalse(matrix.toString().contains(TEST_QR_CONTENT))
    }

    @Test
    fun activeSessionRendersThroughControlledTarget() {
        val encoder = FakeQrEncoder()
        val session = newSession(encoder = encoder)
        val target = FakeRenderTarget()
        assertEquals(QrRenderResult.RENDERED, session.renderTo(target))
        assertEquals(listOf(21), target.sizes)
        assertEquals("SecretValue(redacted)", encoder.lastRenderedSecret)
    }

    @Test
    fun terminalSessionCannotRenderAgain() {
        val cancelSession = newSession()
        cancelSession.cancel()
        assertTrue(cancelSession.isCleared())
        assertEquals(QrRenderResult.CLOSED, cancelSession.renderTo(FakeRenderTarget()))

        val expireSession = newSession()
        expireSession.expire()
        assertEquals(QrRenderResult.CLOSED, expireSession.renderTo(FakeRenderTarget()))

        val failSession = newSession()
        failSession.fail()
        assertEquals(QrRenderResult.CLOSED, failSession.renderTo(FakeRenderTarget()))

        val completeSession = newSession()
        completeSession.markScanned()
        completeSession.complete()
        assertEquals(QrRenderResult.CLOSED, completeSession.renderTo(FakeRenderTarget()))
    }

    @Test
    fun authProviderPollUsesOnlyControlledSessionIdAccess() {
        val provider = FakeAuthProvider()
        val started = provider.startQrLogin()
        assertTrue(started is AuthenticationResult.QrSessionStarted)
        val session = (started as AuthenticationResult.QrSessionStarted).session
        assertEquals(QrRenderResult.RENDERED, session.renderTo(FakeRenderTarget()))

        val firstPoll = provider.pollQrLogin(session)
        assertTrue(firstPoll is AuthenticationResult.Pending)
        assertEquals(AuthenticationState.QR_SCANNED_WAITING_CONFIRMATION, (firstPoll as AuthenticationResult.Pending).state)

        val secondPoll = provider.pollQrLogin(session)
        assertTrue(secondPoll is AuthenticationResult.Success)
        assertTrue(secondPoll.status == AuthenticationStatus.SUCCESS)
        assertTrue(session.isTerminal())
        assertEquals(QrRenderResult.CLOSED, session.renderTo(FakeRenderTarget()))

        val afterTerminal = provider.pollQrLogin(session)
        assertTrue(afterTerminal is AuthenticationResult.Failure)
        assertEquals(AuthenticationStatus.EXPIRED, afterTerminal.status)
    }

    @Test
    fun cancelReturnsSafeStatusAndStopsPolling() {
        val provider = FakeAuthProvider()
        val session = (provider.startQrLogin() as AuthenticationResult.QrSessionStarted).session
        val cancelled = provider.cancelQrLogin(session)
        assertEquals(AuthenticationStatus.CANCELLED, cancelled.status)
        val poll = provider.pollQrLogin(session)
        assertTrue(poll is AuthenticationResult.Failure)
        assertEquals(AuthenticationStatus.CANCELLED, poll.status)
    }

    @Test
    fun authResultsDoNotExposeCredentials() {
        val credential = newCredential()
        val success = AuthenticationResult.Success(credential)
        assertEquals("AuthenticationResult.Success(credential=redacted)", success.toString())
        assertFalse(success.toString().contains(TEST_QR_CONTENT))
        assertFalse(credential.toString().contains(TEST_QR_CONTENT))
        assertFalse(credential.metadata.toString().contains(TEST_QR_CONTENT))
    }

    private fun newSession(encoder: QrEncoder = FakeQrEncoder()): QrLoginSession =
        QrLoginSession(
            provider = AuthenticationProvider.TEST_PROVIDER,
            sessionId = SecretValue.fromUtf8(TEST_SESSION_ID),
            qrContent = SecretValue.fromUtf8(TEST_QR_CONTENT),
            createdAtEpochMillis = 1_000,
            expiresAtEpochMillis = 10_000,
            encoder = encoder
        )

    private fun newCredential(): AuthenticationCredential =
        AuthenticationCredential(
            CredentialMetadata(
                provider = AuthenticationProvider.TEST_PROVIDER,
                kind = CredentialKind.QR_LOGIN_CREDENTIAL,
                credentialId = CredentialId.TEST_PRIMARY,
                issuedAtEpochMillis = 1_000,
                expiry = CredentialExpiry(20_000),
                refreshCapable = false
            ),
            SecretValue.fromUtf8(TEST_QR_CONTENT)
        )

    private class FakeQrEncoder : QrEncoder {
        var lastRenderedSecret: String = ""
        override fun encode(qrContent: SecretValue): QrMatrix {
            lastRenderedSecret = qrContent.toString()
            return QrMatrix(21)
        }
    }

    private class FakeRenderTarget : QrRenderTarget {
        val sizes = mutableListOf<Int>()
        override fun render(matrix: QrMatrix) {
            sizes += matrix.size
        }
    }

    private class FakeAuthProvider : AuthProvider(AuthenticationProvider.TEST_PROVIDER) {
        override fun startQrLogin(method: AuthenticationMethod): AuthenticationResult {
            val session = QrLoginSession(
                provider = provider,
                sessionId = SecretValue.fromUtf8(TEST_SESSION_ID),
                qrContent = SecretValue.fromUtf8(TEST_QR_CONTENT),
                createdAtEpochMillis = 1_000,
                expiresAtEpochMillis = 10_000,
                encoder = FakeQrEncoder()
            )
            return AuthenticationResult.QrSessionStarted(session)
        }

        override fun pollQrLoginWithSessionId(
            sessionId: SecretValue,
            session: QrLoginSession
        ): AuthenticationResult = when (session.state) {
            AuthenticationState.QR_WAITING_FOR_SCAN -> {
                markQrScanned(session)
                AuthenticationResult.Pending(AuthenticationState.QR_SCANNED_WAITING_CONFIRMATION)
            }
            AuthenticationState.QR_SCANNED_WAITING_CONFIRMATION -> {
                val credential = AuthenticationCredential(
                    CredentialMetadata(
                        provider = provider,
                        kind = CredentialKind.QR_LOGIN_CREDENTIAL,
                        credentialId = CredentialId.TEST_PRIMARY,
                        issuedAtEpochMillis = 1_000,
                        expiry = CredentialExpiry(20_000),
                        refreshCapable = false
                    ),
                    SecretValue.fromUtf8("TEST_TOKEN_DO_NOT_LOG_8c31")
                )
                completeQrLogin(session, credential)
            }
            else -> AuthenticationResult.Pending(session.state)
        }

        override fun logout(): AuthenticationResult = AuthenticationResult.LoggedOut
    }

    private companion object {
        const val TEST_SESSION_ID = "TEST_SESSION_ID_DO_NOT_LOG_9d18"
        const val TEST_QR_CONTENT = "TEST_QR_CONTENT_DO_NOT_LOG_4a62"
    }
}
