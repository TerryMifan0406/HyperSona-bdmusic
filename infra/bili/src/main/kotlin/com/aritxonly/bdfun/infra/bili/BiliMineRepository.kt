package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.MineRepository

class BiliMineRepository(private val backend: BiliBackend) : MineRepository {
    override suspend fun profile() = biliOutcome { backend.nav() }
    override suspend fun relationStat(mid: Long) = biliOutcome { backend.relationStat(mid) }
    // 头图只依赖 /x/v2/space 的装扮字段：不再借道整包 space()，acc/info 被风控时也不会把图弄丢。
    override suspend fun decoration(mid: Long) = biliOutcome { backend.spaceBannerDecoration(mid) }
    override suspend fun likes(mid: Long) = biliOutcome { backend.userLikes(mid) }
}
