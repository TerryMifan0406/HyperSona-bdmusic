package com.musicfusion.ui.teak

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.withFrameNanos
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * 移植 HyperSona / lyrickt（AMLL）的歌词换行物理：列表布局瞬时对齐，逐行用真实阻尼弹簧
 * 从旧视觉位置追到新位置；越靠后的行延迟越大，形成非线性的“牵连”跟随。
 */
internal data class LyricSpringParameters(
    val mass: Double,
    val stiffness: Double,
    val damping: Double,
)

internal data class LyricSpringSample(
    val offset: Float,
    val velocity: Float,
)

internal val SlowLyricSpringParameters = LyricSpringParameters(0.9, 90.0, 15.0)
private val EndOfSongLyricSpringParameters = LyricSpringParameters(0.9, 140.0, 22.0)

internal fun lyricScrollParameters(
    slowMotion: Boolean,
    intervalMs: Long?,
    endOfSong: Boolean,
): LyricSpringParameters {
    if (slowMotion) return SlowLyricSpringParameters
    if (endOfSong) return EndOfSongLyricSpringParameters
    if (intervalMs == null) return SlowLyricSpringParameters
    val ratio = (1.0 - (intervalMs.coerceIn(100L, 800L) - 100L) / 700.0).pow(0.2)
    val stiffness = 170.0 + 50.0 * ratio
    return LyricSpringParameters(0.9, stiffness, sqrt(stiffness) * 2.2)
}

/** 解析式阻尼弹簧轨迹；位置/速度单位均为列表像素与 px/s 的换算。 */
internal class LyricSpringTrajectory(
    private val initialOffset: Float,
    private val initialVelocity: Float,
    val startNanos: Long,
    val parameters: LyricSpringParameters,
) {
    fun sample(nowNanos: Long): LyricSpringSample {
        if (nowNanos <= startNanos) return LyricSpringSample(initialOffset, initialVelocity)
        val time = (nowNanos - startNanos) / 1_000_000_000.0
        val offset = initialOffset.toDouble()
        val velocity = initialVelocity.toDouble()
        val stiffnessOverMass = parameters.stiffness / parameters.mass
        val criticalDamping = 2.0 * sqrt(parameters.stiffness * parameters.mass)
        if (parameters.damping >= criticalDamping) {
            // 与 AMLL 一致：阻尼达到或超过临界值时统一按临界阻尼闭式解收敛。
            val frequency = sqrt(stiffnessOverMass)
            val value = offset + (velocity + frequency * offset) * time
            val derivative = velocity + frequency * offset - frequency * value
            val envelope = exp(-frequency * time)
            return LyricSpringSample(
                offset = (value * envelope).toFloat(),
                velocity = (derivative * envelope).toFloat(),
            )
        }
        val decay = parameters.damping / (2.0 * parameters.mass)
        val discriminant = stiffnessOverMass - decay * decay
        val a = offset
        val b = velocity + decay * a
        val value: Double
        val derivative: Double
        if (discriminant > 1e-8) {
            val frequency = sqrt(discriminant)
            val cosine = cos(frequency * time)
            val sine = sin(frequency * time)
            value = a * cosine + b / frequency * sine
            derivative = -a * frequency * sine + b * cosine
        } else {
            value = a + b * time
            derivative = b
        }
        val envelope = exp(-decay * time)
        return LyricSpringSample(
            offset = (value * envelope).toFloat(),
            velocity = ((derivative - decay * value) * envelope).toFloat(),
        )
    }
}

/** 一行的弹簧状态；translationY 只在绘制期读取，逐帧更新不触发重组。 */
internal class LyricRowSpringMotion {
    val translationY = mutableFloatStateOf(0f)

    private var base: LyricSpringTrajectory? = null
    private var queued: QueuedRetarget? = null

    private class QueuedRetarget(
        val shift: Float,
        val switchAtNanos: Long,
        val parameters: LyricSpringParameters,
    )

