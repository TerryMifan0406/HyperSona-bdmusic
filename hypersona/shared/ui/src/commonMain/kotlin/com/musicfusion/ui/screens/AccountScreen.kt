package com.musicfusion.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.musicfusion.ui.components.MfIcon
import com.musicfusion.ui.components.MfIconKind
import com.musicfusion.ui.model.AccountUiState
import com.musicfusion.ui.model.AccountUiStatus
import com.musicfusion.ui.teak.HyperCeilerAboutBackground
import com.musicfusion.ui.teak.HyperBackgroundGlow
import com.musicfusion.ui.teak.LocalTeakColors
import com.musicfusion.ui.teak.TeakActionRow
import com.musicfusion.ui.teak.TeakBackdropSourceHost
import com.musicfusion.ui.teak.TeakButton
import com.musicfusion.ui.teak.TeakButtonStyle
import com.musicfusion.ui.teak.TeakContinuousCornerShape
import com.musicfusion.ui.teak.TeakDialog
import com.musicfusion.ui.teak.TeakGlassRole
import com.musicfusion.ui.teak.TeakHyperOsBlueBright
import com.musicfusion.ui.teak.TeakIconPillButton
import com.musicfusion.ui.teak.TeakPullToRefreshBox
import com.musicfusion.ui.teak.TeakShapes
import com.musicfusion.ui.teak.teakGlass
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private object AccountPageMetrics {
    val HeaderHeight = 342.dp
    val HeroMarkSize = 86.dp
    val CardInset = 12.dp
    val CardRadius = 16.dp
}

private val AccountEaseOut = CubicBezierEasing(0.215f, 0.61f, 0.355f, 1f)

/**
 * Kugou / Netease account and credential surface.
 *
 * Uses the same HyperCeiler-style animated backdrop, hero transition, glass
 * status capsule and compact section cards as the app's About surface. Cookie
 * content remains transient and is never rendered in summaries or logs.
 */
