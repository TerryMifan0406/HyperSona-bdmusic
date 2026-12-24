package com.aritxonly.bdfun.presentation.common

import androidx.compose.animation.core.spring

// 点击比详情页的默认吸附弹簧慢约 8%，横划完全交给 HorizontalPager。
internal val PageClickSpec = spring<Float>(stiffness = 343f, visibilityThreshold = 1f)
