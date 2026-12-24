package com.musicfusion.ui.teak

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * HyperCeiler 关于页的四光球动态背景。
 *
 * Android 13+ 直接执行 HyperCeiler 的 `bg_frag.glsl` 与 `BgEffectDataManager`
 * 四组参数；旧版本和设备使用同色板静态降级。
 */
@Composable
expect fun HyperCeilerAboutBackground(
    modifier: Modifier,
    darkTheme: Boolean,
    tablet: Boolean,
    animated: Boolean,
)