@Composable
fun AccountScreen(
    state: AccountUiState,
    cookieInput: String,
    onCookieInputChange: (String) -> Unit,
    onImport: () -> Unit,
    onValidate: () -> Unit,
    onRefresh: () -> Unit,
    onClear: () -> Unit,
    onBack: () -> Unit,
    onOpenWeb: (() -> Unit)? = null,
    onOpenQr: (() -> Unit)? = null,
    onOpenCloud: (() -> Unit)? = null,
    storageLabel: String = "Android Keystore / AES-256-GCM",
    securityNote: String = "Cookie 仅写入 Android Keystore 保护的加密文件；不展示完整值，不写普通日志，不复制到 Watch，不进入 WebDAV。Android、Windows、Watch 各自独立登录，服务端数据以酷狗云端为准。",
    subtitle: String = "酷狗独立客户端 · 本地安全存储",
    serviceTitle: String = "酷狗服务",
    webLoginTitle: String = "酷狗网页版",
    qrLoginSubtitle: String = "酷狗 App",
    importHint: String = "仅支持包含 token 与 userid 的 API Cookie。网页 Cookie 会被识别，但不会误当作 API 凭证。",
    cookieLabel: String = "API Cookie",
    cookiePlaceholder: String = "粘贴包含 token、userid 的 API Cookie",
    tokenLabel: String = "token",
    userIdLabel: String = "userid",
    clearProviderName: String = "酷狗",
    animatedBackground: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = LocalTeakColors.current
    val density = LocalDensity.current
    val scrollState = rememberScrollState()
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navigationBar =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val headerPx = with(density) { AccountPageMetrics.HeaderHeight.toPx() }
    val scrollY = scrollState.value.toFloat()
    val scrollProgress = (scrollY / headerPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
    val backgroundAlpha = 1f - scrollProgress
    val heroFade = (1f - (scrollY / (headerPx * 0.82f).coerceAtLeast(1f))).coerceIn(0f, 1f)
    val heroScale = 1f - scrollProgress * 0.08f
    val collapsedTitleAlpha by animateFloatAsState(
        targetValue = if (scrollProgress >= 0.68f) 1f else 0f,
        animationSpec = tween(durationMillis = 180),
        label = "account_collapsed_title",
    )
    val enterAlpha = remember { Animatable(0f) }
    val enterTranslation = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        coroutineScope {
            launch {
                enterAlpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = 240,
                        easing = CubicBezierEasing(0.0f, 0.0f, 1f, 1f),
                    ),
                )
            }
            launch {
                enterTranslation.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = 320,
                        delayMillis = 0,
                        easing = AccountEaseOut,
                    ),
                )
            }
        }
    }

    var visible by remember { mutableStateOf(false) }
    var showImport by remember(state.hasStoredCredential) {
        mutableStateOf(!state.hasStoredCredential)
    }
    var confirmClear by remember { mutableStateOf(false) }

    LaunchedEffect(state.hasStoredCredential) {
        if (state.hasStoredCredential) showImport = false
    }

    val statusColor = when (state.status) {
        AccountUiStatus.CONNECTED -> colors.success
        AccountUiStatus.STORED_UNVERIFIED,
        AccountUiStatus.VALIDATING,
        AccountUiStatus.IDENTITY_VERIFIED,
        AccountUiStatus.PROTOCOL_UNKNOWN,
        AccountUiStatus.WEB_COOKIE_UNSUPPORTED,
        AccountUiStatus.NETWORK_ERROR -> colors.warning
        AccountUiStatus.NOT_CONNECTED,
        AccountUiStatus.CLEARED -> colors.onBackgroundVariant
        else -> colors.error
    }
    val statusIcon = when (state.status) {
        AccountUiStatus.CONNECTED -> MfIconKind.CHECK
        AccountUiStatus.CREDENTIAL_REJECTED,
        AccountUiStatus.STORAGE_UNAVAILABLE,
        AccountUiStatus.STORAGE_CORRUPTED -> MfIconKind.SHIELD
        else -> MfIconKind.SETTINGS
    }
    val hasServiceLinks =
        onOpenCloud != null || onOpenQr != null || onOpenWeb != null

    BoxWithConstraints(modifier.fillMaxSize().background(colors.background)) {
        val tablet = maxWidth >= 840.dp
        val accountContentTop = maxHeight * 0.46f + statusBar + 64.dp
        val heroTitleTop = statusBar + maxHeight * 0.22f
        val chromeProgress = with(LocalDensity.current) {
            ((scrollState.value - (accountContentTop - statusBar - 70.dp).toPx()) / 32.dp.toPx()).coerceIn(0f, 1f)
        }
        com.musicfusion.ui.teak.TeakBackdropProvider(isolated = true) { backdrop ->
            Box(Modifier.fillMaxSize().testTag("account-screen")) {
                TeakBackdropSourceHost(backdrop, Modifier.fillMaxSize()) {
                HyperBackgroundGlow(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("hyper-background-glow"),
                    darkTheme = colors.isDark,
                    animated = false,
                )

                TeakPullToRefreshBox(
                    isRefreshing = state.busy,
                    onRefresh = onRefresh,
                    enabled = !state.busy,
                    indicatorTopPadding = statusBar + 54.dp,
                    modifier = Modifier.fillMaxSize().testTag("account-pull-refresh"),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState),
                    ) {
                        Spacer(Modifier.height(accountContentTop))

                        AccountOverviewCard(
                            state = state,
                            statusColor = statusColor,
                            statusIcon = statusIcon,
                        )
                        Spacer(Modifier.height(16.dp))

                        AccountSectionLabel("账号状态")
                        AccountSurfaceCard {
                            Column(Modifier.padding(horizontal = 18.dp, vertical = 6.dp)) {
                                InfoRow(
                                    "凭证字段",
                                    if (state.fieldCount == 0) "未识别" else "${state.fieldCount} 个",
                                )
                                InfoDivider()
                                InfoRow("凭证类型", state.credentialKind.displayName)
                                InfoDivider()
                                InfoRow("身份验证", state.identityStatus.displayName)
                                InfoDivider()
                                InfoRow("登录状态", state.loginStatus.displayName)
                                InfoDivider()
                                InfoRow("播放授权", state.playbackAuthorization.displayName)
                                InfoDivider()
                                InfoRow(tokenLabel, if (state.hasToken) "已识别，内容隐藏" else "未识别")
                                InfoDivider()
                                InfoRow(userIdLabel, if (state.hasUserId) "已识别，内容隐藏" else "未识别")
                                InfoDivider()
                                InfoRow("安全存储", if (state.storageReady) storageLabel else "不可用")
                                state.verifiedDisplayName?.let {
                                    InfoDivider()
                                    InfoRow("验证账号", it)
                                }
                                state.maskedUserId?.let {
                                    InfoDivider()
                                    InfoRow("账号标识", it)
                                }
                            }
                        }

                        if (hasServiceLinks) {
                            Spacer(Modifier.height(16.dp))
                            AccountSectionLabel(serviceTitle)
                            AccountSurfaceCard {
                                Column {
                                    var emitted = false
                                    if (onOpenCloud != null) {
                                        TeakActionRow(
                                            title = "我的云盘",
                                            icon = MfIconKind.MUSIC,
                                            trailing = "云端歌曲",
                                            onClick = onOpenCloud,
                                        )
                                        emitted = true
                                    }
                                    if (onOpenQr != null) {
                                        if (emitted) InfoDivider()
                                        TeakActionRow(
                                            title = "扫码登录",
                                            icon = MfIconKind.SEARCH,
                                            trailing = qrLoginSubtitle,
                                            onClick = onOpenQr,
                                        )
                                        emitted = true
                                    }
                                    if (onOpenWeb != null) {
                                        if (emitted) InfoDivider()
                                        TeakActionRow(
                                            title = webLoginTitle,
                                            icon = MfIconKind.BACK,
                                            trailing = "独立 WebView",
                                            onClick = onOpenWeb,
                                        )
                                    }
                                }
                            }
                        }

                        if (showImport || !state.hasStoredCredential) {
                            Spacer(Modifier.height(16.dp))
                            AccountSectionLabel(
                                if (state.hasStoredCredential) {
                                    "重新导入"
                                } else {
                                    "导入${clearProviderName} Cookie"
                                },
                            )
                            AccountSurfaceCard {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        text = importHint,
                                        color = colors.onBackgroundVariant,
                                        fontSize = 12.sp,
                                        lineHeight = 18.sp,
                                    )
                                    TeakSecretField(
                                        value = cookieInput,
                                        onValueChange = onCookieInputChange,
                                        visible = visible,
                                        onToggleVisible = { visible = !visible },
                                        label = cookieLabel,
                                        placeholder = cookiePlaceholder,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        TeakButton(
                                            text = if (state.hasStoredCredential) "覆盖保存" else "加密保存",
                                            onClick = onImport,
                                            enabled = !state.busy && cookieInput.isNotBlank(),
                                            modifier = Modifier.weight(1f),
                                        )
                                        TeakButton(
                                            text = "取消",
                                            onClick = { showImport = false },
                                            style = TeakButtonStyle.Tonal,
                                            enabled = state.hasStoredCredential && !state.busy,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(16.dp))
                        AccountSectionLabel("验证与清除")
                        AccountSurfaceCard {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                TeakButton(
                                    text = if (state.busy) "正在验证…" else "验证账号",
                                    onClick = onValidate,
                                    enabled = !state.busy && state.hasStoredCredential,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                if (state.hasStoredCredential && !showImport) {
                                    TeakButton(
                                        text = "重新导入 Cookie",
                                        onClick = { showImport = true },
                                        style = TeakButtonStyle.Tonal,
                                        enabled = !state.busy,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                TeakButton(
                                    text = "安全清除凭证",
                                    onClick = { confirmClear = true },
                                    style = TeakButtonStyle.Destructive,
                                    enabled = !state.busy && state.hasStoredCredential,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }

                        Spacer(Modifier.height(16.dp))
                        AccountSectionLabel("安全")
                        AccountSurfaceCard {
                            Column(Modifier.padding(18.dp)) {
                                Text(
                                    text = "安全说明",
                                    color = colors.onBackground,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = securityNote,
                                    color = colors.onBackgroundVariant,
                                    fontSize = 11.5.sp,
                                    lineHeight = 17.sp,
                                )
                            }
                        }

                        Spacer(Modifier.height(20.dp))
                        Text(
                            text = "HyperSona · 本地凭证与账号同步",
                            color = colors.onBackgroundVariant,
                            fontSize = 11.5.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                        )
                        Spacer(Modifier.height(navigationBar + 42.dp))
                    }
                }

                // Fixed hero layer mirrors the About page's scroll fade/scale.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(accountContentTop)
                        .testTag("account-hero")
                        .graphicsLayer {
                            alpha = enterAlpha.value * heroFade
                            scaleX = heroScale
                            scaleY = heroScale
                            translationY = -24.dp.toPx() * enterTranslation.value
                        },
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = heroTitleTop),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = state.providerName,
                            color = colors.onBackground,
                            fontSize = 34.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = state.verifiedDisplayName
                                ?: state.maskedUserId
                                ?: if (state.hasStoredCredential) "已登录账号" else "尚未登录",
                            color = colors.onBackgroundVariant,
                            fontSize = 18.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 28.dp),
                        )
                    }
                }

                }
                com.musicfusion.ui.teak.TeakProgressiveTopBarBackground(
                    progress = chromeProgress,
                    modifier = Modifier.fillMaxWidth().height(statusBar + 70.dp),
                )
                TeakIconPillButton(
                    icon = MfIconKind.BACK,
                    contentDescription = "返回",
                    onClick = onBack,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(start = 12.dp, top = 8.dp)
                        .testTag("account-back"),
                    tint = colors.onBackground,
                    size = 42.dp,
                    iconSize = 22.dp,
                    glass = true,
                )
                Text(
                    text = "账号",
                    color = colors.onBackground,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 15.dp)
                        .graphicsLayer {
                            alpha = collapsedTitleAlpha
                            translationY = (1f - collapsedTitleAlpha) * 7.dp.toPx()
                        },
                )
            }
        }
    }

    if (confirmClear) {
        TeakDialog(
            visible = true,
            onDismiss = { confirmClear = false },
            title = "清除${clearProviderName}凭证？",
            confirmLabel = "清除",
            onConfirm = {
                confirmClear = false
                onClear()
            },
        ) {
            Text(
                text = "这会删除本机加密保存的${clearProviderName} Cookie，并回到未连接状态，不影响${clearProviderName}云端数据。",
                color = colors.onBackgroundVariant,
                fontSize = 13.sp,
                lineHeight = 19.sp,
            )
        }
    }
}

