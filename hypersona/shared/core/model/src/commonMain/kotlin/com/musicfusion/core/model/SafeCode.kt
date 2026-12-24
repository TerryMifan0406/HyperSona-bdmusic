package com.musicfusion.core.model

/**
 * Fixed, closed set of codes permitted in security logs and error models.
 *
 * Raw server text, user input and arbitrary strings must never become a SafeCode.
 */
enum class SafeCode {
    OK,
    UNKNOWN,
    INPUT_INVALID,
    NETWORK_UNAVAILABLE,
    NETWORK_TIMEOUT,
    AUTH_REQUIRED,
    AUTH_DENIED,
    AUTH_CANCELLED,
    AUTH_EXPIRED,
    AUTH_QR_EXPIRED,
    AUTH_REFRESH_NOT_SUPPORTED,
    STORAGE_UNAVAILABLE,
    STORAGE_CORRUPTED,
    STORAGE_ACCESS_DENIED,
    STORAGE_NOT_FOUND,
    STORAGE_IO_ERROR,
    PLAYBACK_UNAVAILABLE,
    PLAYBACK_FAILED,
    INTERNAL_ERROR;

    companion object {
        /**
         * Maps an external name to the fixed enum. Unknown or arbitrary text
         * collapses to UNKNOWN instead of becoming a log/error value.
         */
        fun fromWireOrUnknown(value: String?): SafeCode =
            entries.firstOrNull { it.name == value } ?: UNKNOWN
    }
}