    /** 仍按住上一段轨迹继续运动，到达 stagger 时间后无缝切换并保留当前速度。 */
    fun retarget(
        nowNanos: Long,
        layoutShift: Float,
        switchAtNanos: Long,
        parameters: LyricSpringParameters,
    ) {
        val current = sample(nowNanos)
        val previousParameters = base?.parameters ?: SlowLyricSpringParameters
        if (switchAtNanos <= nowNanos) {
            base = LyricSpringTrajectory(
                initialOffset = current.offset + layoutShift,
                initialVelocity = current.velocity,
                startNanos = nowNanos,
                parameters = parameters,
            )
            queued = null
        } else {
            base = LyricSpringTrajectory(
                initialOffset = current.offset,
                initialVelocity = current.velocity,
                startNanos = nowNanos,
                parameters = previousParameters,
            )
            queued = QueuedRetarget(layoutShift, switchAtNanos, parameters)
        }
        translationY.floatValue = sample(nowNanos).offset
    }

    /** 新进入视野的行从指定偏移出发，延迟结束后再开始弹簧。 */
    fun startFrom(startOffset: Float, startNanos: Long, parameters: LyricSpringParameters) {
        base = LyricSpringTrajectory(
            initialOffset = startOffset,
            initialVelocity = 0f,
            startNanos = startNanos,
            parameters = parameters,
        )
        queued = null
        translationY.floatValue = startOffset
    }

    /** 跳跃定位等待布局时，先停在给定偏移，避免尚未开始弹簧时先闪一帧。 */
    fun hold(offset: Float) {
        base = null
        queued = null
        translationY.floatValue = offset
    }

    fun clear() {
        base = null
        queued = null
        translationY.floatValue = 0f
    }

    fun advance(nowNanos: Long): Boolean {
        val sample = sample(nowNanos)
        val settled = isSettled(nowNanos, sample)
        if (settled) {
            base = null
            queued = null
            translationY.floatValue = 0f
        } else {
            translationY.floatValue = sample.offset
        }
        return settled
    }

    private fun sample(nowNanos: Long): LyricSpringSample {
        val pending = queued
        val currentBase = base
        if (pending != null && nowNanos >= pending.switchAtNanos) {
            val atSwitch = currentBase?.sample(pending.switchAtNanos) ?: LyricSpringSample(0f, 0f)
            val next = LyricSpringTrajectory(
                initialOffset = atSwitch.offset + pending.shift,
                initialVelocity = atSwitch.velocity,
                startNanos = pending.switchAtNanos,
                parameters = pending.parameters,
            )
            base = next
            queued = null
            return next.sample(nowNanos)
        }
        val current = currentBase?.sample(nowNanos) ?: LyricSpringSample(0f, 0f)
        if (pending != null) {
            return LyricSpringSample(current.offset + pending.shift, current.velocity)
        }
        return current
    }

    private fun isSettled(nowNanos: Long, sample: LyricSpringSample): Boolean {
        if (queued != null) return false
        if (base == null) return true
        return abs(sample.offset) < 0.02f && abs(sample.velocity) < 0.5f
    }
}

internal class LyricScrollMotionState {
    private val motions = HashMap<Int, LyricRowSpringMotion>()

    fun motion(index: Int): LyricRowSpringMotion =
        motions.getOrPut(index) { LyricRowSpringMotion() }

    fun clear() {
        motions.values.forEach { it.clear() }
        motions.clear()
    }
}

internal class LyricScrollController {
    var initialized = false
    var previousTarget = -1

    private var seekMark: TimeMark? = null

    fun markSeek() {
        seekMark = TimeSource.Monotonic.markNow()
    }

    fun consumeSeek(): Boolean {
        val mark = seekMark ?: return false
        seekMark = null
        return mark.elapsedNow() < 900.milliseconds
    }
}

