package com.musicfusion.platform.kugou

import com.musicfusion.core.model.SafeCode
import com.musicfusion.core.security.AuthorizedCredentialAccess
import com.musicfusion.core.security.CredentialId
import com.musicfusion.core.security.CredentialStore
import com.musicfusion.core.security.CredentialStoreResult
import com.musicfusion.core.security.CredentialStoreStatus
import com.musicfusion.core.security.SecretValue

internal sealed interface KugouCredentialImportResult {
    class Stored(
        val descriptor: KugouCookieDescriptor,
        val storageStatus: CredentialStoreStatus
    ) : KugouCredentialImportResult

    class WebUnsupported(
        val descriptor: KugouCookieDescriptor,
        val storageStatus: CredentialStoreStatus
    ) : KugouCredentialImportResult

    class Unknown(
        val descriptor: KugouCookieDescriptor,
        val storageStatus: CredentialStoreStatus
    ) : KugouCredentialImportResult

    class Invalid(
        val descriptor: KugouCookieDescriptor?,
        val storageStatus: CredentialStoreStatus,
        val detail: String
    ) : KugouCredentialImportResult

    class StorageFailure(
        val descriptor: KugouCookieDescriptor?,
        val failure: CredentialStoreResult.Failure
    ) : KugouCredentialImportResult

    class StorageUnconfirmed(
        val descriptor: KugouCookieDescriptor,
        val storageStatus: CredentialStoreStatus
    ) : KugouCredentialImportResult
}

internal sealed interface KugouCredentialLoadResult {
    /**
     * Only a complete API_TOKEN can produce this result. The raw header is
     * intentionally not part of toString/safeString.
     */
    class ApiToken(
        val cookieHeader: String,
        val descriptor: KugouCookieDescriptor
    ) : KugouCredentialLoadResult {
        override fun toString(): String = "KugouCredentialLoadResult.ApiToken(descriptor=$descriptor)"
    }

    class WebUnsupported(
        val descriptor: KugouCookieDescriptor,
        val storageStatus: CredentialStoreStatus
    ) : KugouCredentialLoadResult

    class Unknown(
        val descriptor: KugouCookieDescriptor,
        val storageStatus: CredentialStoreStatus
    ) : KugouCredentialLoadResult

    class Corrupted(
        val descriptor: KugouCookieDescriptor?,
        val storageStatus: CredentialStoreStatus,
        val detail: String
    ) : KugouCredentialLoadResult

    class Missing(val storageStatus: CredentialStoreStatus) : KugouCredentialLoadResult

    class StorageUnavailable(val storageStatus: CredentialStoreStatus) : KugouCredentialLoadResult

    class StorageFailure(val failure: CredentialStoreResult.Failure) : KugouCredentialLoadResult
}

internal sealed interface KugouCredentialClearResult {
    class Cleared(val storageStatus: CredentialStoreStatus) : KugouCredentialClearResult

    class Failure(val failure: CredentialStoreResult.Failure) : KugouCredentialClearResult
}

/**
 * Owns the credential lifecycle only: parse, classify, store, load and clear.
 * Verification is intentionally not part of this class.
 *
 * A web cookie or an unknown credential can never be returned as an API token,
 * which is what keeps the verifier from ever seeing unsupported material.
 */
