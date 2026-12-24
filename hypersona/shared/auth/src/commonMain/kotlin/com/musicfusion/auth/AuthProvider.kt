package com.musicfusion.auth

import com.musicfusion.core.model.SafeCode
import com.musicfusion.core.security.AuthError
import com.musicfusion.core.security.AuthUserMessage
import com.musicfusion.core.security.SecretValue

/**
 * Platform-independent authentication boundary. No network implementation is
 * provided in M0.7; tests use a fake provider.
 */
abstract class AuthProvider(val provider: AuthenticationProvider) {

    abstract fun startQrLogin(
        method: AuthenticationMethod = AuthenticationMethod.QR_CODE
    ): AuthenticationResult

    /**
     * The only production call site allowed to read a session ID for polling.
     */
    final fun pollQrLogin(session: QrLoginSession): AuthenticationResult {
        if (session.isTerminal()) {
            return when (session.state) {
                AuthenticationState.CANCELLED -> AuthenticationResult.Failure(
                    AuthError(SafeCode.AUTH_CANCELLED, AuthUserMessage.LOGIN_CANCELLED),
                    AuthenticationStatus.CANCELLED
                )
                AuthenticationState.FAILED -> AuthenticationResult.Failure(
                    AuthError(SafeCode.AUTH_DENIED, AuthUserMessage.GENERIC),
                    AuthenticationStatus.FAILURE
                )
                else -> AuthenticationResult.Failure(
                    AuthError(SafeCode.AUTH_QR_EXPIRED, AuthUserMessage.GENERIC),
                    AuthenticationStatus.EXPIRED
                )
            }
        }
        val sessionId: SecretValue = try {
            session.sessionIdForPolling()
        } catch (_: QrSessionClosedException) {
            return AuthenticationResult.Failure(
                AuthError(SafeCode.AUTH_QR_EXPIRED, AuthUserMessage.GENERIC),
                AuthenticationStatus.EXPIRED
            )
        }
        return pollQrLoginWithSessionId(sessionId, session)
    }

    protected abstract fun pollQrLoginWithSessionId(
        sessionId: SecretValue,
        session: QrLoginSession
    ): AuthenticationResult

    open fun supportsRefresh(): Boolean = false

    open fun refreshCredential(
        credential: AuthenticationCredential
    ): AuthenticationResult = AuthenticationResult.NotSupported

    open fun cancelQrLogin(session: QrLoginSession): AuthenticationResult {
        session.cancel()
        return AuthenticationResult.Failure(
            AuthError(SafeCode.AUTH_CANCELLED, AuthUserMessage.LOGIN_CANCELLED),
            AuthenticationStatus.CANCELLED
        )
    }

    abstract fun logout(): AuthenticationResult

    protected fun markQrScanned(session: QrLoginSession): Boolean =
        session.markScanned()

    /**
     * Creates a QR session for a concrete provider.
     *
     * The provider owns the raw session material; callers only ever receive the
     * wrapped session, which can render through [QrEncoder] and nothing else.
     * Additive to M15-B: the constructor of [QrLoginSession] stays internal, so
     * a provider in another module still cannot build a session by hand.
     */
    protected fun openQrSession(
        sessionId: SecretValue,
        qrContent: SecretValue,
        createdAtEpochMillis: Long,
        expiresAtEpochMillis: Long,
        encoder: QrEncoder
    ): QrLoginSession = QrLoginSession(
        provider = provider,
        sessionId = sessionId,
        qrContent = qrContent,
        createdAtEpochMillis = createdAtEpochMillis,
        expiresAtEpochMillis = expiresAtEpochMillis,
        encoder = encoder
    )

    /** Marks a live QR session as expired. No-op for a terminal session. */
    protected fun expireQrSession(session: QrLoginSession) {
        session.expire()
    }

    /** Marks a live QR session as failed. No-op for a terminal session. */
    protected fun failQrSession(session: QrLoginSession) {
        session.fail()
    }

    protected fun completeQrLogin(
        session: QrLoginSession,
        credential: AuthenticationCredential
    ): AuthenticationResult {
        session.complete()
        return AuthenticationResult.Success(credential)
    }
}
