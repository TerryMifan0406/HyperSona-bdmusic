package com.aritxonly.bdfun.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import kotlin.math.sin

val LocalCollectionPlaying = staticCompositionLocalOf<State<Boolean>?> { null }

@Composable
internal fun CollectionPulse(color: Color, playing: Boolean = LocalCollectionPlaying.current?.value == true) {
    val phase = remember { Animatable(0f) }
    LaunchedEffect(playing) {
        if (playing) phase.animateTo(phase.value + 1f, infiniteRepeatable(tween(950, easing = LinearEasing)))
    }
    Canvas(Modifier.size(14.dp)) {
        repeat(3) { i ->
            val x = size.width * (i + 1) / 4
            val half = size.height * (0.26f + 0.15f * sin((phase.value - i / 3f) * 6.283185f + 1.57f))
            drawLine(color, Offset(x, center.y - half), Offset(x, center.y + half), 1.7.dp.toPx(), StrokeCap.Round)
        }
    }
}
