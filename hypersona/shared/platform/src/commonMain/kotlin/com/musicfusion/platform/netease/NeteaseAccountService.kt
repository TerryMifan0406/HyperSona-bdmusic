package com.musicfusion.platform.netease

import com.musicfusion.core.model.SafeCode
import com.musicfusion.core.security.AuthorizedCredentialAccess
import com.musicfusion.core.security.CredentialId
import com.musicfusion.core.security.CredentialStore
import com.musicfusion.core.security.CredentialStoreResult
import com.musicfusion.core.security.CredentialStoreStatus
import com.musicfusion.core.security.SecretValue
import kotlin.coroutines.cancellation.CancellationException

enum class NeteaseAccountState {
    NOT_CONNECTED,
    STORED_UNVERIFIED,
    CONNECTED,
    EXPIRED,
    CREDENTIAL_REJECTED,
    NETWORK_ERROR,
    PROTOCOL_UNKNOWN,
    INVALID_COOKIE,
    STORAGE_UNAVAILABLE,
    STORAGE_CORRUPTED,
    CLEARED
}

data class NeteaseAccountSnapshot(
    val state: NeteaseAccountState,
    val descriptor: NeteaseCookieDescriptor? = null,
    val storageStatus: CredentialStoreStatus = CredentialStoreStatus.UNKNOWN,
    val detail: String? = null,
    val verifiedDisplayName: String? = null,
    val avatarUrl: String? = null,
    val maskedUserId: String? = null
) {
    fun safeString(): String =
        "NeteaseAccountSnapshot(state=$state,storage=$storageStatus," +
            "fields=${descriptor?.fieldNames?.size ?: 0},hasMusicU=${descriptor?.hasMusicU == true})"

    override fun toString(): String = safeString()
}

sealed interface NeteaseVerificationResult {
    data class Verified(
        val displayName: String? = null,
        val avatarUrl: String? = null,
        val maskedUserId: String? = null
    ) : NeteaseVerificationResult

    object InvalidCredential : NeteaseVerificationResult
    object Expired : NeteaseVerificationResult
    object NetworkError : NeteaseVerificationResult
    object ProtocolUnknown : NeteaseVerificationResult
    data class Unavailable(val detail: String) : NeteaseVerificationResult
}

interface NeteaseAccountVerifier {
    suspend fun verify(cookieHeader: String): NeteaseVerificationResult
}

object UnsupportedNeteaseAccountVerifier : NeteaseAccountVerifier {
    override suspend fun verify(cookieHeader: String): NeteaseVerificationResult =
        NeteaseVerificationResult.ProtocolUnknown
}

class NeteaseAccountVerifierImpl(
    private val api: NeteaseCloudApi
) : NeteaseAccountVerifier {
    override suspend fun verify(cookieHeader: String): NeteaseVerificationResult {
        val credential = NeteaseCredential.parse(cookieHeader)
            ?: return NeteaseVerificationResult.InvalidCredential
        return when (val result = api.accountProfile(credential)) {
            is NeteaseCloudResult.Success -> {
                val profile = result.value
                NeteaseVerificationResult.Verified(
                    displayName = profile.displayName,
                    avatarUrl = profile.avatarUrl,
                    maskedUserId = maskUserId(profile.userId)
                )
            }
            is NeteaseCloudResult.Failure -> when (result.kind) {
                NeteaseCloudFailureKind.NETWORK -> NeteaseVerificationResult.NetworkError
                NeteaseCloudFailureKind.REJECTED -> NeteaseVerificationResult.InvalidCredential
                NeteaseCloudFailureKind.UNKNOWN_SHAPE -> NeteaseVerificationResult.ProtocolUnknown
            }
            is NeteaseCloudResult.NoCredential -> NeteaseVerificationResult.InvalidCredential
        }
    }

    private fun maskUserId(value: String?): String? {
        val userId = value?.takeIf { it.isNotBlank() } ?: return null
        return if (userId.length <= 6) "***" else userId.take(2) + "***" + userId.takeLast(2)
    }
}

