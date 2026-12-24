package com.musicfusion.auth

import com.musicfusion.core.model.SafeCode
import com.musicfusion.core.security.CredentialId
import com.musicfusion.core.security.CredentialStore
import com.musicfusion.core.security.CredentialStoreResult
import com.musicfusion.core.security.CredentialStoreStatus
import com.musicfusion.core.security.SecretValue

/**
 * Authentication-to-CredentialStore boundary. It never writes files directly
 * and never accepts a free-form path or alias.
 */
class AuthCredentialRepository(
    private val store: CredentialStore
) {
    fun save(credential: AuthenticationCredential): CredentialStoreResult<Unit> {
        val metadata = credential.metadata
        val id = metadata.credentialId
        if (!CredentialPersistencePolicy.canPersist(metadata) || id == null) {
            return CredentialStoreResult.Failure(
                SafeCode.STORAGE_ACCESS_DENIED,
                CredentialStoreStatus.UNAVAILABLE
            )
        }
        return store.save(id, credential.secret)
    }

    fun load(id: CredentialId): CredentialStoreResult<SecretValue> = store.load(id)

    fun delete(id: CredentialId): CredentialStoreResult<Unit> = store.delete(id)
}
