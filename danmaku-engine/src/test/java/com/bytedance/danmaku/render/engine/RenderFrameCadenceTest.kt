package com.bytedance.danmaku.render.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertFalse

class RenderFrameCadenceTest {
    @Test
    fun `native refresh cadence has no skipped vsyncs on 60 90 120 and 144Hz`() {
        listOf(60, 90, 120, 144).forEach { hz ->
            val cadence = RenderFrameCadence()
            var rendered = 0
            repeat(hz * 10) { tick ->
                val time = tick * 1_000_000_000L / hz
                if (cadence.shouldRender(time)) {
                    cadence.onFrame(time)
                    rendered++
                }
            }
            assertEquals(hz * 10, rendered, "display=$hz Hz")
        }
    }

    @Test
    fun `duplicate callbacks are suppressed and resume has no frame debt`() {
        val cadence = RenderFrameCadence()
        cadence.onFrame(1_000_000_000L)
        assertFalse(cadence.shouldRender(1_000_000_000L))
        assertTrue(cadence.shouldRender(1_008_333_333L))
        cadence.onFrame(9_000_000_000L)
        assertFalse(cadence.shouldRender(9_000_000_000L))
        cadence.reset()
        assertTrue(cadence.shouldRender(9_000_000_000L))
    }

    /** 120/60/240/180 都是 60 的整数倍：限 60 时必须整 2/1/4/3 个 vsync 一次，帧率恰好 60。 */
    @Test
    fun `sixty fps cap is exact on panels that are a multiple of sixty`() {
        assertEquals(600, simulate(hz = 60, fps = 60, seconds = 10), "60Hz")
        assertEquals(600, simulate(hz = 120, fps = 60, seconds = 10), "120Hz")
        assertEquals(600, simulate(hz = 180, fps = 60, seconds = 10), "180Hz")
        assertEquals(600, simulate(hz = 240, fps = 60, seconds = 10), "240Hz")
    }

    /**
     * 90/144Hz 凑不出整 60：只能整 vsync 取 45/48。关键是「匀速且不超过 60」，
     * 不能像旧实现那样因为门限取整退化成 40 帧、也不能放过 2 个 vsync 变成 72 帧。
     */
    @Test
    fun `sixty fps cap never exceeds target on other panels`() {
        val at90 = simulate(hz = 90, fps = 60, seconds = 10)
        val at144 = simulate(hz = 144, fps = 60, seconds = 10)
        assertEquals(450, at90, "90Hz 应为 2 个 vsync 一次 = 45 帧")
        assertEquals(480, at144, "144Hz 应为 3 个 vsync 一次 = 48 帧")
        assertTrue(at90 <= 600 && at144 <= 600)
    }

    /** vsync 时间戳带 ±60us 抖动时，120Hz 的 60 帧不能被抖掉一帧。 */
    @Test
    fun `jittered vsync timestamps keep the 120Hz sixty cadence`() {
        val cadence = RenderFrameCadence()
        cadence.setMaxFrameRate(60)
        var rendered = 0
        repeat(120 * 10) { tick ->
            val drift = ((tick % 2) * 2 - 1) * 60_000L
            val time = tick * 1_000_000_000L / 120 + drift
            if (cadence.shouldRender(time)) {
                cadence.onFrame(time)
                rendered++
            }
        }
        assertEquals(600, rendered)
    }

    /** 播放中途打开限帧：下一帧不能立刻放行，要等满一个周期。 */
    @Test
    fun `enabling the cap mid playback does not let a frame through early`() {
        val cadence = RenderFrameCadence()
        cadence.onFrame(1_000_000_000L)
        cadence.setMaxFrameRate(60)
        assertFalse(cadence.shouldRender(1_008_333_333L))
        assertTrue(cadence.shouldRender(1_016_666_666L))
    }

    /** 关闭限帧后恢复跟屏幕刷新率，不残留门限。 */
    @Test
    fun `disabling the cap restores native cadence`() {
        val cadence = RenderFrameCadence()
        cadence.setMaxFrameRate(60)
        cadence.onFrame(1_000_000_000L)
        cadence.setMaxFrameRate(0)
        assertTrue(cadence.shouldRender(1_008_333_333L))
    }

    private fun simulate(hz: Int, fps: Int, seconds: Int): Int {
        val cadence = RenderFrameCadence()
        cadence.setMaxFrameRate(fps)
        var rendered = 0
        repeat(hz * seconds) { tick ->
            val time = tick * 1_000_000_000L / hz
            if (cadence.shouldRender(time)) {
                cadence.onFrame(time)
                rendered++
            }
        }
        return rendered
    }
}
