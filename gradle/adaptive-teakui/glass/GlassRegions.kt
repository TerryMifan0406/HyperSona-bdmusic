package com.aritxonly.teakui.material

import kotlin.math.max
import kotlin.math.min

/** 源图层的像素坐标。保留采样余量，并对齐到小块，避免轻微位移反复换层。 */
internal data class GlassRegion(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = right - left
    val height get() = bottom - top
    val area get() = width.toLong() * height

    fun union(other: GlassRegion) = GlassRegion(
        min(left, other.left), min(top, other.top), max(right, other.right), max(bottom, other.bottom),
    )

    fun covers(x: Float, y: Float, w: Int, h: Int, pad: Int, sourceW: Int, sourceH: Int): Boolean =
        x >= 0f && y >= 0f && w > 0 && h > 0 && x + w <= sourceW && y + h <= sourceH &&
            max(0f, x - pad) >= left && max(0f, y - pad) >= top &&
            min(sourceW.toFloat(), x + w + pad) <= right && min(sourceH.toFloat(), y + h + pad) <= bottom

    fun padded(padX: Int, padY: Int, w: Int, h: Int): GlassRegion? {
        if (width <= 0 || height <= 0 || left < 0 || top < 0 || right > w || bottom > h) return null
        return GlassRegion(
            max(0, left - padX) / 32 * 32, max(0, top - padY) / 32 * 32,
            min(w, (right + padX + 31) / 32 * 32), min(h, (bottom + padY + 31) / 32 * 32),
        )
    }
}

internal data class GlassBatch(val region: GlassRegion, val indices: List<Int>)

/** 先合并空白代价最小的一对。分离的顶底栏不能拉成整屏纹理，单个控件保留原链。 */
internal fun planGlassRegions(input: List<GlassRegion>, margin: Int = 0): List<GlassBatch> {
    if (input.size !in 2..24) return emptyList()
    // 仅估算合并代价时扩边，实际纹理只包含控件和滤镜需要的像素。
    fun costArea(r: GlassRegion) = (r.width + 2L * margin) * (r.height + 2L * margin)
    val groups = input.mapIndexed { i, r -> GlassBatch(r, listOf(i)) }.toMutableList()
    while (groups.size > 1) {
        var best = Double.POSITIVE_INFINITY
        var first = -1
        var second = -1
        for (i in 0 until groups.lastIndex) for (j in i + 1..groups.lastIndex) {
            val a = groups[i].region
            val b = groups[j].region
            val merged = a.union(b)
            // 允许把上浮按钮并入相邻底栏，限制空白区和单块像素数。
            if (merged.area > 1_500_000L) continue
            val cost = costArea(merged).toDouble() / (costArea(a) + costArea(b))
            if (cost > 1.8) continue
            if (cost < best) {
                first = i
                second = j
                best = cost
            }
        }
        if (first < 0) break
        val a = groups[first]
        val b = groups.removeAt(second)
        groups[first] = GlassBatch(a.region.union(b.region), a.indices + b.indices)
    }
    return groups.filter { it.indices.size > 1 }
}
