package com.aritxonly.bdfun.input

import androidx.compose.runtime.*

internal class ContentDismissRegistry {
    val handlers = mutableStateListOf<() -> Unit>()
}

internal val LocalContentDismiss = staticCompositionLocalOf<ContentDismissRegistry?> { null }

@Composable
internal fun DismissOnBlank(enabled: Boolean, onDismiss: () -> Unit) {
    val registry = LocalContentDismiss.current
    val current by rememberUpdatedState(onDismiss)
    DisposableEffect(registry, enabled) {
        val handler: () -> Unit = { current() }
        if (enabled) registry?.handlers?.add(handler)
        onDispose { registry?.handlers?.remove(handler) }
    }
}
