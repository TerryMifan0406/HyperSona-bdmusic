package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Density
import com.aritxonly.teakui.chrome.TeakPageMaterialFrom
import com.aritxonly.teakui.material.LocalTeakBackdrop
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop

/** 回复框始终采样同一底片，楼中楼只覆盖实际绘制到的位置。 */
@Composable
fun BoxScope.CommentThreadBackdropLayers(
    threadVisible: Boolean,
    thread: @Composable BoxScope.() -> Unit,
    foreground: @Composable BoxScope.() -> Unit,
) {
    val pageBackdrop = LocalTeakBackdrop.current
    val threadBackdrop = rememberLayerBackdrop()
    val composite = remember(pageBackdrop, threadBackdrop) {
        CommentThreadCompositeBackdrop(pageBackdrop, threadBackdrop)
    }
    val capture = if (threadVisible) Modifier.layerBackdrop(threadBackdrop) else Modifier
    Box(Modifier.matchParentSize().then(capture), content = thread)
    val samplingBackdrop = if (pageBackdrop != null || threadVisible) composite else null
    // 回复框在两个录制层之外，避免玻璃把自身录入底片。
    CompositionLocalProvider(LocalTeakBackdrop provides samplingBackdrop) {
        TeakPageMaterialFrom(samplingBackdrop) { foreground() }
    }
}

private class CommentThreadCompositeBackdrop(private val page: Backdrop?, private val thread: Backdrop) : Backdrop {
    override val isCoordinatesDependent: Boolean get() = true
    override val backdropCoordinates: LayoutCoordinates?
        get() = page?.backdropCoordinates ?: thread.backdropCoordinates

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
        downscaleFactor: Float,
    ) {
        if (page != null) with(page) { drawBackdrop(density, coordinates, layerBlock, downscaleFactor) }
        with(thread) { drawBackdrop(density, coordinates, layerBlock, downscaleFactor) }
    }
}
