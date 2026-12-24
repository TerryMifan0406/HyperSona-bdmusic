package com.musicfusion.auth

import com.musicfusion.core.model.SafeCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AuthenticationStateMachineTest {

    @Test
    fun validQrFlowReachesAuthenticated() {
        val machine = AuthenticationStateMachine()
        assertEquals(AuthenticationState.WAITING_FOR_USER, success(machine, AuthenticationEvent.START))
        assertEquals(AuthenticationState.QR_WAITING_FOR_SCAN, success(machine, AuthenticationEvent.QR_CREATED))
        assertEquals(AuthenticationState.QR_SCANNED_WAITING_CONFIRMATION, success(machine, AuthenticationEvent.QR_SCANNED))
        assertEquals(AuthenticationState.AUTHENTICATED, success(machine, AuthenticationEvent.QR_CONFIRMED))
    }

    @Test
    fun cancelAndExpireAreTerminal() {
        val cancelMachine = AuthenticationStateMachine()
        success(cancelMachine, AuthenticationEvent.START)
        assertEquals(AuthenticationState.CANCELLED, success(cancelMachine, AuthenticationEvent.CANCEL))
        assertTrue(cancelMachine.transition(AuthenticationEvent.QR_CREATED) is AuthenticationTransitionResult.Failure)

        val expireMachine = AuthenticationStateMachine()
        success(expireMachine, AuthenticationEvent.START)
        success(expireMachine, AuthenticationEvent.QR_CREATED)
        assertEquals(AuthenticationState.EXPIRED, success(expireMachine, AuthenticationEvent.EXPIRE))
        assertTrue(expireMachine.transition(AuthenticationEvent.QR_SCANNED) is AuthenticationTransitionResult.Failure)
    }

    @Test
    fun failureDoesNotBecomeSuccess() {
        val machine = AuthenticationStateMachine()
        success(machine, AuthenticationEvent.START)
        success(machine, AuthenticationEvent.QR_CREATED)
        success(machine, AuthenticationEvent.QR_SCANNED)
        assertEquals(AuthenticationState.FAILED, success(machine, AuthenticationEvent.FAIL))
        val repeated = machine.transition(AuthenticationEvent.QR_CONFIRMED)
        assertTrue(repeated is AuthenticationTransitionResult.Failure)
    }

    @Test
    fun repeatedConfirmationIsRejected() {
        val machine = AuthenticationStateMachine()
        success(machine, AuthenticationEvent.START)
        success(machine, AuthenticationEvent.QR_CREATED)
        success(machine, AuthenticationEvent.QR_SCANNED)
        success(machine, AuthenticationEvent.QR_CONFIRMED)
        val repeated = machine.transition(AuthenticationEvent.QR_CONFIRMED)
        assertTrue(repeated is AuthenticationTransitionResult.Failure)
        assertEquals(AuthenticationState.AUTHENTICATED, machine.state)
    }

    @Test
    fun refreshUnsupportedIsSafeFailure() {
        val machine = AuthenticationStateMachine(supportsRefresh = false)
        success(machine, AuthenticationEvent.START)
        success(machine, AuthenticationEvent.QR_CREATED)
        success(machine, AuthenticationEvent.QR_SCANNED)
        success(machine, AuthenticationEvent.QR_CONFIRMED)
        val result = machine.transition(AuthenticationEvent.REFRESH)
        assertTrue(result is AuthenticationTransitionResult.Failure)
        assertEquals(SafeCode.AUTH_REFRESH_NOT_SUPPORTED, (result as AuthenticationTransitionResult.Failure).error.code)
        assertEquals(AuthenticationState.AUTHENTICATED, machine.state)
    }

    @Test
    fun refreshSupportedAndLogoutAreExplicit() {
        val machine = AuthenticationStateMachine(supportsRefresh = true)
        success(machine, AuthenticationEvent.START)
        success(machine, AuthenticationEvent.QR_CREATED)
        success(machine, AuthenticationEvent.QR_SCANNED)
        success(machine, AuthenticationEvent.QR_CONFIRMED)
        assertEquals(AuthenticationState.REFRESHING, success(machine, AuthenticationEvent.REFRESH))
        assertEquals(AuthenticationState.AUTHENTICATED, success(machine, AuthenticationEvent.REFRESH_CONFIRMED))
        assertEquals(AuthenticationState.LOGGED_OUT, success(machine, AuthenticationEvent.LOGOUT))
        assertEquals(AuthenticationState.LOGGED_OUT, success(machine, AuthenticationEvent.LOGOUT))
    }

    @Test
    fun invalidTransitionsAreRejected() {
        val machine = AuthenticationStateMachine()
        assertTrue(machine.transition(AuthenticationEvent.QR_CREATED) is AuthenticationTransitionResult.Failure)
        assertTrue(machine.transition(AuthenticationEvent.LOGOUT) is AuthenticationTransitionResult.Failure)
        success(machine, AuthenticationEvent.START)
        assertTrue(machine.transition(AuthenticationEvent.QR_CONFIRMED) is AuthenticationTransitionResult.Failure)
        assertTrue(machine.transition(AuthenticationEvent.REFRESH) is AuthenticationTransitionResult.Failure)
    }

    private fun success(machine: AuthenticationStateMachine, event: AuthenticationEvent): AuthenticationState {
        val result = machine.transition(event)
        assertTrue(result is AuthenticationTransitionResult.Success, "event=$event result=$result")
        return (result as AuthenticationTransitionResult.Success).state
    }
}
