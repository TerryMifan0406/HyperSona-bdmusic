package com.aritxonly.bdfun

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.aritxonly.bdfun.account.HyperSonaAccountStore
import com.aritxonly.bdfun.account.HyperSonaAuthBackend
import com.aritxonly.bdfun.account.HyperSonaProvider
import com.aritxonly.bdfun.account.QqAccountSnapshot
import com.aritxonly.bdfun.input.setContent
import com.aritxonly.bdfun.ui.ActivityPageOptions
import com.aritxonly.bdfun.ui.HyperSonaAboutAccount
import com.aritxonly.bdfun.ui.HyperSonaAboutPage
import com.aritxonly.bdfun.ui.TeakActivityScaffold
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import com.aritxonly.teakui.material.TeakSlotButton
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.musicfusion.auth.AuthenticationResult
import com.musicfusion.auth.QrEncoder
import com.musicfusion.auth.QrLoginSession
import com.musicfusion.auth.QrMatrix
import com.musicfusion.auth.QrRenderTarget
import com.musicfusion.core.security.QrRenderAccess
import com.musicfusion.core.security.SecretValue
import com.musicfusion.platform.kugou.KugouAccountSnapshot
import com.musicfusion.platform.kugou.KugouAccountState
import com.musicfusion.platform.kugou.KugouQrLoginCoordinator
import com.musicfusion.platform.kugou.KugouQrLoginUpdate
import com.musicfusion.platform.netease.NeteaseAccountSnapshot
import com.musicfusion.platform.netease.NeteaseAccountState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.theme.MiuixTheme

class HyperSonaAccountActivity : BdFunActivity() {
    companion object {
        const val EXTRA_PROVIDER = "account_provider"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppGraph.ensure(applicationContext)
        setContent {
            HyperSonaAccountContent(
                backend = remember { HyperSonaAuthBackend.get(applicationContext) },
                store = remember { HyperSonaAccountStore(applicationContext) },
                initialProvider = intent.getStringExtra(EXTRA_PROVIDER)?.let { name ->
                    HyperSonaProvider.values().firstOrNull { it.name == name }
                },
                onBack = ::finish,
            )
        }
    }
}

private sealed interface AccountPage {
    data class Provider(val provider: HyperSonaProvider) : AccountPage
    data class WebLogin(val provider: HyperSonaProvider) : AccountPage
    data object KugouQr : AccountPage
}

