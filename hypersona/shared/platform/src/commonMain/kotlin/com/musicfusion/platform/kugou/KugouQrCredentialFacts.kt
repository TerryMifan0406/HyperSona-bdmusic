package com.musicfusion.platform.kugou

import com.musicfusion.auth.AuthenticationCredential
import com.musicfusion.auth.AuthenticationProvider
import com.musicfusion.auth.CredentialExpiry
import com.musicfusion.auth.CredentialKind
import com.musicfusion.auth.CredentialMetadata
import com.musicfusion.core.security.CredentialId
import com.musicfusion.core.security.SecretValue

/**
 * Server-issued facts from a confirmed Kugou QR login.
 *
 * Only status 4 with a non-blank token and userid can construct this type; the
 * parser rejects anything else. The canonical session cookie used for
 * persistence is kept internal: [toString]/[safeString] never contain the
 * token, the user id or the session key, and there is no public raw getter.
 */
class KugouQrCredentialFacts internal constructor(
    val token: SecretValue,
    val userId: SecretValue,
    val hasVipToken: Boolean,
    val vipToken: SecretValue?,
    val vipType: Int?,
    val appId: Int,
    val maskedUserId: String,
    val avatarUrl: String?,
    internal val sessionCookie: String
) {
    /**
     * Credential handed to the shared auth boundary. Its [CredentialId] is the
     * fixed production KUGOU_COOKIE id and its kind is QR_LOGIN_CREDENTIAL, so
     * the M15-B persistence policy still decides whether it may be stored.
     */
    internal fun credential(issuedAtEpochMillis: Long): AuthenticationCredential =
        AuthenticationCredential(
            CredentialMetadata(
                provider = AuthenticationProvider.KUGOU,
                kind = CredentialKind.QR_LOGIN_CREDENTIAL,
                credentialId = CredentialId.KUGOU_COOKIE,
                issuedAtEpochMillis = issuedAtEpochMillis,
                expiry = CredentialExpiry(null),
                refreshCapable = false
            ),
            SecretValue.fromUtf8(sessionCookie)
        )

    fun safeString(): String =
        "KugouQrCredentialFacts(appId=$appId,hasVipToken=$hasVipToken," +
            "vipType=${vipType ?: 0},maskedUserId=$maskedUserId," +
            "token=redacted,userId=redacted,vipToken=redacted)"

    override fun toString(): String = safeString()
}
