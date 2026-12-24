package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.model.library.FavoriteFolder
import com.aritxonly.bdfun.core.model.video.DanmakuItem
import com.aritxonly.bdfun.core.model.video.Quality
import com.aritxonly.bdfun.core.model.video.SubtitleCue
import com.aritxonly.bdfun.core.model.video.SubtitleTrack
import com.aritxonly.bdfun.core.model.video.VideoPage
import com.aritxonly.bdfun.core.model.video.VideoChapter

enum class FullscreenPanel {
    None,
    Favorite,
    More,
    Danmaku,
    Episodes,
    Speed,
    Quality,
    Subtitles,
    Cache,
    Chapters,

    /** 横屏全屏就地看评论：不退出全屏，避免窗口朝被交还给传感器后甩成竖屏。 */
    Comments,
}

val FullscreenSpeeds = listOf(2f, 1.5f, 1.25f, 1f, 0.75f, 0.5f)

data class FullscreenPlayerInfo(
    val video: FullscreenVideoInfo,
    val interaction: FullscreenInteractionInfo,
    val media: FullscreenMediaInfo,
    val chapters: List<VideoChapter> = emptyList(),
) {
    val title get() = video.title
    val author get() = video.author
    val authorFace get() = video.authorFace
    val onlineText get() = video.onlineText
    val onlineCount get() = video.onlineCount
    val followed get() = interaction.followed
    val liked get() = interaction.liked
    val likeCount get() = interaction.likeCount
    val replyCount get() = interaction.replyCount
    val favorited get() = interaction.favorited
    val favoriteCount get() = interaction.favoriteCount
    val shareCount get() = interaction.shareCount
    val qualityLabel get() = media.qualityLabel
    val cover get() = video.cover
    val pages get() = media.pages
    /** 当前稿件自己的分 P 数量；[pages] 里排在它后面的都是合集/番剧的其它稿件。 */
    val partCount get() = media.partCount
    /** 合集第一集在 [pages] 里的下标；-1 表示这个视频没有合集。 */
    val collectionStartIndex get() = media.collectionStartIndex
    val currentCid get() = media.currentCid
    val folders get() = interaction.folders
    val folderIds get() = interaction.folderIds
    val loggedIn get() = interaction.loggedIn
    val subtitles get() = media.subtitles
    val selectedSubtitle get() = media.selectedSubtitle
    val subtitleCues get() = media.subtitleCues
    val danmakuItems get() = media.danmakuItems
    /** 全屏评论面板用的稿件身份：评论 oid 与标题都从这里取。 */
    val comments get() = media.comments
}

/**
 * 全屏内评论所需的稿件身份；与详情页评论 tab 用的是同一份。
 * 评论 oid/type 的取值规则见 `core.domain.videoCommentTarget`（aid + type=1），这里只带结果，
 * 不在展示层再判一次 PGC。
 */
data class FullscreenCommentIdentity(
    val aid: Long,
    val bvid: String,
    val upMid: Long,
)

data class FullscreenVideoStats(val views: Long = 0, val danmakuCount: Long = 0, val pubdate: Long = 0)

data class FullscreenVideoInfo(
    val title: String,
    val author: String,
    val authorFace: String,
    val onlineText: String,
    val onlineCount: Long,
    val cover: String,
    val authorSummary: String = "",
    val authorFollowers: Long = 0,
    val authorVideos: Long = 0,
    val seasonTitle: String = "",
    val stats: FullscreenVideoStats = FullscreenVideoStats(),
)

data class FullscreenInteractionInfo(
    val followed: Boolean = false,
    val liked: Boolean,
    val likeCount: Long,
    val replyCount: Long,
    val favorited: Boolean,
    val favoriteCount: Long,
    val shareCount: Long,
    val folders: List<FavoriteFolder>,
    val folderIds: Set<Long>,
    val loggedIn: Boolean,
    val coins: Long = 0,
    val coined: Boolean = false,
)

data class FullscreenMediaInfo(
    val qualityLabel: String,
    val pages: List<VideoPage>,
    /** 分 P 数量：pages 是「分 P + 合集条目」拼起来的，靠它区分下一项是同一稿件的下一 P 还是合集里的下一个稿件。 */
    val partCount: Int = 0,
    /** 合集第一集在 [pages] 里的下标；没有合集时为 -1，列表循环放到末尾后回到这里。 */
    val collectionStartIndex: Int = -1,
    val currentCid: Long,
    val subtitles: List<SubtitleTrack>,
    val selectedSubtitle: SubtitleTrack?,
    val subtitleCues: List<SubtitleCue>,
    val danmakuItems: List<DanmakuItem> = emptyList(),
    val comments: FullscreenCommentIdentity,
)


