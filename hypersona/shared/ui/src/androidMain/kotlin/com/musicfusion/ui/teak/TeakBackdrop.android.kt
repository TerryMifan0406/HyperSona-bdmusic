package com.musicfusion.ui.teak

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.ProgressiveBlur
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.noiseDither
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.runtimeShaderEffect
import top.yukonga.miuix.kmp.blur.textureBlurEffect
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import kotlin.math.min

actual class TeakBackdropHandle internal constructor(
    internal val backdrop: Any?,
) {
    actual val isSupported: Boolean get() = backdrop is LayerBackdrop
}

@Composable
actual fun rememberTeakBackdropHandle(): TeakBackdropHandle {
    TeakGlassRuntimeDiagnostics.apiSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        return remember { TeakBackdropHandle(null) }
    }
    val layer = rememberLayerBackdrop()
    TeakGlassRuntimeDiagnostics.backdropCreated = true
    TeakGlassRuntimeDiagnostics.backdropSupported = layer != null
    return remember(layer) { TeakBackdropHandle(layer) }
}

actual fun Modifier.teakBackdropSource(backdrop: TeakBackdropHandle): Modifier {
    val layer = backdrop.backdrop as? LayerBackdrop ?: return this
    TeakGlassRuntimeDiagnostics.sourceAttached = true
    return layerBackdrop(layer)
}

@Composable
actual fun Modifier.teakProgressiveBlur(backdrop: TeakBackdropHandle): Modifier {
    val layer = backdrop.backdrop as? LayerBackdrop ?: return this
    TeakGlassRuntimeDiagnostics.blurEntered = true
    val blurPx = with(LocalDensity.current) { 24.dp.toPx() }
    return drawBackdrop(
        backdrop = layer,
        shape = { androidx.compose.ui.graphics.RectangleShape },
        effects = {
            padding = blurPx * 2.5f
            textureBlurEffect(blurPx, blurPx)
        },
        progressiveGradient = ProgressiveBlur.Companion.Top,
    )
}

@Composable
actual fun Modifier.teakTextureBlur(
    backdrop: TeakBackdropHandle,
    shape: Shape,
    colors: TeakColors,
    blurRadius: Dp,
    glassRadius: Dp?,
    glassRole: TeakGlassRole,
): Modifier {
    val layer = backdrop.backdrop as? LayerBackdrop ?: return this
    val density = LocalDensity.current
    TeakGlassRuntimeDiagnostics.blurEntered = true
    TeakGlassRuntimeDiagnostics.runtimeShaderSupported = isRuntimeShaderSupported()
    return drawBackdrop(
        backdrop = layer,
        shape = { shape },
        effects = {
            // MIUIX blur takes pixels. Passing blurRadius.value here treated dp as
            // pixels and made the effect too weak on high-density devices.
            val blurPx = with(density) { blurRadius.toPx() }
            padding = blurPx * 3f
            textureBlurEffect(
                min(blurPx, 180f),
                min(blurPx, 180f),
            )
            if (glassRole == TeakGlassRole.FloatingBar) {
                noiseDither(0.045f)
            }

            glassRadius?.let { requestedRadius ->
                TeakGlassRuntimeDiagnostics.refractionEntered = true
                val minDimension = min(size.width, size.height)
                val cornerRadius = min(requestedRadius.toPx(), minDimension * 0.5f)
                val edgeWidth = (16.dp.toPx()).coerceAtMost(minDimension * 0.40f)
                val strength = (5.dp.toPx()).coerceAtMost(edgeWidth * 0.34f)
                val shaderScale = downscaleFactor.coerceAtLeast(1f)
                val shaderWidth = size.width / shaderScale
                val shaderHeight = size.height / shaderScale
                val shaderPadding = padding / shaderScale
                val maxCoordX = shaderWidth + shaderPadding * 2f - 0.5f
                val maxCoordY = shaderHeight + shaderPadding * 2f - 0.5f
                runtimeShaderEffect(
                    key = "TeakEdgeRefraction",
                    shaderString = TEAK_EDGE_REFRACTION_SHADER,
                    uniformShaderName = "child",
                ) {
                    setFloatUniform("in_size", shaderWidth, shaderHeight)
                    setFloatUniform("in_pad", shaderPadding, shaderPadding)
                    setFloatUniform("in_maxCoord", maxCoordX, maxCoordY)
                    setFloatUniform("in_radius", cornerRadius / shaderScale)
                    setFloatUniform("in_edgeWidth", edgeWidth / shaderScale)
                    setFloatUniform("in_strength", strength / shaderScale)
                    val fullStrength = when (glassRole) {
                        TeakGlassRole.FloatingBar -> (14.dp.toPx()).coerceAtMost(minDimension * 0.36f)
                        TeakGlassRole.Control -> (7.dp.toPx()).coerceAtMost(minDimension * 0.24f)
                        TeakGlassRole.Popup -> (10.dp.toPx()).coerceAtMost(minDimension * 0.30f)
                    }
                    val dispersion = when (glassRole) {
                        TeakGlassRole.FloatingBar -> 0.10f
                        TeakGlassRole.Control -> 0.06f
                        else -> 0f
                    }
                    setFloatUniform("in_fullStrength", fullStrength / shaderScale)
                    setFloatUniform("in_dispersion", dispersion)
                }
            }
        },
    )
}

