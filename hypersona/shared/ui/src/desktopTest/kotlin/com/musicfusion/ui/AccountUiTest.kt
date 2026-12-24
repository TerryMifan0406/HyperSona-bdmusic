package com.musicfusion.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import com.musicfusion.ui.design.MfTheme
import com.musicfusion.ui.model.AccountCredentialKind
import com.musicfusion.ui.model.AccountIdentityStatus
import com.musicfusion.ui.model.AccountLoginStatus
import com.musicfusion.ui.model.AccountPlaybackAuthorization
import com.musicfusion.ui.model.AccountUiState
import com.musicfusion.ui.model.AccountUiStatus
import com.musicfusion.ui.screens.AccountScreen
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class AccountUiTest {

    @Test
    fun notConnectedShowsImportAndHidesCookieByDefault() = runComposeUiTest {
        var input by mutableStateOf("")
        var imported = false
        setContent {
            MfTheme {
                AccountScreen(
                    state = AccountUiState(),
                    cookieInput = input,
                    onCookieInputChange = { input = it },
                    onImport = { imported = true },
                    onValidate = {},
                    onRefresh = {},
                    onClear = {},
                    onBack = {}
                )
            }
        }
        onNodeWithText("账号管理").assertExists()
        onNodeWithText("未连接").assertExists()
        onNodeWithText("导入酷狗 Cookie").assertExists()
        onNodeWithTag("account-cookie-input").performTextInput("token=TEST_COOKIE_DO_NOT_LOG; userid=1")
        // Compose 会把原始 InputText 暴露给语义树，即使 visualTransformation 已把 EditableText 遮成圆点。
        // 安全断言检查用户实际看到的 EditableText，而不是 InputText。
        val masked = onNodeWithTag("account-cookie-input").fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text
        assertTrue(masked.isNotEmpty() && !masked.contains("TEST_COOKIE"))
        onNodeWithText("查看").performClick()
        val revealed = onNodeWithTag("account-cookie-input").fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text
        assertTrue(revealed.contains("TEST_COOKIE_DO_NOT_LOG"))
        onNodeWithText("加密保存").performScrollTo().performClick()
        assertTrue(imported)
    }

    @Test
    fun storedStateOffersReimportAndClearConfirmation() = runComposeUiTest {
        var cleared = false
        var validated = false
        setContent {
            MfTheme {
                AccountScreen(
                    state = AccountUiState(
                        status = AccountUiStatus.STORED_UNVERIFIED,
                        detail = "Cookie 已加密保存；尚未通过酷狗服务器验证",
                        fieldCount = 4,
                        hasToken = true,
                        hasUserId = true,
                        hasDeviceId = true
                    ),
                    cookieInput = "",
                    onCookieInputChange = {},
                    onImport = {},
                    onValidate = { validated = true },
                    onRefresh = {},
                    onClear = { cleared = true },
                    onBack = {}
                )
            }
        }
        onNodeWithText("凭证已保存，未验证").assertExists()
        onNodeWithText("重新导入 Cookie").performScrollTo().assertExists()
        onNodeWithText("验证账号").performScrollTo().performClick()
        assertTrue(validated)
        onNodeWithText("安全清除凭证").performScrollTo().performClick()
        onNodeWithText("清除酷狗凭证？").assertExists()
        onNodeWithText("清除").performClick()
        assertTrue(cleared)
    }

    @Test
    fun protocolUnknownAndStorageFailureAreExplicit() = runComposeUiTest {
        var first by mutableStateOf(true)
        setContent {
            MfTheme {
                AccountScreen(
                    state = if (first) {
                        AccountUiState(
                            status = AccountUiStatus.PROTOCOL_UNKNOWN,
                            detail = "酷狗账号协议尚未验证，暂不能确认真实登录态",
                            fieldCount = 4,
                            hasToken = true,
                            hasUserId = true
                        )
                    } else {
                        AccountUiState(
                            status = AccountUiStatus.STORAGE_UNAVAILABLE,
                            detail = "安全存储不可用，已拒绝明文降级",
                            storageReady = false
                        )
                    },
                    cookieInput = "",
                    onCookieInputChange = {},
                    onImport = {},
                    onValidate = {},
                    onRefresh = {},
                    onClear = {},
                    onBack = {}
                )
            }
        }
        onNodeWithText("暂时无法验证").assertExists()
        onNodeWithText("协议尚未验证", substring = true).assertExists()
        first = false
        onNodeWithText("安全存储不可用").assertExists()
        onNodeWithText("已拒绝明文降级", substring = true).assertExists()
    }

    @Test
    fun credentialKindIsExplicitForApiWebAndUnknown() = runComposeUiTest {
        var state by mutableStateOf(
            AccountUiState(
                status = AccountUiStatus.STORED_UNVERIFIED,
                credentialKind = AccountCredentialKind.API_TOKEN,
                detail = "Cookie 已加密保存；尚未通过酷狗服务器验证",
                fieldCount = 3,
                hasToken = true,
                hasUserId = true,
                hasDeviceId = true
            )
        )
        setContent {
            MfTheme {
                AccountScreen(
                    state = state,
                    cookieInput = "",
                    onCookieInputChange = {},
                    onImport = {},
                    onValidate = {},
                    onRefresh = {},
                    onClear = {},
                    onBack = {}
                )
            }
        }
        onNodeWithText("API Token").assertExists()

        state = AccountUiState(
            status = AccountUiStatus.WEB_COOKIE_UNSUPPORTED,
            credentialKind = AccountCredentialKind.WEB_COOKIE,
            detail = "检测到网页 Cookie；当前版本不支持直接用网页 Cookie 认证",
            fieldCount = 8,
            hasUserId = false,
            hasDeviceId = true
        )
        onNodeWithText("网页 Cookie 暂不支持").assertExists()
        onNodeWithText("网页 Cookie（不支持直接认证）").assertExists()

        state = AccountUiState(
            status = AccountUiStatus.UNKNOWN_CREDENTIAL,
            credentialKind = AccountCredentialKind.UNKNOWN,
            detail = "无法识别该 Cookie 格式",
            fieldCount = 1
        )
        onNodeWithText("无法识别凭证").assertExists()
        onNodeWithText("无法识别该 Cookie 格式").assertExists()
    }

    @Test
    fun identityLoginAndPlaybackAuthorizationAreSeparate() = runComposeUiTest {
        var state by mutableStateOf(
            AccountUiState(
                status = AccountUiStatus.CONNECTED,
                credentialKind = AccountCredentialKind.API_TOKEN,
                identityStatus = AccountIdentityStatus.VERIFIED,
                loginStatus = AccountLoginStatus.ACTIVE,
                playbackAuthorization = AccountPlaybackAuthorization.DENIED,
                detail = "酷狗服务器已确认账号",
                fieldCount = 3,
                hasToken = true,
                hasUserId = true
            )
        )
        setContent {
            MfTheme {
                AccountScreen(
                    state = state,
                    cookieInput = "",
                    onCookieInputChange = {},
                    onImport = {},
                    onValidate = {},
                    onRefresh = {},
                    onClear = {},
                    onBack = {}
                )
            }
        }
        onNodeWithText("已连接").assertExists()
        onNodeWithText("已验证").assertExists()
        onNodeWithText("有效").assertExists()
        onNodeWithText("未授权").assertExists()

        state = state.copy(
            status = AccountUiStatus.IDENTITY_VERIFIED,
            loginStatus = AccountLoginStatus.UNKNOWN,
            playbackAuthorization = AccountPlaybackAuthorization.NOT_CHECKED
        )
        onNodeWithText("身份已验证，登录态未知").assertExists()
        onNodeWithText("未检查").assertExists()

        state = state.copy(
            status = AccountUiStatus.CREDENTIAL_REJECTED,
            identityStatus = AccountIdentityStatus.REJECTED,
            loginStatus = AccountLoginStatus.REJECTED
        )
        onNodeWithText("凭证被拒绝").assertExists()
        onAllNodesWithText("被拒绝").assertCountEquals(2)
    }

    @Test
    fun storageLabelIsConfigurableForTheDesktop() = runComposeUiTest {
        setContent {
            MfTheme {
                AccountScreen(
                    state = AccountUiState(status = AccountUiStatus.NOT_CONNECTED),
                    cookieInput = "",
                    onCookieInputChange = {},
                    onImport = {},
                    onValidate = {},
                    onRefresh = {},
                    onClear = {},
                    onBack = {},
                    storageLabel = "Windows DPAPI (CurrentUser)",
                    securityNote = "TEST_ONLY_WINDOWS_SECURITY_NOTE"
                )
            }
        }
        onNodeWithText("Windows DPAPI (CurrentUser)").assertExists()
        onNodeWithText("TEST_ONLY_WINDOWS_SECURITY_NOTE").assertExists()
    }
}
