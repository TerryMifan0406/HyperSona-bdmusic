package com.aritxonly.bdfun.ui

import androidx.compose.ui.unit.Dp
import com.aritxonly.bdfun.core.model.video.VideoDetail
import com.aritxonly.bdfun.core.model.video.VideoItem

data class VideoScreenRequest(
    val video: VideoItem,
    val defaultQuality: Int = 80,
    val openedFromVideoPage: Boolean = false,
    val initialCommentRoot: Long = 0L,
    val initialCommentTarget: Long = 0L,
    val initialSeekMs: Long = 0L,
    /** PGC 入口：直接按 ep_id 取详情/播放源，评论也用 ep_id。普通稿件为 0。 */
    val epId: Long = 0L,
    val seasonId: Long = 0L,
)

data class VideoScreenPresentation(
    val paneLayout: VideoPaneLayout,
    val statusBarTop: Dp,
    val pictureInPicture: Boolean = false,
    val immersiveStatusBar: Boolean = false,
    val autoRotate: Boolean = true,
    /** 视频开始播放时自动进入全屏。 */
    val autoFullscreen: Boolean = false,
    /** 视频播放结束后自动退出全屏。 */
    val autoExitFullscreen: Boolean = false,
    /** 当前是否全屏：半屏播放把清晰度压到 720P，全屏后恢复。 */
    val fullscreen: Boolean = false,
)

class VideoScreenEvents(
    val onOpenComments: (VideoDetail) -> Unit = {},
    val onBack: () -> Unit,
    /** 详情接口的 stat.reply 变化时上报，供覆盖层的 Tab 显示评论数。 */
    val onCommentCount: (Long) -> Unit = {},
    val onPlayRelated: (VideoItem) -> Boolean = { false },
    val forceAutoPlay: Boolean = false,
    val onBrowseRelated: (VideoItem) -> Unit = { onPlayRelated(it); Unit },
)
