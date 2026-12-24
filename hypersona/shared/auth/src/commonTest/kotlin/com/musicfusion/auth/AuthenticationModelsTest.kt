package com.musicfusion.auth

import com.musicfusion.core.model.SafeCode
import com.musicfusion.core.security.AuthError
import com.musicfusion.core.security.AuthUserMessage
import com.musicfusion.core.security.CredentialId
import com.musicfusion.core.security.SecretValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AuthenticationModelsTest {

    @Test
    fun credentialKindsRemainDistinct() {
        val kinds = CredentialKind.entries
        assertEquals(kinds.size, kinds.toSet().size)
        assertTrue(kinds.contains(CredentialKind.RAW_COOKIE))
        assertTrue(kinds.contains(CredentialKind.PARSED_CREDENTIAL))
        assertTrue(kinds.contains(CredentialKind.QR_LOGIN_CREDENTIAL))
        assertTrue(kinds.contains(CredentialKind.REFRESH_CREDENTIAL))
    }

    @Test
    fun expiryBoundaryIsExact() {
        val expiry = CredentialExpiry(1_000)
        assertFalse(expiry.isExpired(999))
        assertTrue(expiry.isExpired(1_000))
        assertTrue(expiry.isExpired(1_001))
        assertFalse(CredentialExpiry(null).isExpired(Long.MAX_VALUE))
    }

    @Test
    fun unknownAndRawCredentialsCannotPersistByDefault() {
        val unknown = metadata(CredentialKind.UNKNOWN, CredentialId.TEST_PRIMARY)
        val raw = metadata(CredentialKind.RAW_COOKIE, CredentialId.TEST_PRIMARY)
        val qr = metadata(CredentialKind.QR_LOGIN_CREDENTIAL, CredentialId.TEST_PRIMARY)
        val noId = metadata(CredentialKind.QR_LOGIN_CREDENTIAL, null)
        assertFalse(CredentialPersistencePolicy.canPersist(unknown))
        assertFalse(CredentialPersistencePolicy.canPersist(raw))
        assertTrue(CredentialPersistencePolicy.canPersist(qr))
        assertFalse(CredentialPersistencePolicy.canPersist(noId))
    }

    @Test
    fun credentialAndMetadataToStringAreRedacted() {
        val credential = AuthenticationCredential(
            metadata(CredentialKind.QR_LOGIN_CREDENTIAL, CredentialId.TEST_PRIMARY),
            SecretValue.fromUtf8("TEST_COOKIE_DO_NOT_LOG_7f29")
        )
        assertFalse(credential.toString().contains("TEST_COOKIE_DO_NOT_LOG_7f29"))
        assertFalse(credential.safeString().contains("TEST_COOKIE_DO_NOT_LOG_7f29"))
        assertFalse(credential.metadata.toString().contains("TEST_COOKIE_DO_NOT_LOG_7f29"))
    }

    @Test
    fun authenticationErrorDoesNotCarryThrowableMessage() {
        val throwable = IllegalStateException("TEST_TOKEN_DO_NOT_LOG_8c31")
        val error = AuthError(SafeCode.AUTH_DENIED, AuthUserMessage.GENERIC)
        assertFalse(error.safeString().contains("TEST_TOKEN_DO_NOT_LOG_8c31"))
        assertFalse(error.safeString().contains(throwable.message.orEmpty()))
        assertTrue(error.safeString().contains("AUTH_DENIED"))
    }

    @Test
    fun authenticationResultStatusesAreExplicit() {
        assertEquals(AuthenticationStatus.PENDING, AuthenticationResult.Pending(AuthenticationState.WAITING_FOR_USER).status)
        assertEquals(AuthenticationStatus.NOT_SUPPORTED, AuthenticationResult.NotSupported.status)
        assertEquals(AuthenticationStatus.LOGGED_OUT, AuthenticationResult.LoggedOut.status)
        assertEquals(
            AuthenticationStatus.EXPIRED,
            AuthenticationResult.Failure(
                AuthError(SafeCode.AUTH_QR_EXPIRED, AuthUserMessage.GENERIC),
                AuthenticationStatus.EXPIRED
            ).status
        )
    }

    private fun metadata(kind: CredentialKind, id: CredentialId?): CredentialMetadata =
        CredentialMetadata(
            provider = AuthenticationProvider.TEST_PROVIDER,
            kind = kind,
            credentialId = id,
            issuedAtEpochMillis = 1_000,
            expiry = CredentialExpiry(2_000),
            refreshCapable = false
        )
}
