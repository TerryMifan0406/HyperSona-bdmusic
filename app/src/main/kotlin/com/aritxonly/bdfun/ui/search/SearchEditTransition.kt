package com.aritxonly.bdfun.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.aritxonly.teakui.search.TeakSearchTransitionDefaults
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

internal class SearchEditTransition {
    val progress = Animatable(0f)
    val alpha = Animatable(1f)
    val blur = Animatable(0f)
    val foregroundAlpha = Animatable(0f)
    var editing by mutableStateOf(false)
        private set
    var running by mutableStateOf(false)
        private set
    private var job: Job? = null

    fun move(scope: CoroutineScope, toEditor: Boolean, animate: Boolean) {
        job?.cancel()
        editing = toEditor
        running = animate
        job = scope.launch {
            if (animate) {
                coroutineScope {
                    launch { progress.animateTo(if (toEditor) 1f else 0f, TeakSearchTransitionDefaults.spec()) }
                    launch { alpha.animateTo(if (toEditor) 0f else 1f, tween(TeakSearchTransitionDefaults.UnderlayAlphaMs, easing = LinearEasing)) }
                    launch { blur.animateTo(if (toEditor) 1f else 0f, tween(TeakSearchTransitionDefaults.UnderlayBlurMs, easing = LinearEasing)) }
                    launch {
                        foregroundAlpha.animateTo(
                            if (toEditor) 1f else 0f,
                            TeakSearchTransitionDefaults.contentFadeSpec(entering = toEditor),
                        )
                    }
                }
            } else {
                progress.snapTo(if (toEditor) 1f else 0f)
                alpha.snapTo(if (toEditor) 0f else 1f)
                blur.snapTo(if (toEditor) 1f else 0f)
                foregroundAlpha.snapTo(if (toEditor) 1f else 0f)
            }
            running = false
        }
    }
}

internal val LocalSearchEditTransition = staticCompositionLocalOf<SearchEditTransition?> { null }
