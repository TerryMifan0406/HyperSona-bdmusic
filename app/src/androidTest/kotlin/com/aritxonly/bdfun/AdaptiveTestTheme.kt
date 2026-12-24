package com.aritxonly.bdfun

import android.app.Activity
import android.view.ViewGroup
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberCompositionContext
import androidx.compose.ui.platform.ComposeView
import com.aritxonly.teakui.LocalTeakThemeMode
import com.aritxonly.teakui.ThemeMode

/** 给真实窗口的原组合提供设备模式，不复制 App 的入口，也不引入发布版测试开关。 */
internal fun injectShellTestTheme(activity: Activity, mode: String) {
    val content = activity.findViewById<ViewGroup>(android.R.id.content)
    val host = (0 until content.childCount).map(content::getChildAt).filterIsInstance<ComposeView>().single()
    val provider = ComposeView(activity)
    provider.setContent {
        val theme = when (mode) {
            "color" -> ThemeMode.Color
            "origin" -> ThemeMode.Origin
            else -> ThemeMode.Hyper
        }
        CompositionLocalProvider(LocalTeakThemeMode provides theme) {
            val context = rememberCompositionContext()
            SideEffect { host.setParentCompositionContext(context) }
        }
    }
    content.addView(provider, ViewGroup.LayoutParams(0, 0))
}
