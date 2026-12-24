package com.aritxonly.bdfun.ui

import androidx.compose.runtime.staticCompositionLocalOf

val LocalOpenVideoStack = staticCompositionLocalOf<(() -> Unit)?> { null }
