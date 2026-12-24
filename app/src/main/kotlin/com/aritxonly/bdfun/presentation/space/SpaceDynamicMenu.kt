package com.aritxonly.bdfun

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import com.aritxonly.bdfun.core.domain.DynamicReportReason
import com.aritxonly.bdfun.core.model.feed.FeedItem
import com.aritxonly.bdfun.ui.DynamicReportDialog
import com.aritxonly.bdfun.ui.FeedCardMenuHost
import com.aritxonly.bdfun.ui.showToast
import com.aritxonly.teakui.navigation.TeakMorphMenuState

/**
 * 空间动态卡片的省略号/长按菜单：和首页动态共用同一套 [FeedCardMenuHost]。
 * 省略号用每张卡自己的锚点，长按用页面级点锚点（从手指位置长出来）。
 */
internal class SpaceDynamicMenuState {
    var item by mutableStateOf<FeedItem?>(null)
    var menu by mutableStateOf<TeakMorphMenuState?>(null)
    var report by mutableStateOf<FeedItem?>(null)
    val pointMenu = TeakMorphMenuState()
    var point by mutableStateOf(Offset.Zero)
    var pendingOpen by mutableStateOf(false)

    fun open(item: FeedItem, menuState: TeakMorphMenuState) {
        this.item = item
        menu = menuState
    }

    fun longPress(item: FeedItem, at: Offset) {
        point = at
        this.item = item
        menu = pointMenu
        pendingOpen = true
    }

    fun dismiss() {
        item = null
        menu = null
    }
}

/**
 * 菜单宿主 + 举报弹窗。必须挂在 Activity 的 menuOverlay（玻璃采集层之外），
 * 放进页面内容里会让面板自己采样到自己，RenderThread 直接栈溢出（见 AGENTS 已知坑）。
 */
@Composable
internal fun SpaceDynamicMenuHost(
    state: SpaceDynamicMenuState,
    onReport: (FeedItem, DynamicReportReason) -> Unit,
) {
    val context = LocalContext.current
    // 长按锚点先组合一帧，再让形变面板从手指位置展开（和首页同一时序）。
    if (state.point != Offset.Zero) {
        com.aritxonly.teakui.navigation.TeakMorphPointAnchor(state.pointMenu, state.point)
    }
    LaunchedEffect(state.pendingOpen) {
        if (state.pendingOpen) {
            androidx.compose.runtime.withFrameNanos { }
            androidx.compose.runtime.withFrameNanos { }
            state.pointMenu.openWithAnchorCopy(false)
            state.pendingOpen = false
        }
    }
    FeedCardMenuHost(
        item = state.item,
        menuState = state.menu,
        onDismiss = state::dismiss,
        onReport = { state.report = it },
        onMessage = { context.showToast(it) },
    )
    val target = state.report ?: return
    DynamicReportDialog(
        item = target,
        onDismiss = { state.report = null },
        onSubmit = { reason ->
            onReport(target, reason)
            state.report = null
        },
    )
}