data class FullscreenPlaybackState(
    val transport: FullscreenTransport,
    val options: FullscreenPlaybackOptions,
    val chapterProgress: FullscreenChapterProgress = FullscreenChapterProgress(),
    val qualityMenu: List<com.aritxonly.bdfun.core.domain.PlaybackQualityOption> = emptyList(),
) {
    val playing get() = transport.playing
    val positionMs get() = transport.positionMs
    val durationMs get() = transport.durationMs
    val bufferedMs get() = transport.bufferedMs
    val speed get() = transport.speed
    val qualities get() = options.qualities
    val qualityId get() = options.qualityId
    val autoQuality get() = options.autoQuality
    val danmakuEnabled get() = options.danmakuEnabled
    val autoPlayNext get() = options.autoPlayNext
    val loopMode get() = options.loopMode
    val mirror get() = options.mirror
    val resizeMode get() = options.resizeMode
    val colorAssist get() = options.colorAssist
    val audioOnly get() = options.audioOnly
    val sleepAtMs get() = options.sleepAtMs
    val backgroundPlay get() = options.backgroundPlay
    val seekLook get() = transport.seekLook
    val scrubbing get() = transport.scrubbing
}

data class FullscreenChapterProgress(
    val alwaysVisible: Boolean = true,
    val onAlwaysVisibleChanged: (Boolean) -> Unit = {},
)

data class FullscreenTransport(
    val playing: Boolean,
    val positionMs: Long,
    val durationMs: Long,
    val bufferedMs: Long = 0L,
    val speed: Float,
    val seekLook: Float = 0f,
    val scrubbing: Boolean = false,
)

data class FullscreenPlaybackOptions(
    val qualities: List<Quality>,
    val qualityId: Int,
    val autoQuality: Boolean = false,
    val danmakuEnabled: Boolean,
    val autoPlayNext: Boolean,
    val loopMode: Int,
    val mirror: Boolean,
    val resizeMode: Int,
    val colorAssist: Int,
    val audioOnly: Boolean,
    val sleepAtMs: Long,
    val backgroundPlay: Boolean,
)


class FullscreenActions(
    val navigation: FullscreenNavigationActions,
    val playback: FullscreenTransportActions,
    val social: FullscreenSocialActions,
    val preferences: FullscreenPreferenceActions,
) {
    val onBack get() = navigation.onBack
    val onPlayPause get() = playback.onPlayPause
    val onNext get() = navigation.onNext
    val onEpisodes get() = navigation.onEpisodes
    val onLike get() = social.onLike
    val onComment get() = navigation.onComment
    val onShare get() = social.onShare
    val onOpenSpace get() = navigation.onOpenSpace
    val onToggleFolder get() = social.onToggleFolder
    val onRequestFavorites get() = social.onRequestFavorites
    val onSeek get() = playback.onSeek
    val onQualitySelected get() = playback.onQualitySelected
    val onOpenCachePanel get() = navigation.onOpenCachePanel
    val onCacheSelected get() = playback.onCacheSelected
    val onSpeedSelected get() = playback.onSpeedSelected
    val onPageSelected get() = navigation.onPageSelected
    val onSubtitleSelected get() = playback.onSubtitleSelected
    val onSendDanmaku get() = social.onSendDanmaku
    val onToggleDanmaku get() = playback.onToggleDanmaku
    val onAddWatchLater get() = social.onAddWatchLater
    val onPictureInPicture get() = navigation.onPictureInPicture
    val onCast get() = navigation.onCast
    val onAudioOnlyChanged get() = preferences.onAudioOnlyChanged
    val onAutoPlayNextChanged get() = preferences.onAutoPlayNextChanged
    val onLoopModeChanged get() = preferences.onLoopModeChanged
    val onMirrorChanged get() = preferences.onMirrorChanged
    val onResizeModeChanged get() = preferences.onResizeModeChanged
    val onColorAssistChanged get() = preferences.onColorAssistChanged
    val onSleepAtChanged get() = preferences.onSleepAtChanged
    val onBackgroundPlayChanged get() = preferences.onBackgroundPlayChanged
    val onSeekRelative get() = playback.onSeekRelative
}

data class FullscreenNavigationActions(
    val onBack: () -> Unit,
    val onNext: () -> Unit,
    val onEpisodes: () -> Unit,
    val onComment: () -> Unit,
    val onOpenSpace: () -> Unit,
    val onOpenCachePanel: () -> Unit,
    val onPageSelected: (VideoPage) -> Unit,
    val onPictureInPicture: () -> Unit,
    val onCast: () -> Unit,
)

data class FullscreenSocialActions(
    val onLike: () -> Unit,
    val onShare: () -> Unit,
    val onToggleFolder: (Long) -> Unit,
    val onRequestFavorites: () -> Unit,
    val onSendDanmaku: () -> Unit,
    val onAddWatchLater: () -> Unit,
)

data class FullscreenTransportActions(
    val onPlayPause: () -> Unit,
    val onSeek: (Long) -> Unit,
    val onQualitySelected: (Int) -> Unit,
    val onCacheSelected: (Quality) -> Unit,
    val onSpeedSelected: (Float) -> Unit,
    val onSubtitleSelected: (SubtitleTrack?) -> Unit,
    val onToggleDanmaku: () -> Unit,
    val onSeekRelative: (Long) -> Unit,
)

data class FullscreenPreferenceActions(
    val onAudioOnlyChanged: (Boolean) -> Unit,
    val onAutoPlayNextChanged: (Boolean) -> Unit,
    val onLoopModeChanged: (Int) -> Unit,
    val onMirrorChanged: (Boolean) -> Unit,
    val onResizeModeChanged: (Int) -> Unit,
    val onColorAssistChanged: (Int) -> Unit,
    val onSleepAtChanged: (Long) -> Unit,
    val onBackgroundPlayChanged: (Boolean) -> Unit,
)
