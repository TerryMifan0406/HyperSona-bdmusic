package com.aritxonly.bdfun.input

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent as activitySetContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import com.aritxonly.teakui.interaction.teakBlankTap

/** 未被控件处理的短按才收起键盘，滚动及控件本身的点击继续由原目标处理。 */
@OptIn(ExperimentalLayoutApi::class)
internal fun ComponentActivity.setContent(content: @Composable () -> Unit) {
    activitySetContent {
        val visible = WindowInsets.isImeVisible
        val registry = remember { ContentDismissRegistry() }
        val hasHandler = registry.handlers.isNotEmpty()
        val focus = LocalFocusManager.current
        val keyboard = LocalSoftwareKeyboardController.current
        CompositionLocalProvider(LocalContentDismiss provides registry) {
            Box(Modifier.fillMaxSize().teakBlankTap(visible || hasHandler) {
                val handler = registry.handlers.lastOrNull()
                if (handler != null) handler() else {
                    focus.clearFocus()
                    keyboard?.hide()
                }
            }) { content() }
        }
    }
}
