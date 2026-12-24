package com.aritxonly.bdfun.ui


import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.navigation.TeakPagerTabs
import com.aritxonly.teakui.navigation.TeakTabIndicatorStyle

internal val VideoTabRowHeight = 52.dp

@Composable
fun VideoDetailTabs(
    labels: List<String>, selected: Int, onSelect: (Int) -> Unit, itemWidth: androidx.compose.ui.unit.Dp = 80.dp,
) {
    TeakPagerTabs(
        options = labels, selected = selected, onSelect = onSelect, itemWidth = itemWidth,
        indicatorStyle = TeakTabIndicatorStyle.NeutralPill,
        flatBackgroundColor = com.aritxonly.teakui.theme.LocalTeakContentColors.current.groupedBackground,
    )
}

@Composable
fun androidx.compose.foundation.layout.BoxScope.VideoPageTabs(
    layout: VideoActivityLayout, playerBottomPx: () -> Float,
    pager: androidx.compose.foundation.pager.PagerState, onSelect: (Int) -> Unit,
    danmakuOn: Boolean, onOpenInput: () -> Unit, onToggleDanmaku: () -> Unit,
    commentCount: Long = 0L,
) {
    val pageOverlayAlpha = layout.overlayAlpha
    val paneLayout = layout.paneLayout
    val splitPanes = layout.splitPanes
    val statusBarDp = layout.statusBarTop
    // 「评论 406」比「简介」宽，两格等宽后按分栏/竖屏分别加宽；读取 0 时退回纯「评论」，
    // 既不会闪一下「评论 0」，也不会在数据到达时让标签宽度跳变（字号与宽度都按最宽状态定）。
    val tabs = androidx.compose.runtime.remember(commentCount) {
        listOf("简介", videoCommentTabLabel(commentCount))
    }
    // 78/68 是按「评论 9999.9万」这类最坏文案量出来的：单格 80dp 留一点余量，
    // 分栏时详情栏最窄 360dp，70dp 两格加弹幕控件仍能排下。
    val tabItemWidth = if (splitPanes) 70.dp else 80.dp
    val tabsModifier = Modifier
        .align(if (splitPanes) Alignment.TopEnd else Alignment.TopStart)
        .then(if (splitPanes) Modifier.width(paneLayout.detailsWidthDp.dp) else Modifier.fillMaxWidth())
        .graphicsLayer {
            alpha = pageOverlayAlpha
            translationY = if (splitPanes) 0f else playerBottomPx()
        }
    val tabsRow: @Composable () -> Unit = {
        Row(
            modifier = Modifier.fillMaxWidth()
                .padding(top = if (splitPanes) statusBarDp else 0.dp)
                .height(VideoTabRowHeight)
                .padding(horizontal = if (splitPanes) 8.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VideoDetailTabs(tabs, pager.currentPage, onSelect, tabItemWidth)
            VideoDanmakuActions(splitPanes, danmakuOn, onOpenInput, onToggleDanmaku)
        }
    }
    Box(tabsModifier) { tabsRow() }
}

@Composable
private fun RowScope.VideoDanmakuActions(
    compact: Boolean, danmakuOn: Boolean, onOpenInput: () -> Unit, onToggleDanmaku: () -> Unit,
) {
    Spacer(Modifier.weight(1f))
    VideoDanmakuControl(compact, danmakuOn, onOpenInput, onToggleDanmaku)
}

/**
 * Tab 上的评论标签文案。
 *
 * 数字口径跟播放量/弹幕数一致走 [com.aritxonly.bdfun.core.common.formatCount]（≥1万转「万/亿」），
 * 但去掉单位前的空格和没意义的 `.0`：Tab 每格只有 80dp，13sp 的「1.2 万」容易折行，
 * 「10.0万」也不如「10万」干净。
 * [count] 为 0 或负数（详情未加载、接口没给 stat.reply）时只出「评论」，
 * 避免先闪一个「评论 0」再跳成真实值。
 */
fun videoCommentTabLabel(count: Long): String {
    if (count <= 0L) return "评论"
    val compact = com.aritxonly.bdfun.core.common.formatCount(count)
        .replace(" ", "")
        .replace(".0万", "万")
        .replace(".0亿", "亿")
    return "评论 $compact"
}