private const val TEAK_EDGE_REFRACTION_SHADER = """
uniform shader child;
uniform float2 in_size;
uniform float2 in_pad;
uniform float2 in_maxCoord;
uniform float in_radius;
uniform float in_edgeWidth;
uniform float in_strength;
uniform float in_fullStrength;
uniform float in_dispersion;

float roundedBoxSdf(float2 p, float2 halfSize, float radius) {
    float2 q = abs(p) - halfSize + float2(radius);
    return min(max(q.x, q.y), 0.0) + length(max(q, float2(0.0))) - radius;
}

float2 roundedBoxGradient(float2 p, float2 halfSize, float radius) {
    float e = 0.75;
    float dx = roundedBoxSdf(p + float2(e, 0.0), halfSize, radius) -
        roundedBoxSdf(p - float2(e, 0.0), halfSize, radius);
    float dy = roundedBoxSdf(p + float2(0.0, e), halfSize, radius) -
        roundedBoxSdf(p - float2(0.0, e), halfSize, radius);
    return float2(dx, dy);
}

half4 sampleLayer(float2 local) {
    float2 safe = clamp(local, float2(0.5), in_size - 0.5);
    return child.eval(safe + in_pad);
}

half4 main(float2 coord) {
    float2 local = coord - in_pad;
    float2 halfSize = in_size * 0.5;
    float radius = min(in_radius, min(halfSize.x, halfSize.y));
    float2 centeredSdf = local - halfSize;
    float2 boxHalf = max(halfSize - float2(radius), float2(0.0));
    float distanceToEdge = roundedBoxSdf(centeredSdf, boxHalf, radius);
    float depth = clamp(-distanceToEdge / max(in_edgeWidth, 1.0), 0.0, 1.0);
    float edgeCurve = depth * depth * (3.0 - 2.0 * depth);

    float2 gradient = roundedBoxGradient(centeredSdf, boxHalf, radius);
    float gradientLength = length(gradient);

    float2 centered = local / max(in_size, float2(1.0)) * 2.0 - float2(1.0);
    float bodyDepth = 0.22 + 0.78 * smoothstep(0.10, 1.0, max(abs(centered.x), abs(centered.y)));
    float2 direction = gradientLength > 0.0001 ? gradient / gradientLength : centered;
    float2 totalBend =
        direction * in_strength * edgeCurve +
        centered * in_fullStrength * bodyDepth;

    if (length(totalBend) < 0.0001) return sampleLayer(local);

    half4 base = sampleLayer(local - totalBend);
    half red = sampleLayer(local - totalBend * (1.0 + in_dispersion)).r;
    half blue = sampleLayer(local - totalBend * (1.0 - in_dispersion)).b;
    return half4(red, base.g, blue, base.a);
}
"""

