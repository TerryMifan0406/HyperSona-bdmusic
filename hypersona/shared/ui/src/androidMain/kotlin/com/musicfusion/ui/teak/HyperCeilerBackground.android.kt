package com.musicfusion.ui.teak

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import android.view.View
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

@Composable
actual fun HyperCeilerAboutBackground(
    modifier: Modifier,
    darkTheme: Boolean,
    tablet: Boolean,
    animated: Boolean,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        HyperCeilerLegacyBackground(modifier, darkTheme, tablet, animated)
        return
    }
    val context = LocalContext.current
    AndroidView(
        modifier = modifier,
        factory = { HyperCeilerShaderView(it.applicationContext) },
        update = { view ->
            view.updateConfig(
                darkTheme = darkTheme,
                tablet = tablet,
                animated = animated,
            )
        },
    )
}

@Composable
private fun HyperCeilerLegacyBackground(
    modifier: Modifier,
    darkTheme: Boolean,
    tablet: Boolean,
    animated: Boolean,
) {
    val time = if (animated) {
        val transition = rememberInfiniteTransition(label = "hyperceiler_legacy_bg")
        val t by transition.animateFloat(
            initialValue = 0f,
            targetValue = 12f,
            animationSpec = infiniteRepeatable(
                animation = tween(12_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "hyperceiler_legacy_time",
        )
        t
    } else {
        0f
    }
    val effect = BgEffectDataManager.get(
        if (tablet) DeviceKind.TABLET else DeviceKind.PHONE,
        if (darkTheme) ThemeKind.DARK else ThemeKind.LIGHT,
    )
    Canvas(modifier) {
        drawRect(
            if (darkTheme) Color.Black else Color(0xFFF4F4FA),
        )
        val regionHeight = size.height * if (tablet) 0.42f else 0.48f
        effect.points.toList().chunked(3).forEachIndexed { index, point ->
            val x = (point[0] + sin(time + point[1]) * effect.pointOffset) * size.width
            val y = regionHeight * (point[1] + cos(time + point[0]) * effect.pointOffset)
            val radius = size.maxDimension * 0.22f * point[2]
            val color = effect.gradientColors2.let {
                Color(
                    red = it[index * 4],
                    green = it[index * 4 + 1],
                    blue = it[index * 4 + 2],
                    alpha = 0.34f,
                )
            }
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(color, Color.Transparent),
                    center = Offset(x, y),
                    radius = radius,
                ),
                radius = radius,
                center = Offset(x, y),
            )
        }
    }
}

private class HyperCeilerShaderView(context: Context) : View(context) {
    private var shader: RuntimeShader? = null
    private var data: BgEffectData = BgEffectDataManager.phoneLight
    private var darkTheme: Boolean? = null
    private var tablet: Boolean? = null
    private var animated = false
    private var animating = false
    private var lastNanos = 0L
    private var animationTime = 0f
    private var timeDirection = 1f
    private var cycleCount = 0
    private var previousFloor = 0f
    private var startColors = data.gradientColors2
    private var endColors = data.gradientColors2
    private val interpolatedColors = initialColors.copyOf()
    private val colorSpring = SpringScalar(0f, 0.9f, 1.3f)
    private val speedSpring = SpringScalar(1f, 0.9f, 1.3f)
    private var gradientSpeed = 1f
    private var restDelay = 0f
    private var pendingBound = floatArrayOf(0f, 0.4489f, 1f, 0.5511f)

    private val frame = object : Runnable {
        override fun run() {
            if (!animating || !isAttachedToWindow) return
            tick()
            postOnAnimation(this)
        }
    }

    init {
        setWillNotDraw(false)
        setLayerType(LAYER_TYPE_HARDWARE, null)
        ensureShader()
    }

    override fun onDraw(canvas: Canvas) {
        // 空 RenderNode 会被 HWUI 跳过；先写入完整基底，RenderEffect 再以 AGSL 输出覆盖。
        canvas.drawColor(AndroidColor.BLACK)
    }

