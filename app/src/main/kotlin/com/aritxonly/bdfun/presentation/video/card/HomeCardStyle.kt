package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.teakContainerShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp

/** 保留首页小卡与历史/收藏复用卡片的原尺寸。 */
internal val FeedCardShape: Shape
    @Composable get() = teakContainerShape(16.dp)
internal val TitleBlockHeight = 36.dp
