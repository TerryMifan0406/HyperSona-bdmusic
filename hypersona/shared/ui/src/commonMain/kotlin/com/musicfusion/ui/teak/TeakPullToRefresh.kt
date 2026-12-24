package com.musicfusion.ui.teak

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * TeakUI-styled pull-to-refresh container shared by Android content pages.
 *
 * The Material indicator remains interactive while the content behind it uses
 * the normal nested-scroll path, so LazyColumn/LazyVerticalGrid keep fling and
 * overscroll behavior unchanged.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeakPullToRefreshBox(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    indicatorTopPadding: Dp = 0.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    if (!enabled) {
        Box(
            modifier = modifier,
            contentAlignment = Alignment.TopStart,
            content = content,
        )
        return
    }

    val colors = LocalTeakColors.current
    val state = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier,
        state = state,
        contentAlignment = Alignment.TopStart,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = state,
                isRefreshing = isRefreshing,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = indicatorTopPadding),
                containerColor = colors.surfaceContainer,
                color = colors.primary,
            )
        },
        content = content,
    )
}