    private fun ensureShader() {
        if (shader != null || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        shader = RuntimeShader(HYPERCEILER_BG_SHADER)
    }

    fun updateConfig(darkTheme: Boolean, tablet: Boolean, animated: Boolean) {
        if (this.darkTheme == darkTheme && this.tablet == tablet && this.animated == animated) {
            return
        }
        this.darkTheme = darkTheme
        this.tablet = tablet
        this.animated = animated
        data = BgEffectDataManager.get(
            if (tablet) DeviceKind.TABLET else DeviceKind.PHONE,
            if (darkTheme) ThemeKind.DARK else ThemeKind.LIGHT,
        )
        resetAnimationState()
        if (width > 0 && height > 0) {
            updateBound()
            updateMaterials(0f)
            applyUniformsAndEffect()
        }
        if (animated && isAttachedToWindow) startAnimation() else stopAnimation()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        ensureShader()
        if (animated) startAnimation() else {
            resetAnimationState()
            updateBound()
            updateMaterials(0f)
            applyUniformsAndEffect()
        }
    }

    override fun onDetachedFromWindow() {
        stopAnimation()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            setRenderEffect(null)
        }
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0) {
            updateBound()
            applyUniformsAndEffect()
        }
    }

    private fun resetAnimationState() {
        lastNanos = System.nanoTime()
        animationTime = 0f
        timeDirection = 1f
        cycleCount = 0
        previousFloor = 0f
        startColors = data.gradientColors2
        endColors = data.gradientColors2
        startColors.copyInto(interpolatedColors)
        shaderTime = 0f
        colorSpring.reset(0f, 1.3f)
        speedSpring.reset(data.gradientSpeedRest, 1.3f)
        gradientSpeed = data.gradientSpeedRest
        restDelay = 0f
    }

    private fun startAnimation() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || animating) return
        animating = true
        lastNanos = System.nanoTime()
        removeCallbacks(frame)
        postOnAnimation(frame)
    }

    private fun stopAnimation() {
        animating = false
        removeCallbacks(frame)
    }

    private fun tick() {
        val now = System.nanoTime()
        val dt = ((now - lastNanos) * 1.0e-9f).coerceIn(0f, 0.05f)
        lastNanos = now
        animationTime += dt * timeDirection
        if (timeDirection > 0f && animationTime >= 120f) {
            animationTime = 120f
            timeDirection = -1f
        } else if (timeDirection < 0f && animationTime <= 0f) {
            animationTime = 0f
            timeDirection = 1f
        }

        if (restDelay > 0f) {
            restDelay -= dt
            if (restDelay <= 0f) {
                speedSpring.target = data.gradientSpeedRest
                speedSpring.response = 0.6f
            }
        }
        gradientSpeed = speedSpring.step(dt).coerceAtLeast(0.01f)
        colorSpring.step(dt)
        updateMaterials(dt * gradientSpeed)
        applyUniformsAndEffect()
    }

    private fun updateMaterials(delta: Float) {
        // BgEffectPainter 以 uAnimTime 的速率累计材质时间。
        shaderTime += delta
        computeGradientColor()
    }

    private var shaderTime = 0f

    private fun computeGradientColor() {
        val d = shaderTime / data.colorInterpPeriod
        val floorValue = floor((d - floor(d)) * 2.0).toFloat()
        if (abs(previousFloor - floorValue) > 0.5f) {
            when (cycleCount % 4) {
                0 -> {
                    startColors = data.gradientColors2
                    endColors = data.gradientColors1
                }
                1 -> {
                    startColors = data.gradientColors1
                    endColors = data.gradientColors2
                }
                2 -> {
                    startColors = data.gradientColors2
                    endColors = data.gradientColors3
                }
                else -> {
                    startColors = data.gradientColors3
                    endColors = data.gradientColors2
                }
            }
            cycleCount += 1
            colorSpring.reset(0f, 1.3f)
            colorSpring.target = 1f
            speedSpring.reset(gradientSpeed, 1.3f)
            speedSpring.target = data.gradientSpeedChange
            restDelay = 0.3f
        }
        previousFloor = floorValue
        linearInterpolate(
            interpolatedColors,
            startColors,
            endColors,
            colorSpring.value.coerceIn(0f, 1.2f),
        )
    }

    private fun updateBound() {
        if (width <= 0 || height <= 0) return
        val headerPx = resources.displayMetrics.density * (389f + 56f)
        val height2 = (headerPx / height.toFloat()).coerceAtMost(1f)
        pendingBound = if (width.toFloat() <= headerPx) {
            floatArrayOf(0f, 1f - height2, 1f, height2)
        } else {
            floatArrayOf(
                ((width - headerPx) / 2f) / width.toFloat(),
                1f - height2,
                headerPx / width.toFloat(),
                height2,
            )
        }
    }

    private fun applyUniformsAndEffect() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val runtimeShader = shader ?: return
        if (width <= 0 || height <= 0) return
        runtimeShader.setFloatUniform("uResolution", width.toFloat(), height.toFloat())
        runtimeShader.setFloatUniform("uBound", pendingBound)
        runtimeShader.setFloatUniform("uAnimTime", shaderTime)
        runtimeShader.setFloatUniform("uTranslateY", data.translateY)
        runtimeShader.setFloatUniform("uPoints", data.points)
        runtimeShader.setFloatUniform("uColors", interpolatedColors)
        runtimeShader.setFloatUniform("uAlphaMulti", data.alphaMulti)
        runtimeShader.setFloatUniform("uNoiseScale", data.noiseScale)
        runtimeShader.setFloatUniform("uPointOffset", data.pointOffset)
        runtimeShader.setFloatUniform("uPointRadiusMulti", data.pointRadiusMulti)
        runtimeShader.setFloatUniform("uSaturateOffset", data.saturateOffset)
        runtimeShader.setFloatUniform("uLightOffset", data.lightOffset)
        runtimeShader.setFloatUniform("uAlphaOffset", data.alphaOffset)
        runtimeShader.setFloatUniform("uShadowColorMulti", data.shadowColorMulti)
        runtimeShader.setFloatUniform("uShadowColorOffset", data.shadowColorOffset)
        runtimeShader.setFloatUniform("uShadowNoiseScale", data.shadowNoiseScale)
        runtimeShader.setFloatUniform("uShadowOffset", data.shadowOffset)
        setRenderEffect(RenderEffect.createShaderEffect(runtimeShader))
        invalidate()
    }

    private companion object {
        val initialColors = floatArrayOf(
            0.57f, 0.76f, 0.98f, 1f,
            0.98f, 0.85f, 0.68f, 1f,
            0.98f, 0.75f, 0.93f, 1f,
            0.73f, 0.70f, 0.98f, 1f,
        )
    }
}

