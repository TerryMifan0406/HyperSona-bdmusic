package com.musicfusion.ui.teak

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable

@Composable
actual fun TeakBackHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled && LocalTeakNavigationActive.current, onBack)
}
