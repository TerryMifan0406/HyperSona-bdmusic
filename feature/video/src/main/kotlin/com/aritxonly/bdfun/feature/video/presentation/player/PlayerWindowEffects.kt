package com.aritxonly.bdfun.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.aritxonly.bdfun.core.domain.isTabletDevice
import com.aritxonly.bdfun.core.application.PlaybackVideoOutputMode

/**
 * 全屏期间由我们这一侧写进窗口的朝向：
 * `BindPlayerOrientation` 写的 LOCKED / SENSOR_LANDSCAPE / SENSOR，
 * 以及 `VideoActivity` 姿态监听写的 LANDSCAPE / PORTRAIT。
 *
 * `VideoActivity` 只在 `!fullscreen` 时把窗口交还系统，而横屏退回竖屏那一刻
 * `onConfigurationChanged` 跑在 Compose 把 fullscreen 改回 false 之前，
 * 那时它看到的还是全屏，补不上这一手；退出全屏时若朝向仍是这些值，就得自己还原。
 */
private val playerForcedOrientations = setOf(
    ActivityInfo.SCREEN_ORIENTATION_LOCKED,
    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
    ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE,
    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
    ActivityInfo.SCREEN_ORIENTATION_SENSOR,
)

@Composable
fun BindPlayerSystemBars(
    fullscreen: Boolean,
    immersiveStatusBar: Boolean,
    ui: VideoPlayerUiStateHolder,
    portraitVideo: Boolean = false,
) {
    val activity = LocalContext.current as? Activity
    val tablet = isTabletDevice(LocalConfiguration.current.smallestScreenWidthDp)
    var inlineOrientation by ui.inlineOrientation
    val story = LocalPortraitMode.current?.active == true
    DisposableEffect(fullscreen, immersiveStatusBar, portraitVideo, tablet, story) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        if (fullscreen) {
            inlineOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            controller?.apply {
                systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                if (story) {
                    show(WindowInsetsCompat.Type.statusBars())
                    isAppearanceLightStatusBars = false
                    show(WindowInsetsCompat.Type.navigationBars())
                    isAppearanceLightNavigationBars = false
                } else hide(WindowInsetsCompat.Type.systemBars())
            }
            // 竖屏视频：保持竖屏全屏，铺满整屏；横屏视频仍走原来的横屏全屏。
            activity?.requestedOrientation = if (portraitVideo) {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            } else {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            }
        } else {
            if (immersiveStatusBar) {
                // 沉浸模式：半屏也不显示状态栏时间等信息，把状态栏一起藏掉；
                // 导航栏保留，手势条不受影响。
                controller?.apply {
                    systemBarsBehavior =
                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    show(WindowInsetsCompat.Type.navigationBars())
                    hide(WindowInsetsCompat.Type.statusBars())
                }
            } else {
                controller?.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            // 退出全屏后详情页要是被钉在某个方向，就只能退出视频重进才恢复旋转，
            // 所以在放开 systemBars 之后，只把仍被我们钉住的朝向还给系统。
            if (fullscreen) {
                val current = activity?.requestedOrientation
                activity?.requestedOrientation = if (current in playerForcedOrientations) {
                    if (tablet) ActivityInfo.SCREEN_ORIENTATION_USER
                    else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                } else {
                    inlineOrientation
                }
            }
        }
    }

}

@Composable
internal fun BindPlayerWindowBrightness(videoKey: String) {
    val window = (LocalContext.current as? Activity)?.window ?: return
    DisposableEffect(window, videoKey) {
        val originalBrightness = window.attributes.screenBrightness
        onDispose {
            if (window.attributes.screenBrightness != originalBrightness) {
                window.attributes = window.attributes.apply { screenBrightness = originalBrightness }
            }
        }
    }
}

@Composable
internal fun BindPlayerHdrWindow(outputMode: PlaybackVideoOutputMode) {
    val window = (LocalContext.current as? Activity)?.window ?: return
    if (outputMode == PlaybackVideoOutputMode.Standard) return
    DisposableEffect(window) {
        val previousColorMode = window.colorMode
        val previousFormat = window.attributes.format
        // HDR 输出沿用系统或视频手势设定的亮度，只切换色彩和像素格式。
        window.colorMode = ActivityInfo.COLOR_MODE_HDR
        window.setFormat(android.graphics.PixelFormat.RGBA_1010102)
        onDispose {
            window.colorMode = previousColorMode
            window.setFormat(previousFormat)
        }
    }
}