@Composable
private fun HyperSonaAccountContent(
    backend: HyperSonaAuthBackend,
    store: HyperSonaAccountStore,
    initialProvider: HyperSonaProvider?,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var page by remember(initialProvider, store) {
        mutableStateOf<AccountPage>(AccountPage.Provider(initialProvider ?: store.activeProvider()))
    }
    var kugou by remember { mutableStateOf<KugouAccountSnapshot?>(null) }
    var netease by remember { mutableStateOf<NeteaseAccountSnapshot?>(null) }
    var qq by remember { mutableStateOf<QqAccountSnapshot?>(null) }
    var refreshToken by remember { mutableStateOf(0) }

    fun refreshAccounts() {
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                Triple(backend.kugouAccount.validate(), backend.neteaseAccount.validate(), backend.qqAccount.snapshot())
            }
            kugou = result.first
            netease = result.second
            qq = result.third
            if (result.first.connected()) {
                store.saveProviderProfile(HyperSonaProvider.KUGOU, result.first.verifiedDisplayName, result.first.avatarUrl)
            } else {
                store.clearProviderProfile(HyperSonaProvider.KUGOU)
            }
            if (result.second.connected()) {
                store.saveProviderProfile(HyperSonaProvider.NETEASE, result.second.verifiedDisplayName, result.second.avatarUrl)
            } else {
                store.clearProviderProfile(HyperSonaProvider.NETEASE)
            }
            if (result.third.connected) {
                store.saveProviderProfile(HyperSonaProvider.QQ, result.third.displayName, result.third.avatarUrl)
            } else {
                store.clearProviderProfile(HyperSonaProvider.QQ)
            }
        }
    }

    LaunchedEffect(refreshToken) { refreshAccounts() }

    fun submitNeteaseWebCookie(raw: String, returnImmediately: Boolean) {
        if (returnImmediately) page = AccountPage.Provider(HyperSonaProvider.NETEASE)
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                val imported = backend.neteaseAccount.importCookie(raw)
                if (imported.state == NeteaseAccountState.STORED_UNVERIFIED) {
                    backend.neteaseAccount.validate()
                } else imported
            }
            netease = result
            if (result.connected()) {
                store.saveProviderProfile(HyperSonaProvider.NETEASE, result.verifiedDisplayName, result.avatarUrl)
            } else {
                store.clearProviderProfile(HyperSonaProvider.NETEASE)
            }
            refreshToken++
            page = AccountPage.Provider(HyperSonaProvider.NETEASE)
        }
    }

    fun submitQqWebCookie(raw: String, returnImmediately: Boolean) {
        if (returnImmediately) page = AccountPage.Provider(HyperSonaProvider.QQ)
        scope.launch {
            val result = withContext(Dispatchers.IO) { backend.qqAccount.importCookie(raw) }
            qq = result
            if (result.connected) {
                store.saveProviderProfile(HyperSonaProvider.QQ, result.displayName, result.avatarUrl)
            } else {
                store.clearProviderProfile(HyperSonaProvider.QQ)
            }
            refreshToken++
            page = AccountPage.Provider(HyperSonaProvider.QQ)
        }
    }

    val title = when (val current = page) {
        is AccountPage.Provider -> current.provider.label()
        is AccountPage.WebLogin -> "${current.provider.label()}登录"
        AccountPage.KugouQr -> "酷狗音乐登录"
    }

    fun closePage() {
        when (val current = page) {
            is AccountPage.WebLogin -> {
                // 离开网页登录页时先读取已写入的 Cookie：网易/QQ 登录页可能是 SPA 或
                // 通过 AJAX 完成，onPageFinished 不一定再次触发，首次返回不能丢登录态。
                val raw = readWebLoginCookie(current.provider)
                if (hasWebLoginCookie(current.provider, raw)) {
                    runCatching { CookieManager.getInstance().flush() }
                    if (current.provider == HyperSonaProvider.NETEASE) {
                        submitNeteaseWebCookie(raw, returnImmediately = true)
                    } else {
                        submitQqWebCookie(raw, returnImmediately = true)
                    }
                } else {
                    page = AccountPage.Provider(current.provider)
                }
            }
            AccountPage.KugouQr -> page = AccountPage.Provider(HyperSonaProvider.KUGOU)
            is AccountPage.Provider -> onBack()
        }
    }

    TeakActivityScaffold(
        settings = AppGraph.settings,
        onBack = ::closePage,
        options = ActivityPageOptions(title = title, titleAlwaysVisible = true),
    ) {
        when (val current = page) {
            is AccountPage.Provider -> ProviderAccountPage(
                current.provider, kugou, netease, qq,
                onLogin = { page = if (current.provider == HyperSonaProvider.KUGOU) AccountPage.KugouQr else AccountPage.WebLogin(current.provider) },
                onImport = { raw ->
                    scope.launch {
                        val kugouResult = withContext(Dispatchers.IO) {
                            when (current.provider) {
                                HyperSonaProvider.KUGOU -> {
                                    val imported = backend.kugouAccount.importCookie(raw)
                                    if (imported.state == KugouAccountState.STORED_UNVERIFIED) backend.kugouAccount.validate() else imported
                                }
                                HyperSonaProvider.NETEASE -> backend.neteaseAccount.importCookie(raw)
                                HyperSonaProvider.QQ -> backend.qqAccount.importCookie(raw)
                            }
                        }
                        if (current.provider == HyperSonaProvider.KUGOU) kugou = kugouResult as KugouAccountSnapshot
                        refreshToken++
                    }
                },
                onClear = {
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            when (current.provider) {
                                HyperSonaProvider.KUGOU -> backend.kugouAccount.clear()
                                HyperSonaProvider.NETEASE -> backend.neteaseAccount.clear()
                                HyperSonaProvider.QQ -> backend.qqAccount.clear()
                            }
                            store.clearProviderProfile(current.provider)
                        }
                        if (current.provider == HyperSonaProvider.QQ || current.provider == HyperSonaProvider.NETEASE) {
                            // 只删应用凭据不会清掉 WebView 里的 Cookie/localStorage，
                            // 导致再次点「网页登录」时直接恢复到旧账号。
                            clearWebLoginSession()
                        }
                        refreshToken++
                    }
                },
            )
            is AccountPage.WebLogin -> HyperSonaWebLoginPage(
                provider = current.provider,
                onClose = ::closePage,
                onCookieAcquired = { cookie -> submitNeteaseWebCookie(cookie, returnImmediately = false) },
                onQqCookieAcquired = { cookie -> submitQqWebCookie(cookie, returnImmediately = false) },
            )
            AccountPage.KugouQr -> {
                val encoder = remember { ZxingQrEncoder() }
                val coordinator = remember(encoder) { backend.newKugouQrLogin(encoder) }
                KugouQrLoginPage(
                    coordinator = coordinator,
                    encoder = encoder,
                    onClose = { page = AccountPage.Provider(HyperSonaProvider.KUGOU) },
                    onLoggedIn = { refreshToken++ },
                )
            }
        }
    }
}

