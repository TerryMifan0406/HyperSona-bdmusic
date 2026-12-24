package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ComposerImeDismissEffect(editing: Boolean, auxiliary: Boolean, dismiss: () -> Unit) {
    val density = LocalDensity.current
    val docked = WindowInsets.ime.getBottom(density) > WindowInsets.navigationBars.getBottom(density)
    val reportedVisible = WindowInsets.isImeVisible
    val onDismiss by rememberUpdatedState(dismiss)
    var wasDocked by remember { mutableStateOf(docked) }
    var hadDockedHeight by remember { mutableStateOf(docked) }
    var wasReportedVisible by remember { mutableStateOf(reportedVisible) }
    LaunchedEffect(docked, reportedVisible, editing, auxiliary) {
        // 部分系统会在键盘已经滑完后才更新可见性，浮动键盘则从一开始就没有底部高度。
        val floatingClosed = !hadDockedHeight && wasReportedVisible && !reportedVisible
        val closed = !docked && (wasDocked || floatingClosed)
        wasDocked = docked
        hadDockedHeight = docked || (reportedVisible && hadDockedHeight)
        wasReportedVisible = reportedVisible
        if (closed && editing && !auxiliary) onDismiss()
    }
}
