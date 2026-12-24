package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.domain.DynamicFeedTab
import com.aritxonly.bdfun.core.model.feed.FeedItem
import com.aritxonly.bdfun.feature.feed.presentation.FeedState

/**
 * UP 页的卡片要跟着当前分段（全部 / 视频 / 番剧）走。
 *
 * 服务端的分类与 host_mid 互斥（见 `docs/HYPERPILI_DYNAMIC_ALIGNMENT.md`），
 * 所以 UP 页拿到的是该 UP 的完整动态流，分类在这里按附件特征筛：
 * 视频动态带 video / 合集 / 充电标记，番剧动态带 PGC 卡。
 */
internal fun feedItemsForTab(tabKey: String, items: List<FeedItem>): List<FeedItem> = when (tabKey) {
    DynamicFeedTab.Video.key -> items.filter {
        it.video != null || it.isCollection || it.isCharge
    }
    DynamicFeedTab.Pgc.key -> items.filter {
        it.pgcSeasonId > 0L || it.pgcCover.isNotBlank() || it.pgcTitle.isNotBlank()
    }
    else -> items
}

/** 分类筛空了时的提示；「全部」不需要它。 */
internal fun tabEmptyText(tabKey: String): String? = when (tabKey) {
    DynamicFeedTab.Video.key -> "这个 UP 暂时没有视频动态"
    DynamicFeedTab.Pgc.key -> "这个 UP 暂时没有番剧动态"
    else -> null
}

/** 退出 UP 模式：回到这一页自己的分类（全部/视频/番剧），而不是一律切成「全部」。 */
internal suspend fun FeedState.exitUpFocus(tabKey: String, loggedIn: Boolean) {
    if (filterMid == null) return
    switchTo(tabKey, loggedIn)
}
