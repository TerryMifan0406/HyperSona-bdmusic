package com.aritxonly.bdfun

import android.graphics.Color
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge

internal fun VideoActivity.applyVideoEdgeToEdge() {
    // 分栏的底色铺到窗口边缘，系统栏不能另外盖上一条实色。
    enableEdgeToEdge(
        statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { usesDarkPageTheme() },
    )
    window.isNavigationBarContrastEnforced = false
}