@Composable
private fun ProviderAccountPage(
    provider: HyperSonaProvider,
    kugou: KugouAccountSnapshot?,
    netease: NeteaseAccountSnapshot?,
    qq: QqAccountSnapshot?,
    onLogin: () -> Unit,
    onImport: (String) -> Unit,
    onClear: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + TeakChromeDefaults.TopBarHeight
    var cookie by remember(provider) { mutableStateOf("") }
    val status = when (provider) {
        HyperSonaProvider.KUGOU -> kugou?.detail ?: kugou?.state?.label() ?: "未登录"
        HyperSonaProvider.NETEASE -> netease?.detail ?: netease?.state?.label() ?: "未登录"
        HyperSonaProvider.QQ -> qq?.detail ?: if (qq?.connected == true) "QQ 音乐登录态有效" else "未登录"
    }
    Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = topInset + 10.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.surfaceContainer).padding(16.dp)) {
            Text(status, color = colors.onBackground, fontSize = 15.sp, fontWeight = FontWeight.Medium, lineHeight = 21.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(14.dp))
            TeakSlotButton(onClick = onLogin, modifier = Modifier.fillMaxWidth()) { Text(if (provider == HyperSonaProvider.KUGOU) "酷狗二维码登录" else "网页登录") }
            Spacer(Modifier.height(8.dp))
            TeakSlotButton(onClick = onClear, modifier = Modifier.fillMaxWidth()) { Text("清除登录态") }
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.surfaceContainer).padding(16.dp)) {
            Text("导入 Cookie", color = colors.onBackground, fontSize = 16.sp)
            Spacer(Modifier.height(8.dp))
            BasicTextField(value = cookie, onValueChange = { cookie = it }, singleLine = false,
                textStyle = androidx.compose.ui.text.TextStyle(color = colors.onBackground, fontSize = 12.sp), cursorBrush = SolidColor(colors.primary),
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.surfaceContainerHigh).padding(12.dp))
            Spacer(Modifier.height(8.dp))
            TeakSlotButton(onClick = { onImport(cookie); cookie = "" }, enabled = cookie.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("保存并验证") }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun HyperSonaWebLoginPage(
    provider: HyperSonaProvider,
    onClose: () -> Unit,
    onCookieAcquired: (String) -> Unit,
    onQqCookieAcquired: (String) -> Unit,
) {
    val context = LocalContext.current
    val isQq = provider == HyperSonaProvider.QQ
    val loginUrl = if (isQq) "https://y.qq.com/n/ryqq/profile" else "https://music.163.com/m/login"
    val loginHost = if (isQq) "y.qq.com" else "music.163.com"
    var status by remember { mutableStateOf("请在网页中完成${provider.label()}登录") }
    var loading by remember { mutableStateOf(true) }
    var browser by remember { mutableStateOf<WebView?>(null) }
    var acquired by remember { mutableStateOf(false) }

    fun readCookie(raw: String = readWebLoginCookie(provider)) {
        if (!hasWebLoginCookie(provider, raw)) {
            status = "尚未检测到登录凭证"
        } else if (acquired) {
            status = "登录态已提交，正在验证…"
        } else {
            acquired = true
            status = "已读取登录态，正在保存…"
            // Flush only once when a valid session is actually taken; polling must stay
            // read-only, otherwise repeated CookieManager.flush() flashes the WebView on
            // some MediaTek/Dimensity devices.
            runCatching { CookieManager.getInstance().flush() }
            if (isQq) onQqCookieAcquired(raw) else onCookieAcquired(raw)
        }
    }

    LaunchedEffect(provider) {
        // 网易 H5 登录常通过 AJAX/hash 路由完成，不一定会触发新的 onPageFinished；
        // 轮询只读内存中的 Cookie，不调用 flush，避免在部分天玑设备上反复刷新 WebView 画面。
        while (isActive && !acquired) {
            delay(700)
            val raw = readWebLoginCookie(provider)
            if (hasWebLoginCookie(provider, raw)) {
                readCookie(raw)
                break
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { browser?.stopLoading(); browser?.loadUrl("about:blank"); browser?.destroy() }
    }
    BackHandler { onClose() }

    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + TeakChromeDefaults.TopBarHeight
    Column(Modifier.fillMaxSize().navigationBarsPadding().padding(top = topInset)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(status, color = MiuixTheme.colorScheme.onBackgroundVariant, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            TeakSlotButton(onClick = { readCookie() }, enabled = !loading) { Text("读取登录态") }
        }
        if (loading) Box(Modifier.fillMaxWidth().height(2.dp).background(MiuixTheme.colorScheme.primary.copy(alpha = 0.35f)))
        AndroidView(factory = {
            WebView(context).apply {
                browser = this
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                setBackgroundColor(Color.WHITE)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                settings.userAgentString = if (isQq) "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/140.0.0.0 Safari/537.36" else "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 Chrome/140.0.0.0 Mobile Safari/537.36"
                if (isQq) {
                    // QQ 网页登录是桌面布局：默认按整页概览缩放并缩到最小，避免只露出左上角。
                    settings.useWideViewPort = true
                    settings.loadWithOverviewMode = true
                    settings.setSupportZoom(true)
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                }
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = request.url.scheme != "https"
                    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) { loading = true }
                    override fun onPageFinished(view: WebView, url: String?) {
                        loading = false
                        if (isQq) {
                            view.post { repeat(12) { view.zoomOut() } }
                        }
                        if (!acquired && url != null && android.net.Uri.parse(url).host == loginHost) {
                            val cookie = readWebLoginCookie(provider)
                            if (hasWebLoginCookie(provider, cookie)) readCookie(cookie)
                        }
                    }
                    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) { if (request.isForMainFrame) { loading = false; status = "网页加载失败，请重试" } }
                    override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: android.net.http.SslError) { handler.cancel(); loading = false; status = "安全连接失败" }
                }
                loadUrl(loginUrl)
            }
        }, modifier = Modifier.fillMaxSize())
    }
}

