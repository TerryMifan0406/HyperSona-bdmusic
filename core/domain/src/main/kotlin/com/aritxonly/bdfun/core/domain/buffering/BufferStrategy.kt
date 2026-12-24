package com.aritxonly.bdfun.core.domain.buffering

const val DEFAULT_ADAPTIVE_BUFFERING = true

data class BufferContext(val watchedMs: Long, val rebuffered: Boolean = false)
data class BufferBudget(val lowWaterMs: Long, val targetMs: Long)

private fun playbackBudget(targetMs: Long) = BufferBudget(targetMs * 3 / 4, targetMs)

fun interface CacheStrategy {
    fun budget(context: BufferContext): BufferBudget
}

class FixedCacheStrategy : CacheStrategy {
    override fun budget(context: BufferContext): BufferBudget {
        val target = when {
            context.watchedMs < 8_000 -> 15_000L
            context.watchedMs < 30_000 -> 35_000L
            else -> 60_000L
        }
        return playbackBudget(target)
    }
}

class AdaptiveCacheStrategy(private val history: () -> WatchHistory) : CacheStrategy {
    override fun budget(context: BufferContext): BufferBudget {
        val baseline = FixedCacheStrategy().budget(context)
        val model = history()
        val confidence = (model.samples / 30.0).coerceIn(0.0, 1.0)
        val survival = model.survival(context.watchedMs, baseline.targetMs)
        // 冷启动保持规则基线；成熟模型仍只在有限范围内改变预取预算。
        val scale = 1.0 + confidence * (survival - 0.65)
        val target = (baseline.targetMs * scale).toLong().coerceIn(10_000, 75_000)
        return playbackBudget(target)
    }
}

data class BufferInput(
    val bufferedMediaMs: Long,
    val speed: Float,
    val allocatedBytes: Int,
    val playWhenReady: Boolean = true,
    val byteLimit: Int = VideoBufferProvider.MAX_BUFFER_BYTES,
    val constrained: Boolean = false,
)

data class BufferDecision(
    val shouldLoad: Boolean,
    val targetMediaMs: Long,
    val lowWaterMediaMs: Long,
    val additionalMediaMs: Long,
)

/** 单个播放会话持有；输出媒体时间预算，HTTP 分块与解复用继续由播放器负责。 */
class VideoBufferProvider(private val strategy: CacheStrategy) {
    private var loading = false
    private var previousSpeed = 1f

    fun decide(context: BufferContext, input: BufferInput): BufferDecision {
        val speed = input.speed.takeIf { it.isFinite() && it > 0 } ?: 1f
        val budget = strategy.budget(context)
        // 尚未播放的预览实例只预热一秒，主动暂停才允许多存一段。
        val targetWall = when {
            !input.playWhenReady -> if (context.watchedMs > 0) 30_000L else 1_000L
            context.rebuffered -> maxOf(60_000L, budget.targetMs)
            input.constrained -> maxOf(35_000L, budget.targetMs)
            else -> budget.targetMs
        }
        val target = (targetWall * speed).toLong().coerceIn(1_000, 180_000)
        val low = when {
            !input.playWhenReady -> target
            input.constrained -> target * 9 / 10
            context.rebuffered -> target * 3 / 4
            else -> (budget.lowWaterMs * speed).toLong().coerceIn(500, target * 3 / 4)
        }
        val buffered = input.bufferedMediaMs.coerceAtLeast(0)
        val accelerated = speed > previousSpeed
        previousSpeed = speed
        loading = when {
            input.allocatedBytes >= input.byteLimit -> false
            buffered >= target -> false
            // 提速后即使还在双水位之间，也立即补到新目标。
            accelerated || buffered < low -> true
            else -> loading
        }
        return BufferDecision(loading, target, low, (target - buffered).coerceAtLeast(0))
    }

    companion object { const val MAX_BUFFER_BYTES = 64 * 1024 * 1024 }
}
