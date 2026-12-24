package com.musicfusion.platform.kugou

import com.musicfusion.core.model.SafeCode
import com.musicfusion.core.security.CredentialId
import com.musicfusion.core.security.CredentialStore
import com.musicfusion.core.security.CredentialStoreResult
import com.musicfusion.core.security.CredentialStoreStatus
import kotlin.coroutines.cancellation.CancellationException

/**
 * Account state is deliberately explicit. STORED_UNVERIFIED is not CONNECTED:
 * a locally parsed cookie has not been accepted by Kugou's servers.
 */
enum class KugouAccountState {
    NOT_CONNECTED,
    STORED_UNVERIFIED,
    VALIDATING,
    CONNECTED,
    IDENTITY_VERIFIED,
    EXPIRED,
    CREDENTIAL_REJECTED,
    NETWORK_ERROR,
    PROTOCOL_UNKNOWN,
    WEB_COOKIE_UNSUPPORTED,
    UNKNOWN_CREDENTIAL,
    INVALID_COOKIE,
    STORAGE_UNAVAILABLE,
    STORAGE_CORRUPTED,
    CLEARED
}

data class KugouAccountSnapshot(
    val state: KugouAccountState,
    val descriptor: KugouCookieDescriptor? = null,
    val storageStatus: CredentialStoreStatus = CredentialStoreStatus.UNKNOWN,
    val detail: String? = null,
    val verifiedDisplayName: String? = null,
    val avatarUrl: String? = null,
    val maskedUserId: String? = null,
    val identityState: KugouIdentityState = KugouIdentityState.UNKNOWN,
    val loginState: KugouLoginState = KugouLoginState.UNKNOWN,
    val playbackAuthorization: KugouPlaybackAuthorization = KugouPlaybackAuthorization.NOT_CHECKED
) {
    fun safeString(): String =
        "KugouAccountSnapshot(state=$state,storage=$storageStatus,hasDescriptor=${descriptor != null}," +
            "identity=$identityState,login=$loginState,playback=$playbackAuthorization)"

    override fun toString(): String = safeString()
}

sealed interface KugouVerificationResult {
    /**
     * A verifier must only return Verified when it has itself confirmed the
     * identity. The default login state preserves M14 semantics: Verified means
     * the provider accepted the credential as an active account. Verifiers that
     * can only confirm identity must set loginState = UNKNOWN explicitly.
     */
    data class Verified(
        val displayName: String? = null,
        val avatarUrl: String? = null,
        val maskedUserId: String? = null,
        val identityState: KugouIdentityState = KugouIdentityState.VERIFIED,
        val loginState: KugouLoginState = KugouLoginState.ACTIVE,
        val playbackAuthorization: KugouPlaybackAuthorization =
            KugouPlaybackAuthorization.NOT_CHECKED
    ) : KugouVerificationResult {
        override fun toString(): String =
            "KugouVerificationResult.Verified(identity=$identityState,login=$loginState," +
                "playback=$playbackAuthorization,displayNameLength=${displayName?.length ?: 0}," +
                "hasMaskedUserId=${maskedUserId != null})"
    }

    object Expired : KugouVerificationResult

    /**
     * The provider explicitly rejected the credential. This is not the same as
     * an expired credential and must never map to CONNECTED.
     */
    object InvalidCredential : KugouVerificationResult

    object NetworkError : KugouVerificationResult

    /**
     * Detail must be a safe static/user-facing string. It must not contain
     * response bodies, URLs or credential values.
     */
    data class Unavailable(val detail: String) : KugouVerificationResult {
        override fun toString(): String =
            "KugouVerificationResult.Unavailable(detailLength=${detail.length})"
    }

    object ProtocolUnknown : KugouVerificationResult
}

/**
 * Seam for a real Kugou account endpoint. It is intentionally not implemented
 * with speculative endpoints/signatures. A verified implementation must be
 * injected explicitly; the default fails closed to PROTOCOL_UNKNOWN.
 *
 * Contract:
 * - only [KugouAccountService] may call this after the credential manager has
 *   confirmed a complete API_TOKEN;
 * - web cookies and unknown credentials must never reach this method;
 * - identity, login state and playback authorization are separate facts.
 */
