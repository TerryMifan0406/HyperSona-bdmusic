package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import com.aritxonly.bdfun.feature.home.presentation.NativeRefreshToTopEffect
import kotlinx.coroutines.flow.first

@Composable
internal fun FeedRefreshEffect(
    state: FeedState, loggedIn: Boolean, refreshTick: Int, active: Boolean,
    showRefresh: androidx.compose.runtime.MutableState<Boolean>,
) {
    val currentActive = rememberUpdatedState(active)
    LaunchedEffect(state, loggedIn) {
        snapshotFlow { currentActive.value }.first { it }
        state.ensureLoaded(loggedIn)
    }
    NativeRefreshToTopEffect(
        request = refreshTick,
        isBusy = { !active || state.refreshing || state.loading },
        scrollToTop = { state.listState.animateScrollToItem(0) },
        refresh = {
            val show = state.filterMid == null
            if (show) showRefresh.value = true
            try { state.refresh(loggedIn) } finally { if (show) showRefresh.value = false }
        },
    )
}