internal class KugouCredentialManager(
    private val store: CredentialStore,
    private val cookieParser: KugouCookieParser = KugouCookieParser(),
    private val credentialId: CredentialId = CredentialId.KUGOU_COOKIE
) {
    private val access = AuthorizedCredentialAccess(store)

    fun storageStatus(): CredentialStoreStatus = store.getStorageStatus()

    fun importCookie(rawCookie: String): KugouCredentialImportResult {
        val trimmed = rawCookie.trim()
        val storage = store.getStorageStatus()
        if (trimmed.isEmpty()) {
            return KugouCredentialImportResult.Invalid(
                descriptor = null,
                storageStatus = storage,
                detail = "Cookie 为空"
            )
        }
        val parsed = cookieParser.parseRaw(SecretValue.fromUtf8(trimmed))
        if (parsed is KugouCookieParseResult.Failure) {
            return KugouCredentialImportResult.Invalid(
                descriptor = null,
                storageStatus = storage,
                detail = "Cookie 格式无效"
            )
        }
        val success = parsed as KugouCookieParseResult.Success
        val descriptor = success.descriptor
        when (descriptor.kind) {
            KugouCredentialKind.WEB_COOKIE -> return KugouCredentialImportResult.WebUnsupported(
                descriptor = descriptor,
                storageStatus = storage
            )
            KugouCredentialKind.UNKNOWN -> return KugouCredentialImportResult.Unknown(
                descriptor = descriptor,
                storageStatus = storage
            )
            KugouCredentialKind.API_TOKEN -> Unit
        }
        if (!descriptor.hasToken || !descriptor.hasUserId) {
            val missing = buildList {
                if (!descriptor.hasToken) add("token")
                if (!descriptor.hasUserId) add("userid")
            }
            return KugouCredentialImportResult.Invalid(
                descriptor = descriptor,
                storageStatus = storage,
                detail = "缺少必要字段：${missing.joinToString("、")}"
            )
        }

        val stored = store.save(credentialId, SecretValue.fromUtf8(trimmed))
        if (stored is CredentialStoreResult.Failure) {
            return KugouCredentialImportResult.StorageFailure(descriptor, stored)
        }
        if (!store.contains(credentialId)) {
            return KugouCredentialImportResult.StorageUnconfirmed(
                descriptor = descriptor,
                storageStatus = store.getStorageStatus()
            )
        }
        return KugouCredentialImportResult.Stored(
            descriptor = descriptor,
            storageStatus = store.getStorageStatus()
        )
    }

    fun load(): KugouCredentialLoadResult {
        val storage = store.getStorageStatus()
        if (storage != CredentialStoreStatus.READY) {
            return KugouCredentialLoadResult.StorageUnavailable(storage)
        }
        val loaded = access.withBytes(credentialId) { bytes ->
            parseStored(bytes.decodeToString(), storage)
        }
        return when (loaded) {
            is CredentialStoreResult.Success -> loaded.value
            is CredentialStoreResult.Failure -> when (loaded.code) {
                SafeCode.STORAGE_NOT_FOUND -> KugouCredentialLoadResult.Missing(storage)
                else -> KugouCredentialLoadResult.StorageFailure(loaded)
            }
        }
    }

    fun clear(): KugouCredentialClearResult {
        val deleted = store.delete(credentialId)
        if (deleted is CredentialStoreResult.Failure) {
            return KugouCredentialClearResult.Failure(deleted)
        }
        return KugouCredentialClearResult.Cleared(store.getStorageStatus())
    }

    private fun parseStored(
        cookie: String,
        storage: CredentialStoreStatus
    ): KugouCredentialLoadResult {
        val parsed = cookieParser.parseRaw(SecretValue.fromUtf8(cookie))
        if (parsed is KugouCookieParseResult.Failure) {
            return KugouCredentialLoadResult.Corrupted(
                descriptor = null,
                storageStatus = storage,
                detail = "已保存凭证格式损坏"
            )
        }
        val descriptor = (parsed as KugouCookieParseResult.Success).descriptor
        return when (descriptor.kind) {
            KugouCredentialKind.WEB_COOKIE -> KugouCredentialLoadResult.WebUnsupported(
                descriptor = descriptor,
                storageStatus = storage
            )
            KugouCredentialKind.UNKNOWN -> KugouCredentialLoadResult.Corrupted(
                descriptor = descriptor,
                storageStatus = storage,
                detail = "已保存凭证格式无法识别"
            )
            KugouCredentialKind.API_TOKEN -> {
                if (descriptor.hasToken && descriptor.hasUserId) {
                    KugouCredentialLoadResult.ApiToken(cookie, descriptor)
                } else {
                    KugouCredentialLoadResult.Corrupted(
                        descriptor = descriptor,
                        storageStatus = storage,
                        detail = "已保存凭证缺少必要字段"
                    )
                }
            }
        }
    }
}