interface KugouAccountVerifier {
    suspend fun verify(cookieHeader: String): KugouVerificationResult
}

object UnsupportedKugouAccountVerifier : KugouAccountVerifier {
    override suspend fun verify(cookieHeader: String): KugouVerificationResult =
        KugouVerificationResult.ProtocolUnknown
}

/**
 * Android-facing Kugou account service.
 *
 * Security invariants:
 * - the cookie is parsed before storage;
 * - production uses CredentialId.KUGOU_COOKIE; tests may inject a fixed test id;
 * - plaintext never goes to DataStore/SharedPreferences/logs;
 * - storage failures fail closed and never fall back to plaintext;
 * - snapshots expose field names/counts only, never values;
 * - CONNECTED requires an explicit verifier result with identity VERIFIED and
 *   login ACTIVE. Playback authorization is never inferred from login.
 */
class KugouAccountService(
    store: CredentialStore,
    cookieParser: KugouCookieParser = KugouCookieParser(),
    private val verifier: KugouAccountVerifier = UnsupportedKugouAccountVerifier,
    credentialId: CredentialId = CredentialId.KUGOU_COOKIE
) {
    private val manager = KugouCredentialManager(store, cookieParser, credentialId)

    fun importCookie(rawCookie: String): KugouAccountSnapshot =
        when (val imported = manager.importCookie(rawCookie)) {
            is KugouCredentialImportResult.Stored -> KugouAccountSnapshot(
                state = KugouAccountState.STORED_UNVERIFIED,
                descriptor = imported.descriptor,
                storageStatus = imported.storageStatus,
                detail = "Cookie 已加密保存；尚未通过酷狗服务器验证"
            )
            is KugouCredentialImportResult.WebUnsupported -> KugouAccountSnapshot(
                state = KugouAccountState.WEB_COOKIE_UNSUPPORTED,
                descriptor = imported.descriptor,
                storageStatus = imported.storageStatus,
                detail = "检测到网页 Cookie；当前版本不支持直接用网页 Cookie 认证，" +
                    "请导入包含 token 与 userid 的 API 凭证"
            )
            is KugouCredentialImportResult.Unknown -> KugouAccountSnapshot(
                state = KugouAccountState.UNKNOWN_CREDENTIAL,
                descriptor = imported.descriptor,
                storageStatus = imported.storageStatus,
                detail = "无法识别该 Cookie 格式；未发现 API token/userid 或网页 Cookie 特征字段"
            )
            is KugouCredentialImportResult.Invalid -> KugouAccountSnapshot(
                state = KugouAccountState.INVALID_COOKIE,
                descriptor = imported.descriptor,
                storageStatus = imported.storageStatus,
                detail = imported.detail
            )
            is KugouCredentialImportResult.StorageFailure ->
                storageFailure(imported.failure, imported.descriptor)
            is KugouCredentialImportResult.StorageUnconfirmed -> KugouAccountSnapshot(
                state = KugouAccountState.STORAGE_UNAVAILABLE,
                descriptor = imported.descriptor,
                storageStatus = imported.storageStatus,
                detail = "凭证保存后无法确认"
            )
        }

    /**
     * Accepts a credential produced by the Kugou QR login flow.
     *
     * The cookie itself goes through the same import path as a manual import,
     * so classification, storage and failure handling stay identical. On
     * success the identity is server-confirmed (Kugou's login server issued a
     * token for this user id) while login liveness and playback authorization
     * stay unconfirmed: this method never returns CONNECTED.
     */
    fun acceptQrCredential(
        sessionCookie: String,
        maskedUserId: String?,
        avatarUrl: String? = null,
    ): KugouAccountSnapshot {
        val imported = importCookie(sessionCookie)
        if (imported.state != KugouAccountState.STORED_UNVERIFIED) return imported
        return imported.copy(
            state = KugouAccountState.IDENTITY_VERIFIED,
            detail = "扫码登录令牌已加密保存；酷狗登录服务器已签发该账号身份；" +
                "登录态与播放授权尚未确认",
            avatarUrl = safeText(avatarUrl, 512),
            maskedUserId = safeText(maskedUserId, 32),
            identityState = KugouIdentityState.VERIFIED,
            loginState = KugouLoginState.UNKNOWN,
            playbackAuthorization = KugouPlaybackAuthorization.NOT_CHECKED
        )
    }

    /**
     * Credential for the signed cloud endpoints. Module-internal: the token is
     * never exposed outside `shared/platform`, only [KugouCloudRepository] uses
     * it and it is never logged.
     */
    internal fun apiCredential(): KugouApiCredential? {
        val loaded = manager.load()
        if (loaded !is KugouCredentialLoadResult.ApiToken) return null
        val fields = linkedMapOf<String, String>()
        for (part in loaded.cookieHeader.split(';')) {
            val index = part.indexOf('=')
            if (index <= 0) continue
            fields[part.substring(0, index).trim().lowercase()] = part.substring(index + 1).trim()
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

    internal fun sessionCookieHeader(): String? =
        (manager.load() as? KugouCredentialLoadResult.ApiToken)?.cookieHeader

    internal fun replaceSessionCookie(cookieHeader: String): Boolean =
        manager.importCookie(cookieHeader) is KugouCredentialImportResult.Stored

    fun snapshot(): KugouAccountSnapshot = manager.load().toSnapshot()

    suspend fun validate(): KugouAccountSnapshot {
        val loaded = manager.load()
        val api = loaded as? KugouCredentialLoadResult.ApiToken
            ?: return loaded.toSnapshot()
        val result = try {
            verifier.verify(api.cookieHeader)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            KugouVerificationResult.Unavailable("账号验证暂时不可用")
        }
        return verificationSnapshot(api.descriptor, result)
    }

    fun clear(): KugouAccountSnapshot =
        when (val cleared = manager.clear()) {
            is KugouCredentialClearResult.Cleared -> KugouAccountSnapshot(
                state = KugouAccountState.CLEARED,
                storageStatus = cleared.storageStatus,
                detail = "本地凭证已清除"
            )
            is KugouCredentialClearResult.Failure -> storageFailure(cleared.failure, null)
        }

    private fun KugouCredentialLoadResult.toSnapshot(): KugouAccountSnapshot =
        when (this) {
            is KugouCredentialLoadResult.ApiToken -> KugouAccountSnapshot(
                state = KugouAccountState.STORED_UNVERIFIED,
                descriptor = descriptor,
                storageStatus = manager.storageStatus(),
                detail = "凭证已加密保存；尚未通过酷狗服务器验证"
            )
            is KugouCredentialLoadResult.WebUnsupported -> KugouAccountSnapshot(
                state = KugouAccountState.WEB_COOKIE_UNSUPPORTED,
                descriptor = descriptor,
                storageStatus = storageStatus,
                detail = "已保存凭证是网页 Cookie；当前版本不支持直接认证"
            )
            is KugouCredentialLoadResult.Unknown -> KugouAccountSnapshot(
                state = KugouAccountState.STORAGE_CORRUPTED,
                descriptor = descriptor,
                storageStatus = storageStatus,
                detail = "已保存凭证格式无法识别"
            )
            is KugouCredentialLoadResult.Corrupted -> KugouAccountSnapshot(
                state = KugouAccountState.STORAGE_CORRUPTED,
                descriptor = descriptor,
                storageStatus = storageStatus,
                detail = detail
            )
            is KugouCredentialLoadResult.Missing -> KugouAccountSnapshot(
                state = KugouAccountState.NOT_CONNECTED,
                storageStatus = storageStatus,
                detail = "尚未连接酷狗账号"
            )
            is KugouCredentialLoadResult.StorageUnavailable -> KugouAccountSnapshot(
                state = KugouAccountState.STORAGE_UNAVAILABLE,
                storageStatus = storageStatus,
                detail = "安全存储不可用，已拒绝明文降级"
            )
            is KugouCredentialLoadResult.StorageFailure ->
                storageFailure(failure, null)
        }

    private fun verificationSnapshot(
        descriptor: KugouCookieDescriptor,
        result: KugouVerificationResult
    ): KugouAccountSnapshot {
        val base = KugouAccountSnapshot(
            state = KugouAccountState.STORED_UNVERIFIED,
            descriptor = descriptor,
            storageStatus = manager.storageStatus()
        )
        return when (result) {
            is KugouVerificationResult.Verified -> {
                val state = when {
                    result.identityState == KugouIdentityState.REJECTED ||
                        result.loginState == KugouLoginState.REJECTED ->
                        KugouAccountState.CREDENTIAL_REJECTED
                    result.loginState == KugouLoginState.EXPIRED -> KugouAccountState.EXPIRED
                    result.identityState == KugouIdentityState.UNKNOWN ->
                        KugouAccountState.PROTOCOL_UNKNOWN
                    result.loginState == KugouLoginState.ACTIVE -> KugouAccountState.CONNECTED
                    else -> KugouAccountState.IDENTITY_VERIFIED
                }
                base.copy(
                    state = state,
                    detail = when (state) {
                        KugouAccountState.CONNECTED -> "酷狗服务器已确认账号"
                        KugouAccountState.IDENTITY_VERIFIED ->
                            "账号身份已验证；登录态尚未确认"
                        KugouAccountState.EXPIRED -> "Cookie 已失效，请重新导入"
                        KugouAccountState.CREDENTIAL_REJECTED -> "酷狗服务器拒绝了该凭证"
                        else -> "身份或登录态尚未确认"
                    },
                    verifiedDisplayName = safeText(result.displayName, 64),
                    avatarUrl = safeText(result.avatarUrl, 512),
                    maskedUserId = safeText(result.maskedUserId, 32),
                    identityState = result.identityState,
                    loginState = result.loginState,
                    playbackAuthorization = result.playbackAuthorization
                )
            }
            KugouVerificationResult.InvalidCredential -> base.copy(
                state = KugouAccountState.CREDENTIAL_REJECTED,
                detail = "酷狗服务器拒绝了该凭证",
                identityState = KugouIdentityState.REJECTED,
                loginState = KugouLoginState.REJECTED
            )
            KugouVerificationResult.Expired -> base.copy(
                state = KugouAccountState.EXPIRED,
                detail = "Cookie 已失效，请重新导入",
                loginState = KugouLoginState.EXPIRED
            )
            KugouVerificationResult.NetworkError -> base.copy(
                state = KugouAccountState.NETWORK_ERROR,
                detail = "网络异常，暂时无法验证"
            )
            is KugouVerificationResult.Unavailable -> base.copy(
                state = KugouAccountState.PROTOCOL_UNKNOWN,
                detail = safeText(result.detail, 160) ?: "酷狗账号协议尚未验证，暂不能确认真实登录态"
            )
            KugouVerificationResult.ProtocolUnknown -> base.copy(
                state = KugouAccountState.PROTOCOL_UNKNOWN,
                detail = "酷狗账号协议尚未验证，暂不能确认真实登录态"
            )
        }
    }

    private fun storageFailure(
        failure: CredentialStoreResult.Failure,
        descriptor: KugouCookieDescriptor?
    ): KugouAccountSnapshot {
        val state = when (failure.status) {
            CredentialStoreStatus.CORRUPTED -> KugouAccountState.STORAGE_CORRUPTED
            else -> KugouAccountState.STORAGE_UNAVAILABLE
        }
        return KugouAccountSnapshot(
            state = state,
            descriptor = descriptor,
            storageStatus = failure.status,
            detail = if (state == KugouAccountState.STORAGE_CORRUPTED) {
                "安全存储数据损坏"
            } else {
                "安全存储不可用，已拒绝明文降级"
            }
        )
    }

    private fun safeText(value: String?, maxLength: Int): String? =
        value
            ?.filterNot { it.isISOControl() }
            ?.trim()
            ?.take(maxLength)
            ?.takeIf { it.isNotEmpty() }
}
