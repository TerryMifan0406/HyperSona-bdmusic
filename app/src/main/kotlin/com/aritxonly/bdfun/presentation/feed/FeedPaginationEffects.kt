package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable

@Composable
internal fun FeedPaginationEffects(state: FeedState, loggedIn: Boolean, active: Boolean) {
    val visible = androidx.compose.runtime.rememberUpdatedState(active)
    val filter = "${state.type}:${state.filterMid}"
    var lastFilter by rememberSaveable { mutableStateOf(filter) }
    LaunchedEffect(filter) {
        if (lastFilter != filter) {
            lastFilter = filter
            state.listState.scrollToItem(0)
        }
    }
    LaunchedEffect(state, state.type, state.filterMid, loggedIn) {
        snapshotFlow {
            if (!visible.value || !loggedIn) return@snapshotFlow null
            val info = state.listState.layoutInfo
            val count = info.totalItemsCount
            val last = info.visibleItemsInfo.maxOfOrNull { it.index } ?: -1
            if (count > 0 && last >= 0 && last >= count - 2) last to count else null
        }.collect { trigger ->
            if (trigger != null && state.error == null) {
                state.loadMore(loggedIn)
            }
        }
    }

}
