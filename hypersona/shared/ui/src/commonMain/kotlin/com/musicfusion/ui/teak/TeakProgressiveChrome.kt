package com.musicfusion.ui.teak

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer

/**
 * Spatially progressive backdrop blur. The top bar keeps a low-intensity
 * material at rest and strengthens it as the page scrolls.
 */
@Composable
fun TeakProgressiveTopBarBackground(
    progress: Float,
    modifier: Modifier = Modifier,
    colors: TeakColors = LocalTeakColors.current,
    blurFadeStart: Float = 0.60f,
    topTintAlpha: Float = 0.76f,
    overlayEndFraction: Float = 0.80f,
) {
    val scrollProgress = progress.coerceIn(0f, 1f)
    val restingAlpha = 0.42f
    val shown = restingAlpha + (1f - restingAlpha) * scrollProgress
    val backdrop = LocalTeakBackdrop.current
    val sampling = backdrop?.isSupported == true && !LocalTeakBackdropSamplingDisabled.current
    val material = if (sampling) {
        Modifier.teakProgressiveBlur(backdrop)
    } else Modifier
    Box(modifier.testTag("teak-progressive-chrome").graphicsLayer { alpha = shown }.then(material)) {
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to colors.background.copy(
                            alpha = if (sampling) {
                                topTintAlpha * (0.28f + scrollProgress * 0.22f)
                            } else {
                                topTintAlpha * (0.72f + scrollProgress * 0.16f)
                            },
                        ),
                        blurFadeStart to colors.background.copy(
                            alpha = if (sampling) {
                                0.12f + scrollProgress * 0.18f
                            } else {
                                0.62f + scrollProgress * 0.10f
                            },
                        ),
                        overlayEndFraction to Color.Transparent,
                        1f to Color.Transparent,
                    ),
                ),
        )
    }
}
