package com.musicfusion.auth

import com.musicfusion.core.security.SecretValue

/**
 * Encodes QR content into a matrix. The encoder receives the SecretValue
 * wrapper, not a public raw string.
 */
interface QrEncoder {
    fun encode(qrContent: SecretValue): QrMatrix
}

/**
 * The only UI-facing QR rendering boundary. The target receives a QrMatrix,
 * never the raw QR content or the session identifier.
 */
interface QrRenderTarget {
    fun render(matrix: QrMatrix)
}

enum class QrRenderResult {
    RENDERED,
    CLOSED
}

/**
 * Sensitive QR matrix. Not a data class; toString contains only dimensions.
 * The internal matrix contents (if any future encoder supplies them) are not
 * exposed by this model.
 */
class QrMatrix internal constructor(val size: Int) {
    fun safeString(): String = "QrMatrix(size=$size)"

    override fun toString(): String = safeString()

    companion object {
        /**
         * Factory for platform encoders. Such an encoder only knows the matrix
         * dimension it produced; it must never receive the raw QR content.
         */
        fun of(size: Int): QrMatrix {
            require(size in 0..MAX_SIZE) { "invalid QR matrix size" }
            return QrMatrix(size)
        }

        private const val MAX_SIZE = 1024
    }
}

/**
 * Encoders supplied by the host platform. [Unavailable] keeps a session usable
 * before a real matrix renderer is wired: it renders a zero-size matrix instead
 * of throwing a secret-bearing exception.
 */
object QrEncoders {
    val Unavailable: QrEncoder = object : QrEncoder {
        override fun encode(qrContent: SecretValue): QrMatrix = QrMatrix(0)
    }
}

class QrSessionClosedException : IllegalStateException("QR session is closed")

/**
 * QR login session. Not a data class; no public sessionId/qrContent getter.
 */
class QrLoginSession internal constructor(
    val provider: AuthenticationProvider,
    private val sessionId: SecretValue,
    private val qrContent: SecretValue,
    val createdAtEpochMillis: Long,
    val expiresAtEpochMillis: Long,
    private val encoder: QrEncoder
) {
    private var currentState: AuthenticationState = AuthenticationState.QR_WAITING_FOR_SCAN
    private var cleared = false

    val state: AuthenticationState
        get() = currentState

    fun isCleared(): Boolean = cleared

    fun isExpired(nowEpochMillis: Long): Boolean = nowEpochMillis >= expiresAtEpochMillis

    /**
     * Controlled render path. Only an active session may render.
     */
    fun renderTo(target: QrRenderTarget): QrRenderResult {
        if (isTerminal() || cleared) return QrRenderResult.CLOSED
        val matrix = encoder.encode(qrContent)
        target.render(matrix)
        return QrRenderResult.RENDERED
    }

    /**
     * Internal polling accessor. The only production call site is
     * AuthProvider.pollQrLogin.
     */
    internal fun sessionIdForPolling(): SecretValue {
        if (isTerminal() || cleared) throw QrSessionClosedException()
        return sessionId
    }

    internal fun markScanned(): Boolean {
        if (currentState != AuthenticationState.QR_WAITING_FOR_SCAN || cleared) return false
        currentState = AuthenticationState.QR_SCANNED_WAITING_CONFIRMATION
        return true
    }

    internal fun complete() {
        if (currentState != AuthenticationState.QR_SCANNED_WAITING_CONFIRMATION) {
            throw IllegalStateException("QR session is not ready to complete")
        }
        terminate(AuthenticationState.AUTHENTICATED)
    }

    internal fun expire() {
        if (!isTerminal()) terminate(AuthenticationState.EXPIRED)
    }

    internal fun cancel() {
        if (!isTerminal()) terminate(AuthenticationState.CANCELLED)
    }

    internal fun fail() {
        if (!isTerminal()) terminate(AuthenticationState.FAILED)
    }

    fun isTerminal(): Boolean = when (currentState) {
        AuthenticationState.AUTHENTICATED,
        AuthenticationState.FAILED,
        AuthenticationState.EXPIRED,
        AuthenticationState.CANCELLED,
        AuthenticationState.LOGGED_OUT -> true
        else -> false
    }

    fun safeString(): String = "QrLoginSession(provider=$provider,state=$currentState)"

    override fun toString(): String = safeString()

    private fun terminate(next: AuthenticationState) {
        currentState = next
        cleared = true
        sessionId.clear()
        qrContent.clear()
    }
}
