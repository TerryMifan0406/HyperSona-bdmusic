package com.aritxonly.bdfun.feature.home.presentation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

@Composable
fun NativeRefreshToTopEffect(
    request: Int,
    isBusy: () -> Boolean,
    scrollToTop: suspend () -> Unit,
    refresh: suspend () -> Unit,
) {
    var handled by remember { mutableIntStateOf(request) }
    LaunchedEffect(request) {
        if (request == handled) return@LaunchedEffect
        handled = request
        if (isBusy()) return@LaunchedEffect
        scrollToTop()
        refresh()
    }
}
