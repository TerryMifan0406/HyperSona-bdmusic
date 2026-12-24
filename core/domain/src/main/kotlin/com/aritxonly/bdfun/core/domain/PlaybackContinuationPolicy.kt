package com.aritxonly.bdfun.core.domain

/** 一个视频播完之后往哪走。 */
enum class PlaybackContinuation {
    /** 单集循环：重播当前这一集。 */
    RepeatSingle,

    /** 切到同一播放列表里的下一项（分 P 或合集里的下一个稿件）。 */
    NextPage,

    /** 切到来源列表（稍后再看 / 历史 / 收藏夹…）里的下一个视频。 */
    NextInQueue,

    /** 来源列表正在加载，等待结果后再决定是否回退。 */
    WaitForQueue,

    /** 合集已经放到最后一集，回到合集的第一集重新循环。 */
    RestartCollection,

    /** 什么都不做，停在播完的状态。 */
    Stop,
}

/**
 * 单集循环独立于自动连播。开启自动连播后，先播完同一稿件的分 P，
 * 再接着播来源列表。来源列表耗尽后才按合集顺序续播。
 *
 * @param hasNextPage 分 P 或合集里还有下一项
 * @param hasNextPart 下一项仍是同一稿件的分 P（合集条目不算）
 * @param hasNextInQueue 来源列表里还有下一个视频
 * @param hasCollection 当前视频带合集，且 [hasNextPage] 为 false 时说明合集已经放到末尾
 */
fun playbackContinuation(
    loopMode: Int,
    autoPlayNext: Boolean,
    hasNextPage: Boolean,
    hasNextPart: Boolean,
    hasNextInQueue: Boolean,
    hasCollection: Boolean,
    queueLoading: Boolean = false,
): PlaybackContinuation = when {
    loopMode == 1 -> PlaybackContinuation.RepeatSingle
    !autoPlayNext -> PlaybackContinuation.Stop
    hasNextPart -> PlaybackContinuation.NextPage
    hasNextInQueue -> PlaybackContinuation.NextInQueue
    queueLoading -> PlaybackContinuation.WaitForQueue
    hasNextPage -> PlaybackContinuation.NextPage
    loopMode == 2 && hasCollection -> PlaybackContinuation.RestartCollection
    else -> PlaybackContinuation.Stop
}