@Composable
private fun KugouQrLoginPage(
    coordinator: KugouQrLoginCoordinator,
    encoder: ZxingQrEncoder,
    onClose: () -> Unit,
    onLoggedIn: () -> Unit,
) {
    var attempt by remember { mutableStateOf(0) }
    var status by remember { mutableStateOf("正在申请二维码…") }
    var image by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    var session by remember { mutableStateOf<QrLoginSession?>(null) }
    var finished by remember { mutableStateOf(false) }
    BackHandler { session?.let(coordinator::cancel); onClose() }
    DisposableEffect(Unit) { onDispose { session?.let(coordinator::cancel) } }
    LaunchedEffect(attempt) {
        session?.let(coordinator::cancel)
        status = "正在申请二维码…"
        image = null
        finished = false
        val target = object : QrRenderTarget { override fun render(matrix: QrMatrix) { image = encoder.bitmap?.asImageBitmap() } }
        val started = withContext(Dispatchers.IO) { coordinator.start() }
        val active = (started as? AuthenticationResult.QrSessionStarted)?.session
        if (active == null) { status = "申请二维码失败"; finished = true; return@LaunchedEffect }
        session = active
        active.renderTo(target)
        status = "请用酷狗 App 扫码"
        while (isActive) {
            delay(2_000L)
            when (val update = withContext(Dispatchers.IO) { coordinator.poll(active) }) {
                KugouQrLoginUpdate.WaitingForScan -> status = "等待扫码…"
                KugouQrLoginUpdate.ScannedWaitingConfirmation -> status = "已扫码，请在手机上确认"
                is KugouQrLoginUpdate.Confirmed -> { status = "登录成功"; finished = true; onLoggedIn(); break }
                KugouQrLoginUpdate.Expired -> { status = "二维码已过期，请刷新"; finished = true; break }
                is KugouQrLoginUpdate.Network -> status = "网络异常，继续重试…"
                is KugouQrLoginUpdate.Failed -> { status = "登录失败"; finished = true; break }
                KugouQrLoginUpdate.Closed -> break
            }
        }
    }

    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + TeakChromeDefaults.TopBarHeight
    Column(Modifier.fillMaxSize().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = topInset + 12.dp, bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(MiuixTheme.colorScheme.surfaceContainer).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val bitmap = image
            if (bitmap != null) Image(bitmap, "酷狗登录二维码", Modifier.size(260.dp), contentScale = ContentScale.Fit)
            else Box(Modifier.size(260.dp), contentAlignment = Alignment.Center) { Text(if (finished) "二维码不可用" else "正在申请二维码…", color = MiuixTheme.colorScheme.onBackgroundVariant) }
            Spacer(Modifier.height(14.dp))
            Text(status, color = MiuixTheme.colorScheme.onBackgroundVariant, fontSize = 13.sp)
        }
        Spacer(Modifier.height(16.dp))
        TeakSlotButton(onClick = { attempt++ }, modifier = Modifier.fillMaxWidth()) { Text("刷新二维码") }
        Spacer(Modifier.height(8.dp))
        TeakSlotButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("关闭") }
    }
}