class NeteaseAccountService(
    private val store: CredentialStore,
    private val cookieParser: NeteaseCookieParser = NeteaseCookieParser(),
    private val verifier: NeteaseAccountVerifier = UnsupportedNeteaseAccountVerifier,
    private val credentialId: CredentialId = CredentialId.NETEASE_COOKIE
) : NeteaseAccountGateway {
    private val access = AuthorizedCredentialAccess(store)

    override fun importCookie(rawCookie: String): NeteaseAccountSnapshot {
        val trimmed = rawCookie.trim()
        val storage = store.getStorageStatus()
        if (trimmed.isEmpty()) {
            return NeteaseAccountSnapshot(
                state = NeteaseAccountState.INVALID_COOKIE,
                storageStatus = storage,
                detail = "Cookie 为空"
            )
        }
        val parsed = cookieParser.parseRaw(SecretValue.fromUtf8(trimmed))
        if (parsed !is NeteaseCookieParseResult.Success) {
            return NeteaseAccountSnapshot(
                state = NeteaseAccountState.INVALID_COOKIE,
                storageStatus = storage,
                detail = "Cookie 无效或不含 MUSIC_U"
            )
        }
        val saved = store.save(credentialId, SecretValue.fromUtf8(trimmed))
        if (saved is CredentialStoreResult.Failure) return storageFailure(saved)
        if (!store.contains(credentialId)) {
            return NeteaseAccountSnapshot(
                state = NeteaseAccountState.STORAGE_UNAVAILABLE,
                descriptor = parsed.descriptor,
                storageStatus = store.getStorageStatus(),
                detail = "凭证保存后无法确认"
            )
        }
        return NeteaseAccountSnapshot(
            state = NeteaseAccountState.STORED_UNVERIFIED,
            descriptor = parsed.descriptor,
            storageStatus = store.getStorageStatus(),
            detail = "网易云 Cookie 已加密保存；尚未验证登录态"
        )
    }

    override fun snapshot(): NeteaseAccountSnapshot = loadSnapshot()

    override suspend fun validate(): NeteaseAccountSnapshot {
        val raw = loadRawCookie()
        if (raw == null) return loadSnapshot()
        val parsed = cookieParser.parseRaw(SecretValue.fromUtf8(raw))
        if (parsed !is NeteaseCookieParseResult.Success) {
            return NeteaseAccountSnapshot(
                state = NeteaseAccountState.STORAGE_CORRUPTED,
                storageStatus = store.getStorageStatus(),
                detail = "已保存凭证格式无法识别"
            )
        }
        val credential = NeteaseCredential.parse(raw)
            ?: return NeteaseAccountSnapshot(
                state = NeteaseAccountState.STORAGE_CORRUPTED,
                descriptor = parsed.descriptor,
                storageStatus = store.getStorageStatus(),
                detail = "已保存凭证缺少 MUSIC_U"
            )
        val result = try {
            verifier.verify(credential.cookieHeader())
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            NeteaseVerificationResult.Unavailable("账号验证暂时不可用")
        }
        return verificationSnapshot(parsed.descriptor, result)
    }

    override fun clear(): NeteaseAccountSnapshot {
        val deleted = store.delete(credentialId)
        if (deleted is CredentialStoreResult.Failure) return storageFailure(deleted)
        return NeteaseAccountSnapshot(
            state = NeteaseAccountState.CLEARED,
            storageStatus = store.getStorageStatus(),
            detail = "本地网易云凭证已清除"
        )
    }

    internal fun credential(): NeteaseCredential? {
        val raw = loadRawCookie() ?: return null
        return NeteaseCredential.parse(raw)
    }

    private fun loadRawCookie(): String? {
        val loaded = access.withBytes(credentialId) { bytes -> bytes.decodeToString() }
        return (loaded as? CredentialStoreResult.Success)?.value
    }

    private fun loadSnapshot(): NeteaseAccountSnapshot {
        val storage = store.getStorageStatus()
        if (storage != CredentialStoreStatus.READY) {
            return if (store.contains(credentialId)) {
                NeteaseAccountSnapshot(
                    state = NeteaseAccountState.STORAGE_UNAVAILABLE,
                    storageStatus = storage,
                    detail = "安全存储不可用，已拒绝明文降级"
                )
            } else {
                NeteaseAccountSnapshot(
                    state = NeteaseAccountState.NOT_CONNECTED,
                    storageStatus = storage,
                    detail = "尚未连接网易云账号"
                )
            }
        }
        val loaded = access.withBytes(credentialId) { bytes -> bytes.decodeToString() }
        if (loaded is CredentialStoreResult.Failure) {
            return if (loaded.code == SafeCode.STORAGE_NOT_FOUND) {
                NeteaseAccountSnapshot(
                    state = NeteaseAccountState.NOT_CONNECTED,
                    storageStatus = storage,
                    detail = "尚未连接网易云账号"
                )
            } else {
                storageFailure(loaded)
            }
        }
        val raw = (loaded as CredentialStoreResult.Success).value
        val parsed = cookieParser.parseRaw(SecretValue.fromUtf8(raw))
        if (parsed !is NeteaseCookieParseResult.Success) {
            return NeteaseAccountSnapshot(
                state = NeteaseAccountState.STORAGE_CORRUPTED,
                storageStatus = storage,
                detail = "已保存凭证格式损坏"
            )
        }
        return NeteaseAccountSnapshot(
            state = NeteaseAccountState.STORED_UNVERIFIED,
            descriptor = parsed.descriptor,
            storageStatus = storage,
            detail = "网易云 Cookie 已加密保存；尚未验证登录态"
        )
    }

    private fun verificationSnapshot(
        descriptor: NeteaseCookieDescriptor,
        result: NeteaseVerificationResult
    ): NeteaseAccountSnapshot {
        val base = NeteaseAccountSnapshot(
            state = NeteaseAccountState.STORED_UNVERIFIED,
            descriptor = descriptor,
            storageStatus = store.getStorageStatus()
        )
        return when (result) {
            is NeteaseVerificationResult.Verified -> base.copy(
                state = NeteaseAccountState.CONNECTED,
                detail = "网易云服务器已确认账号",
                verifiedDisplayName = safeText(result.displayName, 64),
                avatarUrl = safeText(result.avatarUrl, 512),
                maskedUserId = safeText(result.maskedUserId, 32)
            )
            NeteaseVerificationResult.InvalidCredential -> base.copy(
                state = NeteaseAccountState.CREDENTIAL_REJECTED,
                detail = "网易云服务器拒绝了该 Cookie"
            )
            NeteaseVerificationResult.Expired -> base.copy(
                state = NeteaseAccountState.EXPIRED,
                detail = "网易云 Cookie 已失效，请重新登录"
            )
            NeteaseVerificationResult.NetworkError -> base.copy(
                state = NeteaseAccountState.NETWORK_ERROR,
                detail = "网络异常，暂时无法验证"
            )
            NeteaseVerificationResult.ProtocolUnknown -> base.copy(
                state = NeteaseAccountState.PROTOCOL_UNKNOWN,
                detail = "网易云账号返回结构无法识别"
            )
            is NeteaseVerificationResult.Unavailable -> base.copy(
                state = NeteaseAccountState.PROTOCOL_UNKNOWN,
                detail = safeText(result.detail, 160)
            )
        }
    }

    private fun storageFailure(
        failure: CredentialStoreResult.Failure
    ): NeteaseAccountSnapshot {
        val state = if (failure.status == CredentialStoreStatus.CORRUPTED) {
            NeteaseAccountState.STORAGE_CORRUPTED
        } else {
            NeteaseAccountState.STORAGE_UNAVAILABLE
        }
        return NeteaseAccountSnapshot(
            state = state,
            storageStatus = failure.status,
            detail = if (state == NeteaseAccountState.STORAGE_CORRUPTED) {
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
