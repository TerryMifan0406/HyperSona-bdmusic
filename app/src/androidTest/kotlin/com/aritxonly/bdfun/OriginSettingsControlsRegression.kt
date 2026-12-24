package com.aritxonly.bdfun

import android.app.Instrumentation
import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import com.aritxonly.bdfun.core.model.feed.FeedItem
import com.aritxonly.bdfun.core.model.feed.FeedItemAuthor
import com.aritxonly.bdfun.core.model.feed.FeedCounts
import com.aritxonly.bdfun.core.navigation.Route

internal fun originSheetTestRoute(): Route.Feed {
    val item = FeedItem("0", FeedItemAuthor("bdFun", "", 0L), "", "动态详情", emptyList(), null, FeedCounts(0, 0, 0))
    return Route.Feed(item.id, item)
}

internal fun verifyOriginFontSlider(test: Instrumentation, node: AccessibilityNodeInfo, screenshot: () -> Unit) {
    val original = AppGraph.settings.fontScale
    val target = if (original > 1.1f) .9f else 1.1f
    try {
        val args = Bundle().apply { putFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE, target) }
        check(node.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.id, args))
        val deadline = SystemClock.uptimeMillis() + 5000
        while (kotlin.math.abs(AppGraph.settings.fontScale - target) > .01f && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(50)
        check(kotlin.math.abs(AppGraph.settings.fontScale - target) <= .01f)
        screenshot()
    } finally {
        test.runOnMainSync { AppGraph.settings.fontScale = original }
    }
}