internal suspend fun followLyricScroll(
    motionState: LyricScrollMotionState,
    controller: LyricScrollController,
    listState: LazyListState,
    rowCount: Int,
    target: Int,
    intervalMs: Long?,
    endOfSong: Boolean,
    topPaddingPx: Float,
    anchorY: Float,
    viewportHeightPx: Float,
) {
    if (rowCount <= 0) return
    val clampedTarget = target.coerceIn(0, rowCount - 1)
    val frameNanos = withFrameNanos { it }
    val firstRun = !controller.initialized
    val previousTarget = controller.previousTarget
    val sameTarget = !firstRun && previousTarget == clampedTarget
    val userSeek = controller.consumeSeek()
    val seeking = firstRun || sameTarget || userSeek ||
        (previousTarget >= 0 && abs(clampedTarget - previousTarget) > 1)

    if (firstRun) {
        var info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == clampedTarget }
        if (info == null) {
            listState.scrollToItem(clampedTarget)
            info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == clampedTarget }
            if (info == null) {
                withFrameNanos { }
                info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == clampedTarget }
            }
        }
        if (info != null) {
            val delta = topPaddingPx + info.offset + info.size / 2f - anchorY
            if (abs(delta) > 0.5f) listState.scrollBy(delta)
        }
        controller.initialized = true
        controller.previousTarget = clampedTarget
        return
    }

    val oldVisible = listState.layoutInfo.visibleItemsInfo.sortedBy { it.index }
    val targetVisible = oldVisible.any { it.index == clampedTarget }
    val direction = when {
        clampedTarget > previousTarget -> 1f
        clampedTarget < previousTarget -> -1f
        else -> 0f
    }
    val parameters = lyricScrollParameters(
        slowMotion = seeking,
        intervalMs = intervalMs,
        endOfSong = endOfSong && !seeking,
    )
    val stagger = !seeking
    val rangeStart = (clampedTarget - RowCascadeRadius).coerceAtLeast(0)
    val rangeEnd = (clampedTarget + RowCascadeRadius).coerceAtMost(rowCount - 1)

    controller.previousTarget = clampedTarget

    if (targetVisible) {
        val info = oldVisible.first { it.index == clampedTarget }
        val delta = topPaddingPx + info.offset + info.size / 2f - anchorY
        val consumed = if (abs(delta) > 0.5f) listState.scrollBy(delta) else 0f

        val delaysNanos = if (stagger && oldVisible.isNotEmpty()) {
            computeStaggerDelaysNanos(oldVisible.first().index, rangeEnd, clampedTarget)
        } else {
            emptyMap()
        }
        val visibleIndices = oldVisible.mapTo(HashSet()) { it.index }
        val animated = ArrayList<LyricRowSpringMotion>(rangeEnd - rangeStart + 1)
        for (index in rangeStart..rangeEnd) {
            val motion = motionState.motion(index)
            val delayNanos = delaysNanos[index] ?: 0L
            if (index in visibleIndices) {
                motion.retarget(
                    nowNanos = frameNanos,
                    layoutShift = consumed,
                    switchAtNanos = frameNanos + delayNanos,
                    parameters = parameters,
                )
            } else {
                motion.startFrom(
                    startOffset = consumed,
                    startNanos = frameNanos + delayNanos,
                    parameters = parameters,
                )
            }
            animated += motion
        }
        runSpringFrames(animated)
        return
    }

    // 远距离跳转：先把目标窗口按方向偏移按住，布局对齐后再用慢速弹簧滑入。
    val fallback = when {
        direction > 0f -> viewportHeightPx * 0.45f
        direction < 0f -> -viewportHeightPx * 0.45f
        else -> 0f
    }
    for (index in rangeStart..rangeEnd) {
        motionState.motion(index).hold(fallback)
    }
    var timeNanos = frameNanos
    listState.scrollToItem(clampedTarget)
    var info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == clampedTarget }
    if (info == null) {
        timeNanos = withFrameNanos { it }
        info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == clampedTarget }
    }
    val alignDelta = if (info != null) {
        topPaddingPx + info.offset + info.size / 2f - anchorY
    } else {
        0f
    }
    val consumed = if (abs(alignDelta) > 0.5f) listState.scrollBy(alignDelta) else 0f
    val initialOffset = fallback + consumed
    val animated = ArrayList<LyricRowSpringMotion>(rangeEnd - rangeStart + 1)
    for (index in rangeStart..rangeEnd) {
        val motion = motionState.motion(index)
        motion.startFrom(initialOffset, timeNanos, parameters)
        animated += motion
    }
    runSpringFrames(animated)
}

private const val RowCascadeRadius = 16

private fun computeStaggerDelaysNanos(
    visibleFirst: Int,
    rangeEnd: Int,
    target: Int,
): Map<Int, Long> {
    val delays = HashMap<Int, Long>()
    var delayMs = 0.0
    var baseDelayMs = 50.0
    for (index in visibleFirst..rangeEnd) {
        delays[index] = (delayMs * 1_000_000.0).toLong()
        delayMs += baseDelayMs
        if (index >= target) baseDelayMs /= 1.05
    }
    return delays
}

private suspend fun runSpringFrames(motions: List<LyricRowSpringMotion>) {
    if (motions.isEmpty()) return
    while (true) {
        val frameNanos = withFrameNanos { it }
        var active = false
        for (motion in motions) {
            if (!motion.advance(frameNanos)) active = true
        }
        if (!active) break
    }
}
