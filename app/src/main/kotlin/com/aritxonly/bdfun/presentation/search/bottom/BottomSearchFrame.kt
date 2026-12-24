package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import com.aritxonly.teakui.interaction.blockTouches
import com.aritxonly.teakui.search.teakSearchForeground
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal data class BottomSearchTransition(
    val reveal: Float, val windowAlpha: Float, val maskAlpha: Float, val contentAlpha: Float,
)

@Composable
internal fun BottomSearchFrame(transition: BottomSearchTransition, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = transition.windowAlpha.coerceIn(0f, 1f) }
        .background(MiuixTheme.colorScheme.background.copy(alpha = transition.maskAlpha.coerceIn(0f, 1f)))) {
        Box(Modifier.matchParentSize().blockTouches(true))
        Box(Modifier.fillMaxSize().teakSearchForeground({ transition.reveal }, { transition.contentAlpha })) {
            content()
        }
    }
}
