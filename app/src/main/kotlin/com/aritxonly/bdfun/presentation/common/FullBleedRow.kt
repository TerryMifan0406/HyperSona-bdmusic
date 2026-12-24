package com.aritxonly.bdfun.presentation.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.offset
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 页面横向卡片行：首卡保持页面左边距，视口向左右扩到屏幕边缘。
 *
 * 默认位置和竖向列表一致（左侧留 [sidePadding]），但右侧不受网格 padding 影响：
 * 最后一张卡被屏幕边缘自然裁切；左右滑动时也是被屏幕边缘裁切。
 */
@Composable
internal fun FullBleedRow(
    sidePadding: Dp,
    modifier: Modifier = Modifier,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.spacedBy(8.dp),
    endPadding: Dp = sidePadding,
    verticalPadding: Dp = 0.dp,
    content: LazyListScope.() -> Unit,
) {
    Box(modifier) {
        LazyRow(
            modifier = Modifier
                .layout { measurable, constraints ->
                    val start = sidePadding.roundToPx()
                    val row = measurable.measure(constraints.offset(horizontal = start + endPadding.roundToPx()))
                    layout(constraints.maxWidth, row.height) { row.placeRelative(-start, 0) }
                },
            horizontalArrangement = horizontalArrangement,
            contentPadding = PaddingValues(
                start = sidePadding,
                top = verticalPadding,
                bottom = verticalPadding,
            ),
        ) {
            content()
        }
    }
}
