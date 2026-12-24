package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.navigation.TeakPagerTabs

@Composable
internal fun MessageSessionTabs(ui: MessageSessionsPresentationStateHolder) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(
            // 和上面的快捷入口卡片再拉开一点，避免两个圆角块贴在一起。
            top = 14.dp, bottom = 14.dp,
            start = if (com.aritxonly.teakui.theme.TeakUiStyle.isClassic) 16.dp else 0.dp,
        ),
        contentAlignment = Alignment.CenterStart,
    ) {
        TeakPagerTabs(
            options = listOf("全部", "我关注的人"), selected = ui.tabIndex,
            onSelect = { ui.tabIndex = it }, itemWidth = 96.dp,
            backdrop = null, plain = false,
        )
    }
}
