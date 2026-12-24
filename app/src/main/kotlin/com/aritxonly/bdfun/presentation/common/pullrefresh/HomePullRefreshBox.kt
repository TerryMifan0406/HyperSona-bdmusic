package com.aritxonly.bdfun.presentation.common.pullrefresh

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.aritxonly.bdfun.feature.home.presentation.AppPullToRefresh
import com.aritxonly.bdfun.feature.home.presentation.NativeRefreshToTopEffect
import kotlinx.coroutines.launch

@Composable
internal fun HomePullRefreshBox(
    refreshing: Boolean,
    topPadding: Dp,
    scrollToTop: suspend () -> Unit,
    onRefresh: suspend () -> Unit,
    modifier: Modifier = Modifier,
    refreshRequest: Int = 0,
    content: @Composable (Modifier) -> Unit,
) {
    val scope = rememberCoroutineScope()
    NativeRefreshToTopEffect(refreshRequest, { refreshing }, scrollToTop, onRefresh)
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    AppPullToRefresh(
        isRefreshing = refreshing, onRefresh = { scope.launch { onRefresh() } },
        modifier = modifier, contentPadding = PaddingValues(top = statusTop + topPadding),
    ) { content(Modifier) }
}
