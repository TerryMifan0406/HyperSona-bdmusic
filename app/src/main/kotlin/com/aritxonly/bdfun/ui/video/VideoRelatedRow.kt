package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.data.VideoItem

internal val LocalRelatedVideoTransition =
    staticCompositionLocalOf<((VideoItem, android.graphics.Rect?, Float, Boolean) -> Unit)?> { null }

/**
 * 相关推荐 / 空间投稿共用的视频行。
 *
 * 直接复用搜索结果页的 [SearchResultRow]：同一套布局、同一个一镜到底起飞点，
 * 不再维护第二份行 UI——两处必然长得一样、动画也走同一条系统路径。
 */
@Composable
internal fun RelatedRow(
    item: VideoItem,
    onClick: () -> Unit,
    /** 空间投稿页传发布时间，用来顶掉底部的 UP 名字；视频页相关推荐不传。 */
    metaLabel: String? = null,
    /** 视频页由外层列表控制左右留白时为 16dp；空间投稿页已自己给过留白，传 0。 */
    horizontalPadding: Dp = 16.dp,
    animateOpen: Boolean = true,
    fromPlaybackEnd: Boolean = false,
    isSubmission: Boolean = false,
) {
    val context = LocalContext.current
    val oneTake = rememberOneTakeAnchor()
    val browsingTransition = LocalRelatedVideoTransition.current
    // 与搜索结果行保持一致的圆角基准。
    val radiusPx = with(LocalDensity.current) { 10.dp.toPx() }
    Box(Modifier.fillMaxWidth().padding(horizontal = horizontalPadding)) {
        SearchResultRow(
            video = item,
            onClick = {
                when {
                    !animateOpen -> onClick()
                    browsingTransition != null -> browsingTransition(item, oneTake.screenRect(), radiusPx, fromPlaybackEnd)
                    else -> oneTake.open(context, item, radiusPx, fallback = onClick)
                }
            },
            modifier = oneTake.modifier,
            // 投稿页将日期放在作者行；相关推荐放在播放量行。
            showDate = metaLabel == null,
            metaLabel = metaLabel,
            coverOptions = SearchCoverOptions(isSubmission = isSubmission),
        )
    }
}
