package com.musicfusion.ui.model

enum class AccountCredentialKind {
    API_TOKEN,
    WEB_COOKIE,
    PLATFORM_COOKIE,
    UNKNOWN;

    val displayName: String
        get() = when (this) {
            API_TOKEN -> "API Token"
            WEB_COOKIE -> "网页 Cookie（不支持直接认证）"
            PLATFORM_COOKIE -> "平台登录 Cookie"
            UNKNOWN -> "未识别"
        }
}

enum class AccountIdentityStatus {
    UNKNOWN,
    VERIFIED,
    REJECTED;

    val displayName: String
        get() = when (this) {
            UNKNOWN -> "未验证"
            VERIFIED -> "已验证"
            REJECTED -> "被拒绝"
        }
}

enum class AccountLoginStatus {
    UNKNOWN,
    ACTIVE,
    EXPIRED,
    REJECTED;

    val displayName: String
        get() = when (this) {
            UNKNOWN -> "未知"
            ACTIVE -> "有效"
            EXPIRED -> "已失效"
            REJECTED -> "被拒绝"
        }
}

enum class AccountPlaybackAuthorization {
    NOT_CHECKED,
    AUTHORIZED,
    DENIED,
    UNKNOWN;

    val displayName: String
        get() = when (this) {
            NOT_CHECKED -> "未检查"
            AUTHORIZED -> "已授权"
            DENIED -> "未授权"
            UNKNOWN -> "未知"
        }
}

enum class AccountUiStatus {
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

/**
 * UI-facing account state. It contains no cookie/token value, only safe
 * field-presence flags and counts.
 */
data class AccountUiState(
    val providerName: String = "酷狗音乐",
    val status: AccountUiStatus = AccountUiStatus.NOT_CONNECTED,
    val credentialKind: AccountCredentialKind = AccountCredentialKind.UNKNOWN,
    val identityStatus: AccountIdentityStatus = AccountIdentityStatus.UNKNOWN,
    val loginStatus: AccountLoginStatus = AccountLoginStatus.UNKNOWN,
    val playbackAuthorization: AccountPlaybackAuthorization =
        AccountPlaybackAuthorization.NOT_CHECKED,
    val detail: String? = "尚未连接酷狗账号",
    val fieldCount: Int = 0,
    val hasToken: Boolean = false,
    val hasUserId: Boolean = false,
    val hasDeviceId: Boolean = false,
    val storageReady: Boolean = true,
    val verifiedDisplayName: String? = null,
    val avatarUrl: String? = null,
    val maskedUserId: String? = null,
    val busy: Boolean = false
) {
    val hasStoredCredential: Boolean
        get() = status == AccountUiStatus.STORED_UNVERIFIED ||
            status == AccountUiStatus.CONNECTED ||
            status == AccountUiStatus.IDENTITY_VERIFIED ||
            status == AccountUiStatus.EXPIRED ||
            status == AccountUiStatus.CREDENTIAL_REJECTED ||
            status == AccountUiStatus.NETWORK_ERROR ||
            status == AccountUiStatus.PROTOCOL_UNKNOWN ||
            status == AccountUiStatus.VALIDATING

    val statusTitle: String
        get() = when (status) {
            AccountUiStatus.NOT_CONNECTED -> "未连接"
            AccountUiStatus.STORED_UNVERIFIED -> "凭证已保存，未验证"
            AccountUiStatus.VALIDATING -> "正在验证"
            AccountUiStatus.CONNECTED -> "已连接"
            AccountUiStatus.IDENTITY_VERIFIED -> "身份已验证，登录态未知"
            AccountUiStatus.EXPIRED -> "凭证已失效"
            AccountUiStatus.CREDENTIAL_REJECTED -> "凭证被拒绝"
            AccountUiStatus.NETWORK_ERROR -> "网络异常"
            AccountUiStatus.PROTOCOL_UNKNOWN -> "暂时无法验证"
            AccountUiStatus.WEB_COOKIE_UNSUPPORTED -> "网页 Cookie 暂不支持"
            AccountUiStatus.UNKNOWN_CREDENTIAL -> "无法识别凭证"
            AccountUiStatus.INVALID_COOKIE -> "Cookie 无效"
            AccountUiStatus.STORAGE_UNAVAILABLE -> "安全存储不可用"
            AccountUiStatus.STORAGE_CORRUPTED -> "安全存储数据损坏"
            AccountUiStatus.CLEARED -> "已清除凭证"
        }
}