@Composable
private fun AccountOverviewCard(
    state: AccountUiState,
    statusColor: Color,
    statusIcon: MfIconKind,
) {
    val colors = LocalTeakColors.current
    AccountSurfaceCard {
        Column(Modifier.fillMaxWidth()) {
            Text(
                text = state.providerName,
                color = colors.onBackground,
                fontSize = 24.sp,
                lineHeight = 30.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 20.dp, bottom = 13.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(TeakContinuousCornerShape(14.dp))
                        .background(statusColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    MfIcon(
                        kind = statusIcon,
                        contentDescription = null,
                        tint = statusColor,
                        size = 21.dp,
                    )
                }
                Spacer(Modifier.width(13.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = state.statusTitle,
                        color = statusColor,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    state.detail?.let {
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = it,
                            color = colors.onBackgroundVariant,
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountSectionLabel(text: String) {
    Text(
        text = text,
        color = LocalTeakColors.current.onBackgroundVariant,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(start = 26.dp, bottom = 7.dp),
    )
}

@Composable
private fun AccountSurfaceCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalTeakColors.current
    val shape = TeakContinuousCornerShape(AccountPageMetrics.CardRadius)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AccountPageMetrics.CardInset)
            .clip(shape)
            .background(colors.surfaceContainer)
            .border(
                width = 0.5.dp,
                color = colors.glassEdge.copy(alpha = 0.32f),
                shape = shape,
            ),
        content = content,
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    val colors = LocalTeakColors.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = colors.onBackgroundVariant,
            fontSize = 12.sp,
            modifier = Modifier.width(96.dp),
        )
        Text(
            text = value,
            color = colors.onBackground,
            fontSize = 13.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun InfoDivider() {
    Box(
        Modifier
            .fillMaxWidth()
            .height(0.5.dp)
            .background(LocalTeakColors.current.dividerLine),
    )
}

@Composable
private fun TeakSecretField(
    value: String,
    onValueChange: (String) -> Unit,
    visible: Boolean,
    onToggleVisible: () -> Unit,
    label: String = "API Cookie",
    placeholder: String = "粘贴包含 token、userid 的 API Cookie",
) {
    val colors = LocalTeakColors.current
    val shape = TeakContinuousCornerShape(14.dp)
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                color = colors.onBackgroundVariant,
                fontSize = 11.5.sp,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = if (visible) "隐藏" else "查看",
                color = colors.primary,
                fontSize = 12.sp,
                modifier = Modifier
                    .clip(TeakShapes.pill())
                    .clickable(onClick = onToggleVisible)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(96.dp)
                .clip(shape)
                .background(colors.surfaceContainerHigh)
                .border(0.5.dp, colors.glassEdge.copy(alpha = 0.42f), shape)
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            if (value.isBlank()) {
                Text(
                    text = placeholder,
                    color = colors.onBackgroundVariant,
                    fontSize = 12.sp,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                textStyle = TextStyle(color = colors.onBackground, fontSize = 13.sp),
                cursorBrush = SolidColor(colors.primary),
                visualTransformation = if (visible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                modifier = Modifier.fillMaxSize().testTag("account-cookie-input"),
            )
        }
    }
}
