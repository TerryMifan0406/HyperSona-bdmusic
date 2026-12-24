package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 遮罩透明度直接读取系统 IME 动画进度，收起期间保留到键盘完全退出。 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun BoxScope.CommentEditorScrim(editing: Boolean, auxiliary: Boolean = false, dismiss: () -> Unit) {
    val density = LocalDensity.current
    val nav = WindowInsets.navigationBars.getBottom(density)
    val current = (WindowInsets.ime.getBottom(density) - nav).coerceAtLeast(0)
    val target = (WindowInsets.imeAnimationTarget.getBottom(density) - nav).coerceAtLeast(0)
    var keyboardHeight by remember { mutableIntStateOf(1) }
    var wasEditing by remember { mutableStateOf(false) }
    var holdingAuxiliary by remember { mutableStateOf(false) }
    var sawDockedIme by remember { mutableStateOf(false) }
    var standalone by remember { mutableStateOf(false) }
    val hasInsets = current > 0 || target > 0
    LaunchedEffect(editing, hasInsets, auxiliary) {
        // 给键盘一小段时间提交目标 inset；硬件键盘或浮动键盘没有底部 inset，仍需要压暗。
        if (editing && !hasInsets && !auxiliary && !sawDockedIme) {
            delay(120)
            standalone = true
        }
    }
    SideEffect {
        if (editing) wasEditing = true else if (current == 0) wasEditing = false
        if (editing && current > 0) sawDockedIme = true else if (!editing) sawDockedIme = false
        if (!editing || (sawDockedIme && target == 0) || (target > 0 && current >= target)) standalone = false
        when {
            !editing -> holdingAuxiliary = false
            auxiliary -> holdingAuxiliary = true
            target > 0 && current >= target -> holdingAuxiliary = false
        }
        if (editing && target > 0) keyboardHeight = target
    }
    if (editing || (wasEditing && current > 0)) {
        // 普通返回按当前 inset 淡出；表情和无底部键盘的编辑沿用完整遮罩。
        val progress = if (editing && (holdingAuxiliary || auxiliary || standalone)) 1f
            else (current.toFloat() / (target.takeIf { it > 0 } ?: keyboardHeight)).coerceIn(0f, 1f)
        val dim = MiuixTheme.colorScheme.windowDimming
        Box(Modifier.matchParentSize().background(dim.copy(alpha = dim.alpha * progress))
            .clickable(interactionSource = null, indication = null, onClick = dismiss))
    }
}
