package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.model.video.SponsorSegment

/** PGC 上报必须带 epId/seasonId，服务端才会更新“上次观看集”。 */
data class PlaybackHistoryReport(
    val aid: Long,
    val bvid: String,
    val cid: Long,
    val progressSec: Long,
    val epId: Long = 0L,
    val seasonId: Long = 0L,
)
interface PlaybackHistoryRepository {
    suspend fun reportHistory(report: PlaybackHistoryReport): Outcome<Unit>
}
interface SponsorRepository {
    suspend fun segments(bvid: String, cid: Long): Outcome<List<SponsorSegment>>
}

/** 保留首次 3 秒门槛、15 秒周期和结束时的 3 秒补报周期。 */
fun shouldReportPlaybackHistory(playing: Boolean, ended: Boolean, positionMs: Long, nowMs: Long, lastAtMs: Long): Boolean =
    (playing || ended) && positionMs >= 3000L &&
        (nowMs - lastAtMs >= 15000L || (ended && nowMs - lastAtMs >= 3000L))
