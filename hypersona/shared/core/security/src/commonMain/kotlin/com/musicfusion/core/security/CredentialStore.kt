package com.musicfusion.core.security

import com.musicfusion.core.model.SafeCode

/**
 * Fixed credential identifiers. A caller cannot supply an arbitrary alias or
 * file path. New product credentials require an explicit enum addition.
 */
enum class CredentialId(internal val storageName: String) {
    TEST_PRIMARY("test_primary"),
    TEST_SECONDARY("test_secondary"),
    TEST_RESTART("test_restart"),
    TEST_CORRUPT("test_corrupt"),
    KUGOU_COOKIE("kugou_cookie"),
    NETEASE_COOKIE("netease_cookie"),
    QQ_MUSIC_COOKIE("qq_music_cookie"),
    KUGOU_WATCH_COOKIE("kugou_watch_cookie")
}

enum class CredentialStoreStatus {
    READY,
    KEY_MISSING,
    KEY_UNAVAILABLE,
    UNAVAILABLE,
    CORRUPTED,
    IO_ERROR,
    UNKNOWN
}

sealed interface CredentialStoreResult<out T> {
    class Success<T>(val value: T) : CredentialStoreResult<T>

    class Failure(
        val code: SafeCode,
        val status: CredentialStoreStatus
    ) : CredentialStoreResult<Nothing> {
        fun safeString(): String = "CredentialStoreFailure(code=$code,status=$status)"

        override fun toString(): String = safeString()
    }
}

/**
 * Non-data credential model. It contains no generated componentN/copy surface
 * and its toString never exposes the SecretValue contents.
 */
class CredentialRecord(
    val id: CredentialId,
    val secret: SecretValue
) {
    fun safeString(): String = "CredentialRecord(id=$id,secret=redacted)"

    override fun toString(): String = safeString()
}

/**
 * Shared credential storage contract. Implementations live in platform source
 * sets; common code never imports Android Keystore, DPAPI or JNA.
 */
interface CredentialStore {
    fun save(id: CredentialId, value: SecretValue): CredentialStoreResult<Unit>

    fun load(id: CredentialId): CredentialStoreResult<SecretValue>

    fun delete(id: CredentialId): CredentialStoreResult<Unit>

    fun contains(id: CredentialId): Boolean

    fun getStorageStatus(): CredentialStoreStatus
}
