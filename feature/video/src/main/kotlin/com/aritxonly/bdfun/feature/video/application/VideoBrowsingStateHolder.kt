package com.aritxonly.bdfun.feature.video.application

import com.aritxonly.bdfun.core.model.video.VideoItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class VideoReturnAnchor(
    val sourceKey: String,
    val left: Int, val top: Int, val right: Int, val bottom: Int,
    val rotation: Int, val windowWidth: Int, val windowHeight: Int,
    val firstItem: Int, val itemOffset: Int,
)

data class VideoVisit(
    val video: VideoItem, val visitedAtMs: Long, val forceAutoPlay: Boolean,
    val returnAnchor: VideoReturnAnchor? = null,
) {
    val key get() = video.bvid.ifBlank { "av${video.aid}" }
}

data class VideoBrowsingState(
    val visits: List<VideoVisit> = emptyList(),
    val backStack: List<VideoVisit> = emptyList(),
    val restoredAnchor: VideoReturnAnchor? = null,
) {
    val current get() = backStack.lastOrNull()
}

/** 访问记录留到本次浏览结束。返回只移除导航层级，卡片仍可再次选中。 */
class VideoBrowsingStateHolder(private val now: () -> Long = System::currentTimeMillis) {
    private val mutableState = MutableStateFlow(VideoBrowsingState())
    val state = mutableState.asStateFlow()

    fun start(video: VideoItem) {
        if (mutableState.value.current == null) open(video)
    }

    fun open(video: VideoItem, forceAutoPlay: Boolean = false): Boolean {
        mutableState.value = snapshotAfterOpen(video, forceAutoPlay) ?: return false
        return true
    }

    fun replacePortrait(video: VideoItem) {
        val current = mutableState.value
        val next = snapshotAfterOpen(video, forceAutoPlay = true) ?: return
        val visit = next.current ?: return
        mutableState.value = next.copy(
            backStack = current.backStack.dropLast(1) + visit.copy(returnAnchor = current.current?.returnAnchor),
            visits = next.visits.takeLast(100),
        )
    }

    fun snapshotAfterOpen(
        video: VideoItem, forceAutoPlay: Boolean = false, returnAnchor: VideoReturnAnchor? = null,
    ): VideoBrowsingState? {
        val current = mutableState.value
        if (video.bvid.isBlank() && video.aid <= 0L) return null
        val visit = VideoVisit(video, now(), forceAutoPlay, returnAnchor)
        if (visit.key == current.current?.key) return null
        return VideoBrowsingState(
            visits = current.visits.filterNot { it.key == visit.key } + visit,
            backStack = current.backStack.filterNot { it.key == visit.key } + visit,
        )
    }

    fun restore(snapshot: VideoBrowsingState) {
        mutableState.value = snapshot
    }

    fun remove(key: String): Boolean {
        val current = mutableState.value
        if (current.current?.key == key || current.visits.none { it.key == key }) return false
        mutableState.value = VideoBrowsingState(
            visits = current.visits.filterNot { it.key == key },
            backStack = current.backStack.filterNot { it.key == key },
        )
        return true
    }

    fun clear() {
        mutableState.value = VideoBrowsingState()
    }

    fun goBack(): Boolean {
        mutableState.value = snapshotAfterBack() ?: return false
        return true
    }

    fun snapshotAfterBack(): VideoBrowsingState? {
        val current = mutableState.value
        if (current.backStack.size < 2) return null
        val previous = current.backStack.dropLast(1)
        val anchor = current.current?.returnAnchor?.takeIf { it.sourceKey == previous.last().key }
        return current.copy(backStack = previous, restoredAnchor = anchor)
    }
}
