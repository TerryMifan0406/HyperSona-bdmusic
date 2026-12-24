package com.aritxonly.bdfun.feature.home.presentation

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.chrome.TeakLoadingLabelStyle
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val AppRefreshTexts = listOf("下拉刷新", "松手刷新", "正在刷新...", "刷新成功")

@Composable
fun AppPullToRefresh(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable () -> Unit,
) {
    PullToRefresh(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier,
        contentPadding = contentPadding,
        color = MiuixTheme.colorScheme.onBackgroundVariant,
        refreshTexts = AppRefreshTexts,
        refreshTextStyle = TeakLoadingLabelStyle,
        content = content,
    )
}
