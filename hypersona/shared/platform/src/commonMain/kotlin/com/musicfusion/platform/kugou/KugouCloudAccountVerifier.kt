package com.musicfusion.platform.kugou

/**
 * Real account verifier backed by the signed cloud API.
 *
 * A successful `v7/get_all_list` response proves three server facts at once:
 * the token is accepted, it belongs to this user id, and the session is live.
 * That is the only path that may produce `login = ACTIVE` (and therefore
 * `CONNECTED`). Anything else fails closed: network problems stay
 * `NETWORK_ERROR`, an explicit rejection becomes `CREDENTIAL_REJECTED`, and an
 * unreadable shape stays `PROTOCOL_UNKNOWN`.
 */
class KugouCloudAccountVerifier(
    private val api: KugouCloudApi
) : KugouAccountVerifier {

    override suspend fun verify(cookieHeader: String): KugouVerificationResult {
        val credential = credentialFromCookie(cookieHeader)
            ?: return KugouVerificationResult.Unavailable("凭证字段不完整")
        return when (val result = api.playlists(credential)) {
            is KugouCloudResult.Success -> {
                val profile = (
                    api.accountProfile(credential) as? KugouCloudResult.Success<KugouCloudProfile>
                    )?.value
                KugouVerificationResult.Verified(
                    displayName = profile?.displayName,
                    avatarUrl = profile?.avatarUrl,
                    maskedUserId = maskUserId(credential.userId),
                    identityState = KugouIdentityState.VERIFIED,
                    loginState = KugouLoginState.ACTIVE,
                    playbackAuthorization = KugouPlaybackAuthorization.NOT_CHECKED
                )
            }
            is KugouCloudResult.Failure -> when (result.kind) {
                KugouCloudFailureKind.NETWORK -> KugouVerificationResult.NetworkError
                KugouCloudFailureKind.REJECTED -> KugouVerificationResult.InvalidCredential
                KugouCloudFailureKind.UNKNOWN_SHAPE ->
                    KugouVerificationResult.Unavailable("账号接口返回结构未识别")
            }
            is KugouCloudResult.NoCredential -> KugouVerificationResult.InvalidCredential
        }
    }

    private fun credentialFromCookie(cookieHeader: String): KugouApiCredential? {
        val fields = linkedMapOf<String, String>()
        for (part in cookieHeader.split(';')) {
            val index = part.indexOf('=')
            if (index <= 0) continue
            fields[part.substring(0, index).trim().lowercase()] =
                part.substring(index + 1).trim()
        }
        val token = fields["token"]?.takeIf { it.isNotEmpty() } ?: return null
        val userId = fields["userid"]?.takeIf { it.isNotEmpty() }
            ?: fields["kugouid"]?.takeIf { it.isNotEmpty() }
            ?: return null
        return KugouApiCredential(
            token = token,
            userId = userId,
            dfid = fields["dfid"] ?: "-",
            mid = fields["mid"] ?: fields["kugou_api_mid"] ?: "-",
            vipToken = fields["vip_token"] ?: fields["viptoken"] ?: "",
            vipType = (fields["vip_type"] ?: fields["viptype"] ?: "0")
                .toIntOrNull()
                ?: 0,
        )
    }

    private fun maskUserId(userId: String): String =
        if (userId.length <= 6) "***" else userId.take(2) + "***" + userId.takeLast(2)
}
