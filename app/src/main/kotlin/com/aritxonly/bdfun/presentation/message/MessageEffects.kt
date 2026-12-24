package com.aritxonly.bdfun.ui

import androidx.compose.runtime.*
import com.aritxonly.bdfun.feature.message.application.MessageFeedStateHolder
import com.aritxonly.bdfun.feature.message.application.MessageReadReceipts
import com.aritxonly.bdfun.feature.message.application.MessageSessionsStateHolder

/**
 * 消息页只在进入时自动加载一次；从回复页/收到的赞页返回不再重载，
 * 需要新数据时由用户下拉刷新。首次加载不显示下拉指示器。
 */
@Composable
internal fun MessageSessionsEffects(
    controller: MessageSessionsStateHolder,
    loggedIn: Boolean,
    ui: MessageSessionsPresentationStateHolder,
    menu: MessageSessionMenuStateHolder,
    scope: kotlinx.coroutines.CoroutineScope,
    receipts: MessageReadReceipts = MessageReadReceipts,
) {
    val chrome = LocalPageChromeState.current
    LaunchedEffect(controller, loggedIn) {
        if (!loggedIn) {
            controller.reset()
        } else if (controller.state.value.sessions.isEmpty()) {
            controller.load()
        }
    }
    LaunchedEffect(controller) {
        var applied = 0L
        receipts.latest.collect { receipt ->
            // 私信页读完会把服务端标已读；这里只同步列表本地角标，不重新拉整页。
            if (receipt != null && receipt.revision > applied) {
                applied = receipt.revision
                controller.markSessionRead(receipt.sessionId)
            }
        }
    }
    LaunchedEffect(controller, chrome.readAllRequest) {
        if (ui.consumedReadAll == chrome.readAllRequest) return@LaunchedEffect
        ui.consumedReadAll = chrome.readAllRequest
        if (!loggedIn) return@LaunchedEffect
        menu.confirmRead = true
    }
}

@Composable
internal fun MessageFeedEffects(controller: MessageFeedStateHolder, ui: MessageFeedPresentationStateHolder, scope: kotlinx.coroutines.CoroutineScope) {
    // 切换 tab 只为还没加载过的 tab 拉一次；返回本页不再自动重载。
    LaunchedEffect(controller, ui.tab) {
        val key = if (ui.tab == 1) 0 else ui.tab
        if (!controller.state.value.itemsByTab.containsKey(key)) controller.loadPage(key)
    }
}
