package com.aritxonly.bdfun

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.DisposableEffect
import com.aritxonly.bdfun.ui.findHostActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.aritxonly.bdfun.ui.MineTopAppBar
import com.aritxonly.teakui.chrome.ProgressiveTopBarMaterial

/** 渐进模糊和按钮都位于采样树外；宽屏顶栏仅保留模糊，设置入口属于不采样的资料栏。 */
@Composable
internal fun BoxScope.MainMineChrome(shell: MainShellState, pageFloat: () -> Float, minePageIndex: Int) {
    val visible by remember(pageFloat, minePageIndex) {
        androidx.compose.runtime.derivedStateOf { pageFloat() > minePageIndex - 0.99f }
    }
    val context = LocalContext.current
    if (visible) DisposableEffect(context) {
        val window = context.findHostActivity()?.window
        val previous = window?.isStatusBarContrastEnforced
        // 主窗口已由 enableEdgeToEdge 铺满；只在我的页去掉系统额外蒙层。
        window?.isStatusBarContrastEnforced = false
        onDispose { if (previous != null) window?.isStatusBarContrastEnforced = previous }
    }
    // 换页淡出时半透明层要撑到材质高度，否则底部那段模糊会被裁成一条硬边。
    val density = LocalDensity.current
    var materialHeightPx by remember { mutableIntStateOf(0) }
    Box(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .placeVisibleChrome { visible }
            .then(
                if (materialHeightPx > 0) {
                    Modifier.height(with(density) { materialHeightPx.toDp() })
                } else {
                    Modifier
                },
            )
            .graphicsLayer {
                val page = pageFloat()
                translationX = (minePageIndex - page) * size.width
                alpha = (page - (minePageIndex - 1f)).coerceIn(0f, 1f)
            },
    ) {
        ProgressiveTopBarMaterial(scrollProgress = shell.chrome.mine.materialProgress,
            onMaterialHeightPx = { px -> if (px != materialHeightPx) materialHeightPx = px },
            modifier = Modifier.fillMaxWidth(),
        ) {
            MineTopAppBar(showSettings = true) { navigateToSettings(context) }
        }
    }
}
