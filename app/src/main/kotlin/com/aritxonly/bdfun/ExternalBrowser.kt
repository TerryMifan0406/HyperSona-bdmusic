package com.aritxonly.bdfun

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent

/** 除登录页外，所有网页链接都交给外部浏览器；只允许登录界面使用 WebView。 */
internal fun openInAppWebPage(context: Context, url: String) {
    val uri = Uri.parse(url)
    if (!uri.isWebPage()) return
    if (openDefaultBrowserTab(context, uri)) return
    openExternalBrowser(context, uri)
}

private fun openDefaultBrowserTab(context: Context, uri: Uri): Boolean {
    // Resolve a generic HTTPS URL, not the target: domain-specific apps must not replace
    // the user's browser, and the system resolver itself is not a browser.
    val probe = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com/"))
        .addCategory(Intent.CATEGORY_BROWSABLE)
    val resolved = context.packageManager.resolveActivity(probe, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)
        ?.activityInfo ?: return false
    val browser = resolved.packageName
    if (browser == "android" || browser == context.packageName) return false
    val supportsTabs = runCatching {
        CustomTabsClient.getPackageName(context, listOf(browser), true) == browser
    }.getOrDefault(false)
    if (!supportsTabs) return false
    return runCatching {
        val tab = CustomTabsIntent.Builder().build()
        tab.intent.setPackage(browser)
        if (context !is android.app.Activity) tab.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        tab.launchUrl(context, uri)
    }.isSuccess
}

private fun openExternalBrowser(context: Context, uri: Uri) {
    val intent = Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)
    if (context !is android.app.Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
}

private fun Uri.isWebPage(): Boolean = when (scheme?.lowercase()) {
    "http", "https" -> !host.isNullOrBlank()
    else -> false
}
