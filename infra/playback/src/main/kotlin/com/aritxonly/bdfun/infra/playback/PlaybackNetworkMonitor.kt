package com.aritxonly.bdfun.infra.playback

import android.app.ActivityManager
import android.content.Context
import android.os.SystemClock
import androidx.media3.exoplayer.ExoPlayer

private const val MIB = 1024 * 1024

/** 预算只覆盖 Media3 分配器，为页面、解码器和并存的播放器保留堆空间。 */
internal fun playbackByteLimit(heapMiB: Int, lowMemory: Boolean, demandBps: Long): Int {
    val ceiling = when {
        lowMemory || heapMiB < 256 -> 48
        heapMiB < 384 -> 64
        heapMiB < 512 -> 96
        heapMiB < 768 -> 128
        else -> 192
    }
    val desired = when {
        demandBps >= 24_000_000 -> 192
        demandBps >= 12_000_000 -> 128
        demandBps >= 6_000_000 -> 96
        else -> 64
    }
    return minOf(ceiling, desired) * MIB
}

/** 只累加实际读取时间。限速至少持续三秒且缓冲接近耗尽时才请求换线。 */
internal class SlowTransferPolicy {
    private var fast = 0.0
    private var slow = 0.0
    private var slowMs = 0L
    private var lastSample = -1L
    private var nextSwitch = 0L
    var constrained = false
        private set

    fun resetSamples() {
        slowMs = 0
        lastSample = -1
        constrained = false
    }

    fun sample(now: Long, bytes: Long, elapsedMs: Long, demandBps: Long, reserveMs: Long): Boolean {
        if (elapsedMs <= 0 || bytes <= 0 || demandBps <= 0) return false
        val bps = bytes * 8000.0 / elapsedMs
        if (lastSample < 0 || now - lastSample > elapsedMs + 3_000) {
            fast = bps
            slow = bps
            slowMs = 0
        }
        lastSample = now
        fast += (bps - fast) * 0.6
        slow += (bps - slow) * 0.2
        constrained = minOf(fast, slow) < demandBps * 1.2
        slowMs = if (bps < demandBps * 0.9) slowMs + elapsedMs else 0
        if (slowMs < 3_000 || reserveMs >= 8_000 || now < nextSwitch || fast >= demandBps) return false
        nextSwitch = now + 30_000
        slowMs = 0
        lastSample = -1
        return true
    }
}

internal class PlaybackNetworkMonitor(context: Context, private val log: ((String) -> Unit)?) {
    private val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    private val memory = ActivityManager.MemoryInfo()
    private var nextMemoryCheck = 0L
    private var generation = 0L
    private var demand = 0L
    private var reserve = 0L
    private var playing = false
    private var lastTransfer = 0L
    private var policy = SlowTransferPolicy()

    @Volatile var byteLimit = playbackByteLimit(manager.memoryClass, manager.isLowRamDevice, 0)
        private set
    @Volatile var constrained = false
        private set

    @Synchronized fun forSource(audioUrl: String?): NetworkSampleListener {
        val sourceId = ++generation
        policy = SlowTransferPolicy()
        constrained = false
        demand = 0
        return NetworkSampleListener { uri, bytes, elapsed ->
            uri.toString() != audioUrl && record(sourceId, bytes, elapsed)
        }
    }

    // 仅由主线程读取播放器，加载线程只消费这里发布的快照。
    @Synchronized fun update(player: ExoPlayer) {
        val now = SystemClock.elapsedRealtime()
        if (now >= nextMemoryCheck) {
            manager.getMemoryInfo(memory)
            nextMemoryCheck = now + 5_000
        }
        val speed = player.playbackParameters.speed.coerceAtLeast(0.1f)
        val video = player.videoFormat?.bitrate ?: 0
        val audio = player.audioFormat?.bitrate?.coerceAtLeast(0) ?: 0
        val rate = if (video > 1) ((video.toLong() + audio) * speed).toLong() else 0L
        if (playing != player.playWhenReady || rate != demand || now - lastTransfer > 5_000) {
            if (playing != player.playWhenReady || rate != demand) policy.resetSamples()
            constrained = false
        }
        playing = player.playWhenReady
        demand = rate
        reserve = (player.totalBufferedDuration / speed).toLong()
        byteLimit = playbackByteLimit(manager.memoryClass, manager.isLowRamDevice || memory.lowMemory, rate)
    }

    @Synchronized private fun record(id: Long, bytes: Long, elapsed: Long): Boolean {
        if (id != generation || !playing || demand <= 0) return false
        lastTransfer = SystemClock.elapsedRealtime()
        val switch = policy.sample(lastTransfer, bytes, elapsed, demand, reserve)
        constrained = policy.constrained
        log?.invoke("videoRead bytes=$bytes ms=$elapsed demandBps=$demand reserveMs=$reserve switch=$switch")
        return switch
    }
}
