package com.aritxonly.bdfun

internal data class HomeGlassGeometry(val top: Int, val bottom: Int)

internal fun homeGlassGeometry(
    width: Int,
    height: Int,
    wideThreshold: Int,
    header: Int,
    dock: Int,
    margin: Int,
): HomeGlassGeometry? {
    if (width <= 0 || width >= wideThreshold || height <= width) return null
    // 渐进顶栏占用高度按 0.75 反推，保留完整清晰端及采样余量，不扣减材质末端的裁剪。
    val top = (header * 4 + 2) / 3 + margin
    val bottom = dock + margin
    if (top + bottom >= height) return null
    return HomeGlassGeometry(top, bottom)
}