private class SpringScalar(
    value: Float,
    private val damping: Float,
    response: Float,
) {
    var value: Float = value
    var target: Float = value
    var response: Float = response
    private var velocity: Float = 0f

    fun reset(value: Float, response: Float) {
        this.value = value
        this.target = value
        this.velocity = 0f
        this.response = response
    }

    fun step(dt: Float): Float {
        if (dt <= 0f) return value
        val omega = 6.2831855f / response.coerceAtLeast(0.05f)
        val stiffness = omega * omega
        val dampingCoefficient = 2f * damping * omega
        val acceleration =
            stiffness * (target - value) - dampingCoefficient * velocity
        velocity += acceleration * dt
        value += velocity * dt
        return value
    }
}

private enum class DeviceKind { PHONE, TABLET }
private enum class ThemeKind { LIGHT, DARK }

private data class BgEffectData(
    val translateY: Float = 0f,
    val points: FloatArray,
    val alphaMulti: Float,
    val noiseScale: Float,
    val pointOffset: Float,
    val pointRadiusMulti: Float,
    val saturateOffset: Float,
    val lightOffset: Float,
    val alphaOffset: Float,
    val shadowColorMulti: Float,
    val shadowColorOffset: Float,
    val shadowNoiseScale: Float,
    val shadowOffset: Float,
    val colorInterpPeriod: Float,
    val gradientSpeedChange: Float,
    val gradientSpeedRest: Float,
    val gradientColors1: FloatArray,
    val gradientColors2: FloatArray,
    val gradientColors3: FloatArray,
)

private object BgEffectDataManager {
    private val points = floatArrayOf(
        0.8f, 0.2f, 1.0f, 0.8f, 0.9f, 1.0f,
        0.2f, 0.9f, 1.0f, 0.2f, 0.2f, 1.0f,
    )

    val phoneLight = BgEffectData(
        points = points,
        alphaMulti = 1.0f,
        noiseScale = 1.5f,
        pointOffset = 0.2f,
        pointRadiusMulti = 1.0f,
        saturateOffset = 0.2f,
        lightOffset = 0.1f,
        alphaOffset = 0.5f,
        shadowColorMulti = 0.3f,
        shadowColorOffset = 0.3f,
        shadowNoiseScale = 5.0f,
        shadowOffset = 0.01f,
        colorInterpPeriod = 5.0f,
        gradientSpeedChange = 1.6f,
        gradientSpeedRest = 1.05f,
        gradientColors1 = floatArrayOf(
            1.0f, 0.9f, 0.94f, 1.0f, 1.0f, 0.84f, 0.89f, 1.0f,
            0.97f, 0.73f, 0.82f, 1.0f, 0.64f, 0.65f, 0.98f, 1.0f,
        ),
        gradientColors2 = floatArrayOf(
            0.58f, 0.74f, 1.0f, 1.0f, 1.0f, 0.9f, 0.93f, 1.0f,
            0.74f, 0.76f, 1.0f, 1.0f, 0.97f, 0.77f, 0.84f, 1.0f,
        ),
        gradientColors3 = floatArrayOf(
            0.98f, 0.86f, 0.9f, 1.0f, 0.6f, 0.73f, 0.98f, 1.0f,
            0.92f, 0.93f, 1.0f, 1.0f, 0.56f, 0.69f, 1.0f, 1.0f,
        ),
    )

