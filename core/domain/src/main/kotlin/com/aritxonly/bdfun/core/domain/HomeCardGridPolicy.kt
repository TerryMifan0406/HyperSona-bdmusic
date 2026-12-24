package com.aritxonly.bdfun.core.domain

/**
 * 首页大卡的网格列数。
 *
 * 用户口径：大型设备横屏一行 4 个、中型设备横屏一行 2 个，竖屏和手机始终一行 1 个。
 * 大设备从 sw720dp 起算：常见 10~11 寸平板（例如 2136×3200、sw777dp）都属于大设备，
 * 只有展开折叠屏/小尺寸平板这类 sw600~719dp 才走两列。
 * 设备大小仍然看旋转后不变的 `smallestWidthDp`（与 [DeviceClassPolicy] 的 sw600dp
 * 断点一致），不能用旋转后的窗口宽度：直板机横屏也会超过 600dp，会被误判成大型设备。
 *
 * 参数用 dp 浮点而不是 Compose 的 Dp，保持 core:domain 不依赖 Android/Compose。
 */
const val LargeTabletSmallestWidthDp = 720

fun homeLargeCardColumns(widthDp: Float, heightDp: Float, smallestWidthDp: Int): Int = when {
    // 竖屏（含平板竖屏）：大卡保持一整行，横向铺满。
    widthDp <= heightDp -> 1
    // 手机横屏也不铺多列：大卡只给平板/展开折叠屏的多列。
    !isTabletDevice(smallestWidthDp) -> 1
    smallestWidthDp >= LargeTabletSmallestWidthDp -> 4
    else -> 2
}
