package com.aritxonly.bdfun.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Rect
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.snapshotFlow
import com.aritxonly.bdfun.VideoActivity
import com.aritxonly.bdfun.discardTransitionParents
import com.aritxonly.bdfun.finishBrowsingReplacement
import com.aritxonly.bdfun.returnToTransitionParent
import com.aritxonly.bdfun.VideoBrowsingHandoff
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.feature.video.application.VideoBrowsingState
import com.aritxonly.bdfun.feature.video.application.VideoReturnAnchor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

internal fun captureVideoReturnAnchor(
    activity: VideoActivity, sourceKey: String, bounds: Rect, list: LazyListState,
): VideoReturnAnchor? {
    if (bounds.isEmpty) return null
    val window = activity.windowManager.currentWindowMetrics.bounds
    return VideoReturnAnchor(
        sourceKey, bounds.left, bounds.top, bounds.right, bounds.bottom,
        activity.display?.rotation ?: -1, window.width(), window.height(),
        list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset,
    )
}

@Composable
internal fun rememberBrowsingDetailList(video: VideoItem, anchor: VideoReturnAnchor?): LazyListState =
    key(video.bvid, video.aid) {
        val list = rememberLazyListState(anchor?.firstItem ?: 0, anchor?.itemOffset ?: 0)
        LaunchedEffect(list, anchor) {
            if (anchor == null) return@LaunchedEffect
            // 相关推荐异步填入时，初始索引可能已被短列表夹到顶部。
            val ready = withTimeoutOrNull(1200L) {
                snapshotFlow { list.layoutInfo.totalItemsCount }.first { it > anchor.firstItem }
            }
            if (ready != null && !list.isScrollInProgress) {
                list.scrollToItem(anchor.firstItem, anchor.itemOffset)
            }
        }
        list
    }

internal fun navigateBackInVideoSession(
    activity: VideoActivity?, snapshot: VideoBrowsingState, fallback: () -> Unit,
) {
    if (activity == null || activity.isInPictureInPictureMode || activity.isFinishing) {
        fallback()
        return
    }
    val anchor = snapshot.restoredAnchor?.takeIf { it.matchesWindow(activity) }
    if (anchor != null && activity.returnToTransitionParent(snapshot)) return
    val systemReturn = {
        val destination = Intent(activity, VideoActivity::class.java).apply {
            activity.intent?.extras?.let { putExtras(it) }
            VideoBrowsingHandoff.attach(this, snapshot.copy(restoredAnchor = anchor))
        }
        try {
            activity.startActivity(destination)
            activity.finishBrowsingReplacement()
        } catch (_: ActivityNotFoundException) {
            fallback()
        }
    }
    systemReturn()
}

private fun VideoReturnAnchor.matchesWindow(activity: VideoActivity): Boolean {
    val viewport = activity.windowManager.currentWindowMetrics.bounds
    return rotation == (activity.display?.rotation ?: -1) &&
        windowWidth == viewport.width() && windowHeight == viewport.height()
}
