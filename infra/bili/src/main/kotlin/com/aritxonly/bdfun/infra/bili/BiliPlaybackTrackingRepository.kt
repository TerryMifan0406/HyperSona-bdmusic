package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.PlaybackHistoryRepository
import com.aritxonly.bdfun.core.domain.PlaybackHistoryReport
import com.aritxonly.bdfun.core.domain.SponsorRepository

class BiliPlaybackTrackingRepository(private val backend: BiliBackend) : PlaybackHistoryRepository, SponsorRepository {
    override suspend fun reportHistory(report: PlaybackHistoryReport) = biliOutcome {
        backend.reportHistory(report); Unit
    }
    override suspend fun segments(bvid: String, cid: Long) = biliOutcome { backend.sponsorSegments(bvid, cid) }
}
