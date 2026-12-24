package com.musicfusion.auth

import com.musicfusion.core.model.SafeCode
import com.musicfusion.core.security.AuthError
import com.musicfusion.core.security.AuthUserMessage

enum class AuthenticationEvent {
    START,
    QR_CREATED,
    QR_SCANNED,
    QR_CONFIRMED,
    CANCEL,
    EXPIRE,
    FAIL,
    REFRESH,
    REFRESH_CONFIRMED,
    LOGOUT
}

sealed interface AuthenticationTransitionResult {
    class Success(val state: AuthenticationState) : AuthenticationTransitionResult
    class Failure(val error: AuthError) : AuthenticationTransitionResult {
        fun safeString(): String = "AuthenticationTransitionFailure(error=${error.safeString()})"
        override fun toString(): String = safeString()
    }
}

/**
 * Platform-independent authentication state machine.
 *
 * Authentication success is only reachable through QR_SCANNED + QR_CONFIRMED.
 * The state machine does not create a credential or AuthenticationResult.Success.
 */
class AuthenticationStateMachine(
    private val supportsRefresh: Boolean = false,
    initialState: AuthenticationState = AuthenticationState.UNAUTHENTICATED
) {
    private var currentState: AuthenticationState = initialState

    val state: AuthenticationState
        get() = currentState

    fun transition(event: AuthenticationEvent): AuthenticationTransitionResult {
        if (currentState == AuthenticationState.AUTHENTICATED &&
            event == AuthenticationEvent.REFRESH &&
            !supportsRefresh
        ) {
            return AuthenticationTransitionResult.Failure(
                AuthError(SafeCode.AUTH_REFRESH_NOT_SUPPORTED, AuthUserMessage.GENERIC)
            )
        }
        val next = when {
            event == AuthenticationEvent.START &&
                currentState in setOf(
                    AuthenticationState.UNAUTHENTICATED,
                    AuthenticationState.LOGGED_OUT,
                    AuthenticationState.FAILED,
                    AuthenticationState.EXPIRED,
                    AuthenticationState.CANCELLED
                ) -> AuthenticationState.WAITING_FOR_USER

            currentState == AuthenticationState.WAITING_FOR_USER &&
                event == AuthenticationEvent.QR_CREATED -> AuthenticationState.QR_WAITING_FOR_SCAN

            currentState == AuthenticationState.QR_WAITING_FOR_SCAN &&
                event == AuthenticationEvent.QR_SCANNED -> AuthenticationState.QR_SCANNED_WAITING_CONFIRMATION

            currentState == AuthenticationState.QR_SCANNED_WAITING_CONFIRMATION &&
                event == AuthenticationEvent.QR_CONFIRMED -> AuthenticationState.AUTHENTICATED

            currentState in setOf(
                AuthenticationState.WAITING_FOR_USER,
                AuthenticationState.QR_WAITING_FOR_SCAN,
                AuthenticationState.QR_SCANNED_WAITING_CONFIRMATION
            ) && event == AuthenticationEvent.CANCEL -> AuthenticationState.CANCELLED

            currentState in setOf(
                AuthenticationState.QR_WAITING_FOR_SCAN,
                AuthenticationState.QR_SCANNED_WAITING_CONFIRMATION
            ) && event == AuthenticationEvent.EXPIRE -> AuthenticationState.EXPIRED

            !isTerminal(currentState) && event == AuthenticationEvent.FAIL -> AuthenticationState.FAILED

            currentState == AuthenticationState.AUTHENTICATED &&
                event == AuthenticationEvent.REFRESH && supportsRefresh -> AuthenticationState.REFRESHING

            currentState == AuthenticationState.REFRESHING &&
                event == AuthenticationEvent.REFRESH_CONFIRMED -> AuthenticationState.AUTHENTICATED

            currentState in setOf(AuthenticationState.AUTHENTICATED, AuthenticationState.REFRESHING) &&
                event == AuthenticationEvent.LOGOUT -> AuthenticationState.LOGGED_OUT

            currentState == AuthenticationState.LOGGED_OUT &&
                event == AuthenticationEvent.LOGOUT -> AuthenticationState.LOGGED_OUT

            else -> null
        }

        if (next == null) {
            return AuthenticationTransitionResult.Failure(
                AuthError(SafeCode.INPUT_INVALID, AuthUserMessage.GENERIC)
            )
        }
        currentState = next
        return AuthenticationTransitionResult.Success(next)
    }

    private fun isTerminal(state: AuthenticationState): Boolean = when (state) {
        AuthenticationState.AUTHENTICATED,
        AuthenticationState.FAILED,
        AuthenticationState.EXPIRED,
        AuthenticationState.CANCELLED,
        AuthenticationState.LOGGED_OUT -> true
        else -> false
    }
}
