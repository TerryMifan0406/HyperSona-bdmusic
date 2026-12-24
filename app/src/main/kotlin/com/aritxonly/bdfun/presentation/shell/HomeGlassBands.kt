package com.aritxonly.bdfun

import android.util.Log
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.ui.HomeTopBarHeight
import com.aritxonly.teakui.LocalTeakThemeMode
import com.aritxonly.teakui.ThemeMode
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import com.aritxonly.teakui.chrome.TeakPageMaterialFrom
import com.aritxonly.teakui.material.LocalTeakBackdrop
import com.aritxonly.teakui.navigation.TeakFloatingTabBarDefaults
import com.aritxonly.teakui.theme.TeakStyle
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop

internal data class HomeGlassBands(val top: LayerBackdrop, val bottom: LayerBackdrop)

@Composable
internal fun BoxScope.HomeGlassSources(settings: SettingsBindings, shell: MainShellState): HomeGlassBands? {
    // 同一签名包对照时，通过 log.tag.BdFunGlassLegacy=VERBOSE 在重启后回到整页采样。
    val compareBands = remember {
        Log.isLoggable("BdFunGlassBands", Log.VERBOSE) && !Log.isLoggable("BdFunGlassLegacy", Log.VERBOSE)
    }
    val pager = shell.navigation.pager
    if (!compareBands || LocalTeakThemeMode.current != ThemeMode.Hyper ||
        TeakStyle.fromStoredValue(settings.interfaceStyle) != TeakStyle.HyperOs4 ||
        !settings.blurEnabled || !settings.refractionEnabled || shell.backdrops.wideNavigation ||
        pager.settledPage != 0 || pager.isScrollInProgress || shell.ui.homeSection != 0 ||
        shell.ui.showSearch || shell.bottom.showBottomSearch || shell.bottom.bottomTabBarProgress.isRunning
    ) return null

    val window = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    val topInset = WindowInsets.statusBars.getTop(density)
    val bottomInset = WindowInsets.navigationBars.getBottom(density)
    val bands = with(density) {
        homeGlassGeometry(
            window.width, window.height, 600.dp.roundToPx(),
            topInset + HomeTopBarHeight.roundToPx(),
            bottomInset + (TeakFloatingTabBarDefaults.Height + TeakChromeDefaults.RaisedBottomBarExtra + 4.dp).roundToPx(),
            32.dp.roundToPx(),
        )
    } ?: return null
    val source = shell.backdrops.main
    val top = GlassBand(source, bands.top, bottom = false)
    val bottom = GlassBand(source, bands.bottom, bottom = true)
    return remember(top, bottom) { HomeGlassBands(top, bottom) }
}

/** 空节点只为 MIUIX 提供采样坐标，正文的显示列表由 HWUI 在同一帧复用。 */
@Composable
private fun BoxScope.GlassBand(source: LayerBackdrop, heightPx: Int, bottom: Boolean): LayerBackdrop {
    val layer = rememberGraphicsLayer()
    val buffer = remember(layer) {
        // Auto 会把显示列表展开到每个消费者，必须让区域自身成为离屏层。
        layer.apply {
            compositingStrategy = CompositingStrategy.Offscreen
            clip = true
        }
    }
    val band = rememberLayerBackdrop(buffer) {
        val origin = if (bottom) size.height - source.graphicsLayer.size.height else 0f
        translate(top = origin) { drawLayer(source.graphicsLayer) }
    }
    Spacer(
        Modifier.align(if (bottom) Alignment.BottomCenter else Alignment.TopCenter)
            .fillMaxWidth().height(with(LocalDensity.current) { heightPx.toDp() })
            .layerBackdrop(band),
    )
    return band
}

@Composable
internal fun HomeChromeSource(band: LayerBackdrop?, content: @Composable () -> Unit) {
    // Hyper 分段条取主题采样源，图标和背景取 LocalTeakBackdrop，二者必须同步。
    val source = band ?: LocalTeakBackdrop.current
    val hyper = LocalTeakThemeMode.current == ThemeMode.Hyper
    TeakPageMaterialFrom(if (hyper) source else null) {
        CompositionLocalProvider(LocalTeakBackdrop provides source, content = content)
    }
}
