package com.aritxonly.bdfun.feature.pgc.application

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.PgcRankRepository
import com.aritxonly.bdfun.core.model.pgc.BangumiRankTab
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class BangumiRankRetryTest {
    @Test fun leavingBeforeDirectoryArrivesAllowsNextVisitToRetry() = runBlocking {
        val started = CompletableDeferred<Unit>()
        var attempts = 0
        val repository = object : PgcRankRepository {
            override suspend fun tabs(indexId: Int): Outcome<List<BangumiRankTab>> {
                if (++attempts == 1) {
                    started.complete(Unit)
                    awaitCancellation()
                }
                return Outcome.Success(emptyList())
            }
            override suspend fun board(tab: BangumiRankTab) = error("没有榜单")
            override suspend fun vipSeasons(seasonType: Int) = Outcome.Success(emptySet<Long>())
        }
        val holder = BangumiRankStateHolder(repository, indexIds = listOf(1))
        val first = launch { holder.ensureLoaded() }
        started.await()
        first.cancelAndJoin()
        assertFalse(holder.state.value.loading)
        holder.ensureLoaded()
        assertEquals(2, attempts)
        assertNotNull(holder.state.value.error)
    }
}
