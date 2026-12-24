package com.aritxonly.bdfun

import android.os.PowerManager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import com.aritxonly.bdfun.core.model.home.HomeChannel
import com.aritxonly.bdfun.feature.home.presentation.HomeFeedState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/** 只预取首屏数据，不在后台创建图片、播放器和轮播组件。 */
@Composable
internal fun WarmHomeNeighbors(
    pager: PagerState,
    channels: List<HomeChannel>,
    home: HomeFeedState,
    active: Boolean,
) {
    val context = LocalContext.current
    val window = LocalWindowInfo.current
    val foreground = rememberUpdatedState(active)
    LaunchedEffect(pager, channels, home, context, window) {
        val power = context.getSystemService(PowerManager::class.java)
        val attempted = mutableSetOf<HomeChannel>()
        val host = this
        snapshotFlow {
            val index = pager.settledPage
            val current = channels.getOrNull(index)
            if (current != null && foreground.value && window.isWindowFocused &&
                !pager.isScrollInProgress && !current.busy(home)
            ) index else null
        }.collectLatest { index ->
            if (index == null) return@collectLatest
            for (adjacent in listOf(index + 1, index - 1)) {
                val channel = channels.getOrNull(adjacent) ?: continue
                if (channel in attempted) continue
                delay(1200)
                if (power?.isPowerSaveMode == true) return@collectLatest
                attempted += channel
                // 开始后由分页宿主持有，用户划到该页时可复用进行中的请求。
                host.launch { channel.warm(home) }
            }
        }
    }
}

private fun HomeChannel.busy(home: HomeFeedState): Boolean = when (this) {
    HomeChannel.Recommend -> home.gridState.isScrollInProgress || home.loading || home.refreshing || home.loadingMore
    HomeChannel.Playlist, HomeChannel.Local, HomeChannel.Live, HomeChannel.Popular, HomeChannel.Bangumi, HomeChannel.Cinema -> false
}

private suspend fun HomeChannel.warm(home: HomeFeedState) {
    when (this) {
        HomeChannel.Recommend -> home.ensureLoaded()
        HomeChannel.Playlist, HomeChannel.Local, HomeChannel.Live, HomeChannel.Popular, HomeChannel.Bangumi, HomeChannel.Cinema -> Unit
    }
}
