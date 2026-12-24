package com.aritxonly.bdfun.feature.home.presentation

import androidx.compose.foundation.layout.BoxWithConstraints

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import com.aritxonly.bdfun.core.model.video.VideoItem
import top.yukonga.miuix.kmp.utils.LocalOverScrollState
import top.yukonga.miuix.kmp.utils.OverScrollState

@Composable
fun HomeScreen(
    state: HomeFeedState,
    onOpenVideo: (VideoItem) -> Unit,
    cardStyle: Int = 0,
    autoPlay: HomeLargeCardAutoPlay = HomeLargeCardAutoPlay(),
    host: HomePresentationHost,
    interactive: Boolean = true,
) {
    val scope = rememberCoroutineScope()
    val ui = remember { HomePresentationStateHolder() }
    val overScrollState = remember { OverScrollState() }
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val largeCards = cardStyle == 1
    HomeInstanceEffect(host)
    HomeFeedEffects(state)
    val focused = interactive && androidx.compose.ui.platform.LocalWindowInfo.current.isWindowFocused
    HomeExposureEffect(state, focused && ui.actionVideo == null)
    HomeLargeCardAutoPlayEffect(state, ui, enabled = largeCards && autoPlay.enabled && focused)
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        if (ui.pressPoint != androidx.compose.ui.geometry.Offset.Zero) {
            com.aritxonly.teakui.navigation.TeakMorphPointAnchor(ui.pointMenuState, ui.pressPoint)
        }
        androidx.compose.runtime.CompositionLocalProvider(
            LocalHomeBlurredBvids provides state.blurredBvids,
            LocalHomeUndoAction provides state::undoDismiss,
            LocalHomeUndoMessages provides state.undoMessages,
            LocalOverScrollState provides overScrollState,
        ) {
            com.aritxonly.bdfun.feature.home.presentation.AppPullToRefresh(
                isRefreshing = state.refreshing,
                onRefresh = { scope.launch { state.refresh() } },
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(top = host.topBarHeight + statusBarTop),
            ) {
                HomeVideoGrid(
                    state, largeCards, autoPlay,
                    maxWidth, maxHeight, statusBarTop,
                    ui, scope, onOpenVideo, host,
                )
            }
            HomeFeedStatus(state, scope, host)
        }
    }
    androidx.compose.runtime.LaunchedEffect(ui.openPointMenu, state.menuVideo) {
        if (ui.openPointMenu) {
            androidx.compose.runtime.withFrameNanos { }
            androidx.compose.runtime.withFrameNanos { }
            ui.pointMenuState.openWithAnchorCopy(false)
            ui.openPointMenu = false
        }
    }
}

@Composable
private fun HomeInstanceEffect(host: HomePresentationHost, interactive: Boolean = true) {
    androidx.compose.runtime.DisposableEffect(Unit) {
        host.onEnter()
        onDispose {
            host.onExit()
        }
    }
}
