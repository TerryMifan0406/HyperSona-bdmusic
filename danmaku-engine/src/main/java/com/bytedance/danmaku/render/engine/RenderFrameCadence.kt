package com.bytedance.danmaku.render.engine

/**
 * Choreographer owns the cadence: never turn 90/120Hz into uneven 60fps updates.
 *
 * 门限不能直接用 `1e9 / fps`：vsync 时间戳是量化值（120Hz 每帧 8,333,333ns），
 * 60 帧对应 2 个 vsync 正好 16,666,666ns。面板周期取整只要差 1ns，2 帧就不够门限，
 * 会多等一帧变成「3 个 vsync 画一次」的 40 帧，而且节奏忽快忽慢。
 * 所以留 2% 容差：120Hz 的 16.67ms 稳定通过，144Hz 的 13.89ms（2 个 vsync）仍被挡，
 * 不会把 48 帧抬成 72 帧。容差只吸收取整/抖动，不能当成放宽帧率。
 */
internal class RenderFrameCadence {
    private var lastFrameNs: Long? = null

    /** 最小渲染间隔；0 表示不限制（跟屏幕刷新率）。 */
    private var minIntervalNs: Long = 0L

    /** 允许的时间戳误差；只用来吸收 vsync 取整，不改变目标帧率。 */
    private var toleranceNs: Long = 0L

    /** 限制最大帧率；fps <= 0 表示不限制（跟随屏幕刷新率）。 */
    fun setMaxFrameRate(fps: Int) {
        if (fps <= 0) {
            minIntervalNs = 0L
            toleranceNs = 0L
            return
        }
        val interval = 1_000_000_000L / fps
        minIntervalNs = interval
        toleranceNs = interval / 50
    }

    fun shouldRender(frameTimeNs: Long): Boolean {
        val last = lastFrameNs ?: return true
        if (frameTimeNs <= last) return false
        if (minIntervalNs <= 0L) return true
        return frameTimeNs - last >= minIntervalNs - toleranceNs
    }

    fun onFrame(frameTimeNs: Long) { lastFrameNs = frameTimeNs }

    fun reset() { lastFrameNs = null }
}
