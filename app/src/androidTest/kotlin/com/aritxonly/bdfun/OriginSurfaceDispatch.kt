package com.aritxonly.bdfun

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.ui.TeakBareTheme
import com.aritxonly.teakui.adapter.LocalThemeAdapter
import com.aritxonly.teakui.adapter.TeakPageMaterialSource
import com.aritxonly.teakui.adapter.ThemeAdapter
import com.aritxonly.teakui.adapter.ThemeImplementation
import com.aritxonly.teakui.material.TeakGlassSurface
import com.aritxonly.teakui.systemMaterial
import java.util.concurrent.CountDownLatch

/** 覆盖相同调用在带标记和无标记时的实际路由，也验证 null 采样源不会被父级补回。 */
@OptIn(ThemeImplementation::class)
internal fun checkOriginSurfaceDispatch(activity: SettingsActivity, rendered: CountDownLatch) {
    activity.setContent {
        TeakBareTheme(AppGraph.settings) { _, _ ->
            val delegate = LocalThemeAdapter.current
            val rounded = RoundedCornerShape(12.dp)
            val custom = object : Shape by rounded {}
            for (marked in listOf(false, true)) {
                val probe = object : ThemeAdapter by delegate {
                    @Composable override fun glassSurface(shape: Shape, source: TeakPageMaterialSource?, tint: Color?,
                        neutral: Boolean, panel: Boolean, recipe: @Composable () -> Modifier): Modifier {
                        check(source == null && neutral && !panel && tint == null)
                        val surface = delegate.glassSurface(shape, source, tint, neutral, panel) {
                            error("Origin 玻璃回落到了 Hyper 配方")
                        }
                        androidx.compose.runtime.LaunchedEffect(Unit) { rendered.countDown() }
                        return surface
                    }
                }
                CompositionLocalProvider(LocalThemeAdapter provides probe) {
                    val base = Modifier.padding(top = if (marked) 100.dp else 48.dp).size(80.dp, 40.dp)
                    TeakGlassSurface(if (marked) base.systemMaterial() else base, shape = if (marked) custom else rounded, backdrop = null) {}
                }
            }
        }
    }
}
