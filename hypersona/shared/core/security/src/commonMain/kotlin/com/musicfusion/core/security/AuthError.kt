package com.musicfusion.core.security

import com.musicfusion.core.model.SafeCode

/**
 * Fixed user-facing auth messages. No free-form server text is accepted.
 */
enum class AuthUserMessage {
    GENERIC,
    LOGIN_REQUIRED,
    LOGIN_CANCELLED,
    NETWORK_ERROR,
    STORAGE_ERROR
}

/**
 * Safe auth error model: a fixed SafeCode plus a fixed user-facing message.
 * It has no Throwable, HTTP response, Cookie, Token, QR or session payload.
 */
class AuthError(
    val code: SafeCode,
    val userMessage: AuthUserMessage = AuthUserMessage.GENERIC
) {
    init {
        require(code != SafeCode.OK) { "AuthError requires a non-OK SafeCode" }
    }

    fun safeString(): String = "AuthError(code=$code,userMessage=$userMessage)"

    override fun toString(): String = safeString()
}
