package com.aritxonly.bdfun

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.VideoRepository
import com.aritxonly.bdfun.core.model.message.SharedVideoInfo
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.core.model.video.VideoItemExtras
import com.aritxonly.bdfun.ui.VideoGridCard

/** 只补全进入可见区域的分享，缓存跟随当前私信会话销毁。 */
internal class ChatVideoPreviews(private val repository: VideoRepository) {
    private val items = android.util.LruCache<String, VideoItem>(64)

    fun initial(info: SharedVideoInfo) = items[info.bvid] ?: VideoItem(
        info.bvid, info.aid, info.title, info.cover, info.author, "", 0L,
        info.play, info.danmaku, 0, 0L, VideoItemExtras(recommendationEpisodeId = info.epId),
    )

    suspend fun resolve(info: SharedVideoInfo): VideoItem? {
        items[info.bvid]?.let { return it }
        val result = if (info.epId > 0) repository.pgcEpisode(info.epId) else repository.videoDetail(info.bvid)
        val detail = (result as? Outcome.Success)?.value ?: return null
        return VideoItem(
            detail.bvid, detail.aid, detail.title, detail.cover, detail.ownerName, detail.ownerFace,
            detail.ownerMid, detail.play, detail.danmaku, detail.duration, detail.pubdate,
            VideoItemExtras(cid = detail.cid, recommendationEpisodeId = info.epId),
        ).also { items.put(info.bvid, it) }
    }
}

@Composable
internal fun ChatSharedVideoCard(info: SharedVideoInfo, previews: ChatVideoPreviews, onLongClick: () -> Unit) {
    val context = LocalContext.current
    key(previews, info.bvid) {
        val video by produceState(previews.initial(info), info) {
            previews.resolve(info)?.let { value = it }
        }
        VideoGridCard(
            video = video, onClick = { navigateToVideo(context, video) },
            modifier = Modifier.width(240.dp), onLongClick = onLongClick,
        )
    }
}