private class ZxingQrEncoder(private val sizePx: Int = 640) : QrEncoder {
    var bitmap: Bitmap? = null
        private set

    override fun encode(qrContent: SecretValue): QrMatrix {
        bitmap = QrRenderAccess.withUtf8(qrContent) { content ->
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, mapOf(EncodeHintType.MARGIN to 1))
            val pixels = IntArray(sizePx * sizePx)
            for (y in 0 until sizePx) for (x in 0 until sizePx) pixels[y * sizePx + x] = if (matrix[x, y]) Color.BLACK else Color.WHITE
            Bitmap.createBitmap(pixels, sizePx, sizePx, Bitmap.Config.ARGB_8888)
        }
        return QrMatrix.of(sizePx)
    }
}

private const val NETEASE_WEB_COOKIE_URL = "https://music.163.com"
private const val QQ_WEB_COOKIE_URL = "https://y.qq.com"

private fun clearWebLoginSession() {
    runCatching {
        val manager = CookieManager.getInstance()
        // 只有登录页使用 WebView，清空全部 Cookie 才能覆盖 .music.163.com/.qq.com 等域下
        // 的 HttpOnly 会话及第三方 Cookie；仅给几个已知名字写 Max-Age=0 会漏掉它们。
        manager.removeAllCookies { manager.flush() }
        manager.removeSessionCookies { manager.flush() }
        manager.flush()
        WebStorage.getInstance().deleteAllData()
    }
}

// Keep the host-scoped Cookie string intact. Cross-host flattening can silently
// replace a QQ session cookie with a stale same-name value.
private fun readWebLoginCookie(provider: HyperSonaProvider): String {
    val manager = CookieManager.getInstance()
    val url = if (provider == HyperSonaProvider.QQ) QQ_WEB_COOKIE_URL else NETEASE_WEB_COOKIE_URL
    // Never flush here: read-only polling runs every few hundred ms while the WebView is visible.
    return manager.getCookie(url).orEmpty()
}

private fun hasWebLoginCookie(provider: HyperSonaProvider, raw: String): Boolean =
    if (provider == HyperSonaProvider.QQ) {
        com.aritxonly.bdfun.account.QqMusicAccountService.hasLogin(raw)
    } else {
        raw.contains("MUSIC_U=")
    }

private fun HyperSonaProvider.label(): String = when (this) {
    HyperSonaProvider.KUGOU -> "酷狗音乐"
    HyperSonaProvider.NETEASE -> "网易云音乐"
    HyperSonaProvider.QQ -> "QQ音乐"
}

private fun HyperSonaProvider.glyph(): String = when (this) {
    HyperSonaProvider.KUGOU -> "K"
    HyperSonaProvider.NETEASE -> "网"
    HyperSonaProvider.QQ -> "Q"
}

private fun HyperSonaProvider.color(): androidx.compose.ui.graphics.Color = when (this) {
    HyperSonaProvider.KUGOU -> androidx.compose.ui.graphics.Color(0xFF19A7FF)
    HyperSonaProvider.NETEASE -> androidx.compose.ui.graphics.Color(0xFFE63B45)
    HyperSonaProvider.QQ -> androidx.compose.ui.graphics.Color(0xFF1DBA72)
}

private fun KugouAccountSnapshot.connected(): Boolean = state == KugouAccountState.CONNECTED || state == KugouAccountState.IDENTITY_VERIFIED
private fun NeteaseAccountSnapshot.connected(): Boolean = state == NeteaseAccountState.CONNECTED
private fun KugouAccountState.label(): String = when (this) {
    KugouAccountState.CONNECTED -> "已登录"
    KugouAccountState.IDENTITY_VERIFIED -> "身份已确认，正在验证登录态"
    KugouAccountState.STORED_UNVERIFIED -> "已保存，待验证"
    KugouAccountState.NOT_CONNECTED, KugouAccountState.CLEARED -> "未登录"
    else -> name
}
private fun NeteaseAccountState.label(): String = when (this) {
    NeteaseAccountState.CONNECTED -> "已登录"
    NeteaseAccountState.STORED_UNVERIFIED -> "已保存，待验证"
    NeteaseAccountState.NOT_CONNECTED, NeteaseAccountState.CLEARED -> "未登录"
    else -> name
}
