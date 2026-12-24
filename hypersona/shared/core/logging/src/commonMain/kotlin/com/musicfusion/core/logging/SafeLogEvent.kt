package com.musicfusion.core.logging

import com.musicfusion.core.model.SafeCode

enum class SafeLogOperation {
    APP_START,
    AUTH_QR_CREATE,
    AUTH_QR_POLL,
    AUTH_LOGIN,
    AUTH_LOGOUT,
    STORAGE_READ,
    STORAGE_WRITE,
    PLAYBACK_START,
    PLAYBACK_STOP,
    UNKNOWN
}

enum class SafeLogOutcome {
    SUCCESS,
    FAILURE,
    CANCELLED,
    UNKNOWN
}

enum class SafePlatform {
    ANDROID,
    WINDOWS,
    UNKNOWN
}

enum class SafeLogDetail {
    NONE,
    TIMEOUT,
    UNAVAILABLE,
    CORRUPTED,
    DENIED,
    EXPIRED,
    INVALID_INPUT,
    INTERNAL
}

/**
 * Constrained log event. Every field is an enum, a bounded number, or a
 * whitelisted SafeCode. There is no free-form string field.
 */
class SafeLogEvent(
    val code: SafeCode,
    val operation: SafeLogOperation = SafeLogOperation.UNKNOWN,
    val outcome: SafeLogOutcome = SafeLogOutcome.UNKNOWN,
    val platform: SafePlatform = SafePlatform.UNKNOWN,
    val httpStatus: Int? = null,
    val durationMs: Long? = null,
    val detail: SafeLogDetail = SafeLogDetail.NONE
) {
    init {
        require(httpStatus == null || httpStatus in 100..599) {
            "httpStatus must be in 100..599"
        }
        require(durationMs == null || durationMs >= 0) {
            "durationMs must be >= 0"
        }
    }

    fun safeString(): String =
        "code=$code operation=$operation outcome=$outcome platform=$platform " +
            "httpStatus=${httpStatus ?: "none"} durationMs=${durationMs ?: "none"} detail=$detail"

    override fun toString(): String = safeString()
}

interface SafeLogger {
    fun log(event: SafeLogEvent)
}

object NoopSafeLogger : SafeLogger {
    override fun log(event: SafeLogEvent) {
        // Intentionally empty: composition roots inject a real adapter.
    }
}

/**
 * Test-injectable collector. It stores safe events only and can render the
 * exact text a production adapter would emit.
 */
class InMemorySafeLogger : SafeLogger {
    private val recorded = mutableListOf<SafeLogEvent>()

    override fun log(event: SafeLogEvent) {
        recorded += event
    }

    fun events(): List<SafeLogEvent> = recorded.toList()

    fun rendered(): String = recorded.joinToString(separator = "\n") { it.safeString() }

    fun clear() {
        recorded.clear()
    }
}
