package com.aritxonly.bdfun.feature.settings.application

import kotlin.math.abs
import kotlin.math.roundToInt

internal fun clampDanmakuArea(value: Float): Float =
    if (value.isNaN()) 1f else value.coerceIn(0f, 1f)

private const val AreaSnapTolerance = 0.015f

/** 只在松手时轻吸附到邻近刻度，中间的比例继续按实际落点保存。 */
internal fun snapDanmakuArea(value: Float): Float {
    val area = clampDanmakuArea(value)
    val nearestMark = (area * 4).roundToInt() / 4f
    return if (abs(nearestMark - area) <= AreaSnapTolerance) nearestMark else area
}

/** 让默认速度 1× 位于滑轨中心，同时保留原有的 0.5–2× 连续范围。 */
internal fun danmakuSpeedAt(position: Float): Float =
    position.coerceIn(0f, 1f).let { if (it <= 0.5f) 0.5f + it else 2f * it }

internal fun danmakuSpeedPosition(speed: Float): Float =
    if (speed.isNaN()) 0.5f else speed.coerceIn(0.5f, 2f).let { if (it <= 1f) it - 0.5f else it / 2f }
