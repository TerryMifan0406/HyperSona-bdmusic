package com.musicfusion.core.security

import com.musicfusion.core.model.SafeCode

/**
 * Narrow bridge for an authorized request path to use a stored secret without
 * exposing it as a property. The revealed copy is zeroized after the callback;
 * this is best-effort buffer clearing, not a claim of physical memory erasure.
 */
class AuthorizedCredentialAccess(
    private val store: CredentialStore
) {
    init {
        SecretRevealPolicy.allow(RevealPurpose.AUTH_PROVIDER_REQUEST)
    }

    fun <T> withBytes(id: CredentialId, block: (ByteArray) -> T): CredentialStoreResult<T> =
        when (val loaded = store.load(id)) {
            is CredentialStoreResult.Success -> {
                val bytes = try {
                    loaded.value.reveal(RevealPurpose.AUTH_PROVIDER_REQUEST)
                } catch (_: Exception) {
                    return CredentialStoreResult.Failure(
                        SafeCode.STORAGE_ACCESS_DENIED,
                        CredentialStoreStatus.UNAVAILABLE
                    )
                }
                try {
                    CredentialStoreResult.Success(block(bytes))
                } finally {
                    bytes.fill(0)
                }
            }
            is CredentialStoreResult.Failure -> loaded
        }
}