    val padLight = BgEffectData(
        points = points,
        alphaMulti = 1.0f,
        noiseScale = 1.5f,
        pointOffset = 0.2f,
        pointRadiusMulti = 1.0f,
        saturateOffset = 0.2f,
        lightOffset = 0.1f,
        alphaOffset = 0.5f,
        shadowColorMulti = 0.3f,
        shadowColorOffset = 0.3f,
        shadowNoiseScale = 5.0f,
        shadowOffset = 0.01f,
        colorInterpPeriod = 7.0f,
        gradientSpeedChange = 1.8f,
        gradientSpeedRest = 1.0f,
        gradientColors1 = floatArrayOf(
            0.99f, 0.77f, 0.86f, 1.0f, 0.74f, 0.76f, 1.0f, 1.0f,
            0.72f, 0.74f, 1.0f, 1.0f, 0.98f, 0.76f, 0.8f, 1.0f,
        ),
        gradientColors2 = floatArrayOf(
            0.66f, 0.75f, 1.0f, 1.0f, 1.0f, 0.86f, 0.91f, 1.0f,
            0.74f, 0.76f, 1.0f, 1.0f, 0.97f, 0.77f, 0.84f, 1.0f,
        ),
        gradientColors3 = floatArrayOf(
            0.97f, 0.79f, 0.85f, 1.0f, 0.65f, 0.68f, 0.98f, 1.0f,
            0.66f, 0.77f, 1.0f, 1.0f, 0.72f, 0.73f, 0.98f, 1.0f,
        ),
    )

    val phoneDark = BgEffectData(
        points = points,
        alphaMulti = 1.0f,
        noiseScale = 1.5f,
        pointOffset = 0.4f,
        pointRadiusMulti = 1.0f,
        saturateOffset = 0.17f,
        lightOffset = 0.0f,
        alphaOffset = 0.5f,
        shadowColorMulti = 0.3f,
        shadowColorOffset = 0.3f,
        shadowNoiseScale = 5.0f,
        shadowOffset = 0.01f,
        colorInterpPeriod = 8.0f,
        gradientSpeedChange = 1.0f,
        gradientSpeedRest = 1.0f,
        gradientColors1 = floatArrayOf(
            0.2f, 0.06f, 0.88f, 0.4f, 0.3f, 0.14f, 0.55f, 0.5f,
            0.0f, 0.64f, 0.96f, 0.5f, 0.11f, 0.16f, 0.83f, 0.4f,
        ),
        gradientColors2 = floatArrayOf(
            0.07f, 0.15f, 0.79f, 0.5f, 0.62f, 0.21f, 0.67f, 0.5f,
            0.06f, 0.25f, 0.84f, 0.5f, 0.0f, 0.2f, 0.78f, 0.5f,
        ),
        gradientColors3 = floatArrayOf(
            0.58f, 0.3f, 0.74f, 0.4f, 0.27f, 0.18f, 0.6f, 0.5f,
            0.66f, 0.26f, 0.62f, 0.5f, 0.12f, 0.16f, 0.7f, 0.6f,
        ),
    )

    val padDark = BgEffectData(
        points = points,
        alphaMulti = 1.0f,
        noiseScale = 1.5f,
        pointOffset = 0.2f,
        pointRadiusMulti = 1.0f,
        saturateOffset = 0.0f,
        lightOffset = 0.0f,
        alphaOffset = 0.5f,
        shadowColorMulti = 0.3f,
        shadowColorOffset = 0.3f,
        shadowNoiseScale = 5.0f,
        shadowOffset = 0.01f,
        colorInterpPeriod = 7.0f,
        gradientSpeedChange = 1.6f,
        gradientSpeedRest = 1.2f,
        gradientColors1 = floatArrayOf(
            0.66f, 0.26f, 0.62f, 0.4f, 0.06f, 0.25f, 0.84f, 0.5f,
            0.0f, 0.64f, 0.96f, 0.5f, 0.14f, 0.18f, 0.55f, 0.5f,
        ),
        gradientColors2 = floatArrayOf(
            0.07f, 0.15f, 0.79f, 0.5f, 0.11f, 0.16f, 0.83f, 0.5f,
            0.06f, 0.25f, 0.84f, 0.5f, 0.66f, 0.26f, 0.62f, 0.5f,
        ),
        gradientColors3 = floatArrayOf(
            0.58f, 0.3f, 0.74f, 0.5f, 0.11f, 0.16f, 0.83f, 0.5f,
            0.66f, 0.26f, 0.62f, 0.5f, 0.27f, 0.18f, 0.6f, 0.6f,
        ),
    )

    fun get(device: DeviceKind, theme: ThemeKind): BgEffectData = when (device) {
        DeviceKind.PHONE -> if (theme == ThemeKind.DARK) phoneDark else phoneLight
        DeviceKind.TABLET -> if (theme == ThemeKind.DARK) padDark else padLight
    }
}

private fun linearInterpolate(
    colors: FloatArray,
    startColor: FloatArray,
    endColor: FloatArray,
    fraction: Float,
) {
    for (i in startColor.indices) {
        val start = startColor[i]
        colors[i] = start + (endColor[i] - start) * fraction
    }
}
