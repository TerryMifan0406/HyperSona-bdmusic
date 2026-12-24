package com.aritxonly.bdfun.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import kotlinx.coroutines.delay

/**
 * 开屏：默认只显示纯色底，不再展示 bdFun 字样；用户自定义壁纸时优先用壁纸铺满。
 *
 * 退出沿用「第一次从开始页进入首页」那套系统过渡：开屏原地淡出，
 * 首页在下面直接显影，不做横向滑出。
 */
@Composable
fun SplashWallpaper(uri: String, dark: Boolean = androidx.compose.foundation.isSystemInDarkTheme()) {
    val custom = uri.isNotBlank()
    var visible by remember(uri) { mutableStateOf(true) }
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(320, easing = FastOutSlowInEasing),
        label = "splash-alpha",
    )
    LaunchedEffect(uri) {
        delay(1200)
        visible = false
    }
    if (alpha <= 0.01f && !visible) return
    // 开屏在 TeakTheme 之外组合，不能读 MiuixTheme（拿不到宿主深浅色），
    // 因此由 MainActivity 显式传入当前主题，避免深色模式仍闪白底。
    val background = if (dark) androidx.compose.ui.graphics.Color.Black else androidx.compose.ui.graphics.Color(0xFFF3F3F3)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { this.alpha = alpha }
            .background(background),
    ) {
        if (custom) {
            AsyncImage(
                model = rememberImageRequest(uri, crossfade = false),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
