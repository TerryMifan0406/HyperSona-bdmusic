package com.musicfusion.auth

import com.musicfusion.core.model.SafeCode
import com.musicfusion.core.security.AuthError
import com.musicfusion.core.security.CredentialId
import com.musicfusion.core.security.SecretValue

enum class AuthenticationProvider {
    TEST_PROVIDER,
    NETEASE_CLOUD,
    QQ_MUSIC,
    KUGOU,
    UNKNOWN
}

enum class AuthenticationMethod {
    QR_CODE,
    COOKIE_IMPORT,
    CREDENTIAL_RESTORE,
    UNKNOWN
}

enum class AuthenticationState {
    UNAUTHENTICATED,
    WAITING_FOR_USER,
    QR_WAITING_FOR_SCAN,
    QR_SCANNED_WAITING_CONFIRMATION,
    AUTHENTICATED,
    REFRESHING,
    FAILED,
    EXPIRED,
    CANCELLED,
    LOGGED_OUT
}

enum class AuthenticationStatus {
    PENDING,
    SUCCESS,
    FAILURE,
    CANCELLED,
    EXPIRED,
    NOT_SUPPORTED,
    LOGGED_OUT
}

enum class CredentialKind {
    /** Original Cookie material; never persisted by default. */
    RAW_COOKIE,
    /** Structured fields parsed from a provider response. */
    PARSED_CREDENTIAL,
    /** Credential obtained by the QR login flow. */
    QR_LOGIN_CREDENTIAL,
    /** Credential used only to refresh an existing session. */
    REFRESH_CREDENTIAL,
    UNKNOWN
}

class CredentialExpiry(val expiresAtEpochMillis: Long?) {
    fun isExpired(nowEpochMillis: Long): Boolean =
        expiresAtEpochMillis != null && nowEpochMillis >= expiresAtEpochMillis

    fun safeString(): String = "CredentialExpiry(expiresAt=${expiresAtEpochMillis ?: "none"})"

    override fun toString(): String = safeString()
}

/**
 * Metadata never contains credential material. It may be attached to a
 * CredentialStore record without exposing the SecretValue.
 */
class CredentialMetadata(
    val provider: AuthenticationProvider,
    val kind: CredentialKind,
    val credentialId: CredentialId?,
    val issuedAtEpochMillis: Long,
    val expiry: CredentialExpiry,
    val refreshCapable: Boolean
) {
    fun safeString(): String =
        "CredentialMetadata(provider=$provider,kind=$kind,credentialId=${credentialId ?: "none"}," +
            "issuedAt=$issuedAtEpochMillis,refreshCapable=$refreshCapable)"

    override fun toString(): String = safeString()
}

/**
 * Authentication credential model. Not a data class; the secret is never in
 * toString/safeString and there is no public raw-value getter.
 */
class AuthenticationCredential(
    val metadata: CredentialMetadata,
    val secret: SecretValue
) {
    fun safeString(): String = "AuthenticationCredential(metadata=${metadata.safeString()},secret=redacted)"

    override fun toString(): String = safeString()
}

object CredentialPersistencePolicy {
    /**
     * Only explicit, structured credentials with a fixed CredentialId may be
     * persisted. Unknown/raw material is denied by default.
     */
    fun canPersist(metadata: CredentialMetadata): Boolean {
        if (metadata.credentialId == null) return false
        return when (metadata.kind) {
            CredentialKind.PARSED_CREDENTIAL,
            CredentialKind.QR_LOGIN_CREDENTIAL,
            CredentialKind.REFRESH_CREDENTIAL -> true
            CredentialKind.RAW_COOKIE,
            CredentialKind.UNKNOWN -> false
        }
    }
}

sealed interface AuthenticationResult {
    val status: AuthenticationStatus

    class Success(val credential: AuthenticationCredential) : AuthenticationResult {
        override val status: AuthenticationStatus = AuthenticationStatus.SUCCESS
        override fun toString(): String = "AuthenticationResult.Success(credential=redacted)"
    }

    class QrSessionStarted(val session: QrLoginSession) : AuthenticationResult {
        override val status: AuthenticationStatus = AuthenticationStatus.PENDING
        override fun toString(): String = "AuthenticationResult.QrSessionStarted(session=redacted)"
    }

    class Pending(val state: AuthenticationState) : AuthenticationResult {
        override val status: AuthenticationStatus = AuthenticationStatus.PENDING
        override fun toString(): String = "AuthenticationResult.Pending(state=$state)"
    }

    class Failure(
        val error: AuthError,
        override val status: AuthenticationStatus = AuthenticationStatus.FAILURE
    ) : AuthenticationResult {
        fun safeString(): String = "AuthenticationResult.Failure(error=${error.safeString()},status=$status)"
        override fun toString(): String = safeString()
    }

    object NotSupported : AuthenticationResult {
        override val status: AuthenticationStatus = AuthenticationStatus.NOT_SUPPORTED
        override fun toString(): String = "AuthenticationResult.NotSupported"
    }

    object LoggedOut : AuthenticationResult {
        override val status: AuthenticationStatus = AuthenticationStatus.LOGGED_OUT
        override fun toString(): String = "AuthenticationResult.LoggedOut"
    }
}

fun authFailure(
    code: SafeCode,
    message: com.musicfusion.core.security.AuthUserMessage =
        com.musicfusion.core.security.AuthUserMessage.GENERIC,
    status: AuthenticationStatus = AuthenticationStatus.FAILURE
): AuthenticationResult.Failure =
    AuthenticationResult.Failure(AuthError(code, message), status)
