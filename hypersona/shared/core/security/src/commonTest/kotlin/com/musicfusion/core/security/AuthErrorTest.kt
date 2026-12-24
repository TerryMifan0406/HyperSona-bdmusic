package com.musicfusion.core.security

import com.musicfusion.core.model.SafeCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AuthErrorTest {

    @Test
    fun m06T06_authErrorDoesNotExposeCredentialsOrThrowableMessage() {
        val throwable = IllegalStateException("TEST_TOKEN_DO_NOT_LOG_8c31")
        val error = AuthError(SafeCode.AUTH_DENIED, AuthUserMessage.LOGIN_REQUIRED)
        val rendered = error.safeString()
        assertEquals("AuthError(code=AUTH_DENIED,userMessage=LOGIN_REQUIRED)", rendered)
        assertEquals(rendered, error.toString())
        assertFalse(rendered.contains("TEST_TOKEN_DO_NOT_LOG_8c31"))
        assertFalse(rendered.contains(throwable.message.orEmpty()))
        assertFalse(rendered.contains("Cookie"))
        assertFalse(rendered.contains("sessionId"))
    }

    @Test
    fun okIsNotAValidAuthErrorCode() {
        assertFailsWith<IllegalArgumentException> {
            AuthError(SafeCode.OK)
        }
    }

    @Test
    fun userMessageIsFixedEnum() {
        assertTrue(AuthUserMessage.entries.contains(AuthUserMessage.GENERIC))
        assertTrue(AuthUserMessage.entries.contains(AuthUserMessage.STORAGE_ERROR))
    }
}
