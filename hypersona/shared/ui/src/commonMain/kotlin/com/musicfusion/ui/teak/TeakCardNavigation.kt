package com.musicfusion.ui.teak

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private const val CardTravelMillis = 380
private const val CardSpringDamping = 0.97f
private const val CardSpringStiffness = 247f

private class CardNavigationContext(
    val sharedScope: SharedTransitionScope,
    val visibilityScope: AnimatedVisibilityScope,
    val expansion: State<Float>,
)

private val LocalCardNavigation = compositionLocalOf<CardNavigationContext?> { null }

/**
 * Tags the actual clickable card, so its measured bounds become the origin and
 * return destination. Outside a navigation host this is an ordinary modifier.
 */
@Composable
fun Modifier.teakSharedCard(key: String, corner: Dp = 24.dp): Modifier {
    val context = LocalCardNavigation.current ?: return this
    val shape = remember(corner, context.expansion) {
        object : Shape {
            override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
                TeakContinuousCornerShape(corner * (1f - context.expansion.value.coerceIn(0f, 1f)))
                    .createOutline(size, layoutDirection, density)
        }
    }
    return with(context.sharedScope) {
        this@teakSharedCard.sharedBounds(
            sharedContentState = rememberSharedContentState(key),
            animatedVisibilityScope = context.visibilityScope,
            boundsTransform = { _, _ ->
                spring(dampingRatio = CardSpringDamping, stiffness = CardSpringStiffness)
            },
            enter = fadeIn(tween(240)),
            exit = fadeOut(tween(240)),
            resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(
                contentScale = ContentScale.FillWidth,
                alignment = Alignment.TopCenter,
            ),
            clipInOverlayDuringTransition = OverlayClip(shape),
        ).clip(shape)
    }
}

/** A reversible card-to-page transition; the home stays behind the moving card. */
@Composable
fun <T> TeakCardNavigationHost(
    targetState: T,
    contentKey: (T) -> String,
    modifier: Modifier = Modifier,
    rootKey: String = "home",
    content: @Composable (T) -> Unit,
) {
    val colors = LocalTeakColors.current
    val active = LocalTeakNavigationActive.current
    SharedTransitionLayout(modifier.fillMaxSize()) {
        val sharedScope = this
        val navigation = updateTransition(targetState, label = "teak_card_navigation")
        val expansion = navigation.animateFloat(
            transitionSpec = {
                spring(dampingRatio = CardSpringDamping, stiffness = CardSpringStiffness)
            },
            label = "teak_card_corner_progress",
        ) { if (contentKey(it) == rootKey) 0f else 1f }

        navigation.AnimatedContent(
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                // Keep the page planes stationary. Only the matched card moves.
                (fadeIn(tween(CardTravelMillis), initialAlpha = 1f) togetherWith
                    fadeOut(tween(CardTravelMillis), targetAlpha = 1f))
                    .using(SizeTransform(clip = false))
            },
            contentKey = contentKey,
        ) { destination ->
            val visibilityScope = this
            val isRoot = contentKey(destination) == rootKey
            val depth = transition.animateFloat(
                transitionSpec = {
                    spring(dampingRatio = CardSpringDamping, stiffness = CardSpringStiffness)
                },
                label = "teak_card_background_depth",
            ) { if (it == EnterExitState.Visible) 0f else 1f }
            CompositionLocalProvider(
                LocalCardNavigation provides CardNavigationContext(sharedScope, visibilityScope, expansion),
                LocalTeakNavigationActive provides (active && contentKey(destination) == contentKey(targetState)),
            ) {
                val pageModifier = if (isRoot) {
                    Modifier.graphicsLayer {
                        scaleX = 1f - depth.value * 0.018f
                        scaleY = 1f - depth.value * 0.018f
                    }
                } else {
                    Modifier.teakSharedCard(
                        key = contentKey(destination),
                        corner = if (contentKey(destination).startsWith("playlist:")) 16.dp else 24.dp,
                    )
                }
                Box(Modifier.fillMaxSize().then(pageModifier)
                    .testTag(if (isRoot) "teak-card-root" else "teak-card-detail")
                    .background(colors.background)) {
                    content(destination)
                }
            }
        }
    }
}
