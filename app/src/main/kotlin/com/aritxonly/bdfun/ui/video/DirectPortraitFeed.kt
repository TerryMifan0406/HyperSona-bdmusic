package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.PortraitFeedActivity
import com.aritxonly.bdfun.TeakOneTake
import com.aritxonly.bdfun.feature.video.application.PortraitFeedStateHolder
import com.aritxonly.bdfun.feature.video.application.VideoBrowsingStateHolder

@Composable
internal fun rememberDirectPortraitFeed(browsing: VideoBrowsingStateHolder, settings: SettingsBindings): PortraitFeedStateHolder? {
    // 屏蔽竖屏模式：不创建信息流、不接预加载器，直接当作没有竖屏入口。
    if (settings.portraitModeDisabled) return null
    if (TeakOneTake.findActivity(LocalContext.current) !is PortraitFeedActivity) return null
    val source = LocalVideoPageState.current.dependencies.portrait.preloader.feed
    val feed = remember(browsing) {
        PortraitFeedStateHolder(source).apply { browsing.state.value.current?.video?.let(::start) }
    }
    val items by feed.items.collectAsState()
    if (items.isEmpty()) {
        var failed by remember { mutableStateOf(false) }
        if (!failed) LaunchedEffect(feed) { failed = !feed.append() }
        Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(failed) {
            detectVerticalDragGestures(onDragEnd = { if (failed) failed = false }, onVerticalDrag = { _, _ -> })
        }, contentAlignment = Alignment.Center) {
            if (failed) Text("加载失败，上滑或点击重试", color = Color.White,
                modifier = Modifier.clickable(interactionSource = null, indication = null) { failed = false }.padding(16.dp))
            else TeakBareTheme(settings) { _, _ -> PageCenteredLoading() }
        }
    }
    return feed
}
