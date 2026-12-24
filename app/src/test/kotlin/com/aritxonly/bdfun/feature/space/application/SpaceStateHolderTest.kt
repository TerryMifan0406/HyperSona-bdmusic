package com.aritxonly.bdfun.feature.space.application

import com.aritxonly.bdfun.core.model.feed.FeedItemAuthor

import com.aritxonly.bdfun.core.model.feed.FeedCounts

import com.aritxonly.bdfun.core.model.feed.FeedAuthor

import com.aritxonly.bdfun.core.common.*
import com.aritxonly.bdfun.core.domain.SpaceRepository
import com.aritxonly.bdfun.core.model.user.*
import com.aritxonly.bdfun.core.model.feed.FeedPage
import com.aritxonly.bdfun.core.model.feed.FeedItem
import com.aritxonly.bdfun.core.model.video.VideoItem
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class SpaceStateHolderTest {
    @Test fun switchingOrderFetchesFirstPageAndPagingUsesSameOrder() = runBlocking {
        val source = Fake().apply { videos = listOf(video(1)) }
        val holder = SpaceStateHolder(1, source)
        assertTrue(holder.setVideoOrder(true))
        holder.loadVideos(2)
        assertEquals(listOf("videos:1:click", "videos:2:click"), source.requests)
        assertTrue(holder.setVideoOrder(false))
        assertEquals("videos:1:pubdate", source.requests.last())
    }

    @Test fun staleSortResponseCannotReplaceNewerOrder() = runBlocking {
        val source = Fake()
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        val repo = object : SpaceRepository by source {
            override suspend fun videos(mid: Long, page: Int, byPlay: Boolean): Outcome<List<VideoItem>> {
                if (byPlay) { started.complete(Unit); gate.await() }
                return Outcome.Success(listOf(video(if (byPlay) 1 else 2)))
            }
        }
        val holder = SpaceStateHolder(1, repo)
        val old = async { holder.setVideoOrder(true) }
        started.await()
        assertTrue(holder.setVideoOrder(false))
        gate.complete(Unit); old.await()
        assertEquals(listOf("BV2"), holder.state.value.videos.items.map { it.bvid })
    }

    @Test fun playAllFetchesRemainingPagesInSelectedOrder() = runBlocking {
        val requests = mutableListOf<Pair<Int, Boolean>>()
        val repo = object : SpaceRepository by Fake() {
            override suspend fun videos(mid: Long, page: Int, byPlay: Boolean): Outcome<List<VideoItem>> {
                requests += page to byPlay
                return Outcome.Success(when (page) { 1 -> listOf(video(1)); 2 -> listOf(video(2)); else -> emptyList() })
            }
        }
        val holder = SpaceStateHolder(1, repo)
        assertTrue(holder.setVideoOrder(true))
        assertEquals(listOf("BV1", "BV2"), holder.allVideos()!!.map { it.bvid })
        assertEquals(listOf(1 to true, 2 to true, 3 to true), requests)
    }

    @Test fun stalePageCannotOverwriteNewSort() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        val repo = object : SpaceRepository by Fake() {
            override suspend fun videos(mid: Long, page: Int, byPlay: Boolean): Outcome<List<VideoItem>> {
                if (page == 2) { entered.complete(Unit); gate.await() }
                return Outcome.Success(listOf(video(if (byPlay) 2 else 1)))
            }
        }
        val holder = SpaceStateHolder(1, repo)
        val stale = async { holder.loadVideos(2) }
        entered.await()
        assertTrue(holder.setVideoOrder(true))
        gate.complete(Unit); stale.await()
        assertEquals(listOf("BV2"), holder.state.value.videos.items.map { it.bvid })
        assertEquals(1, holder.state.value.videos.page)
    }

    @Test fun collectionSortUsesPlayCount() {
        val videos = listOf(video(1).copy(play = 2), video(2).copy(play = 9))
        assertEquals(listOf("BV2", "BV1"), sortSpaceVideos(videos, true).map { it.bvid })
    }

    @Test fun searchIgnoresOldQueryResponse() = runBlocking {
        val source = Fake().apply { videos = listOf(video(1)); videosGate = CompletableDeferred() }
        val holder = SpaceToolsStateHolder(1, source) { true }
        holder.query("old")
        val job = launch(start = CoroutineStart.UNDISPATCHED) { holder.search() }
        holder.query("new")
        source.videosGate!!.complete(Unit); job.join()
        assertTrue(holder.state.value.videos.isEmpty())
        assertFalse(holder.state.value.loading)
        holder.search()
        assertEquals(source.videos, holder.state.value.videos)
    }

    @Test fun searchCancellationReleasesLoadingAndOwnerChangeRejectsResult() = runBlocking {
        val source = Fake().apply { videosGate = CompletableDeferred() }
        var owner = true
        val holder = SpaceToolsStateHolder(1, source) { owner }
        holder.query("query")
        val job = launch(start = CoroutineStart.UNDISPATCHED) { holder.search() }
        job.cancelAndJoin()
        assertFalse(holder.state.value.loading)
        owner = false
        holder.block()
        assertFalse(holder.state.value.blocked)
    }

    @Test fun dynamicSearchMatchesOriginalAndVideoTitleIgnoringCase() {
        val item = dynamic("1").copy(text = "", video = video(1).copy(title = "Kotlin"))
        val forwarded = dynamic("2").copy(text = "", attachments =
            com.aritxonly.bdfun.core.model.feed.FeedAttachments(orig = item))
        assertEquals(listOf(item, forwarded), filterSpaceDynamics(listOf(item, forwarded), " kotlin "))
        assertTrue(filterSpaceDynamics(listOf(item), "missing").isEmpty())
    }

    @Test fun blockFailureCanRetryAndClosedSearchDoesNotPublish() = runBlocking {
        val source = Fake().apply { blockResult = Outcome.Failure(AppError.Network("failed")) }
        val holder = SpaceToolsStateHolder(1, source) { true }
        holder.block()
        assertFalse(holder.state.value.blocked)
        assertFalse(holder.state.value.blockBusy)
        assertEquals("failed", holder.state.value.message)
        source.blockResult = Outcome.Success(true)
        holder.block()
        assertTrue(holder.state.value.blocked)
        source.videosGate = CompletableDeferred()
        source.videos = listOf(video(1))
        holder.query("test")
        val job = launch(start = CoroutineStart.UNDISPATCHED) { holder.search() }
        holder.close()
        source.videosGate!!.complete(Unit); job.join()
        assertTrue(holder.state.value.videos.isEmpty())
    }

    @Test fun fullDynamicSearchTraversesPagesDeduplicatesAndRetriesFailedPage() = runBlocking {
        val source = Fake()
        val requests = mutableListOf<String>()
        var fail = true
        val repo = object : SpaceRepository by source {
            override suspend fun dynamics(mid: Long, offset: String): Outcome<FeedPage> {
                requests += offset
                return when {
                    offset.isEmpty() -> Outcome.Success(FeedPage(listOf(dynamic("1")), "next", true))
                    fail -> Outcome.Failure(AppError.Network("retry"))
                    else -> Outcome.Success(FeedPage(listOf(dynamic("1"), dynamic("2")), "", false))
                }
            }
        }
        val holder = SpaceDynamicSearchStateHolder(1, repo) { true }
        holder.loadAll()
        assertFalse(holder.state.value.complete)
        assertEquals("retry", holder.state.value.error)
        fail = false; holder.loadAll()
        assertEquals(listOf("", "next", "next"), requests)
        assertEquals(listOf("1", "2"), holder.state.value.items.map { it.id })
        assertTrue(holder.state.value.complete)
        holder.loadAll()
        assertEquals(3, requests.size)
    }

    @Test fun fullDynamicSearchCancellationResumesAndCloseRejectsLatePage() = runBlocking {
        val source = Fake()
        val gate = CompletableDeferred<Unit>()
        val repo = object : SpaceRepository by source {
            override suspend fun dynamics(mid: Long, offset: String): Outcome<FeedPage> {
                gate.await()
                return Outcome.Success(FeedPage(listOf(dynamic("1")), "", false))
            }
        }
        val holder = SpaceDynamicSearchStateHolder(1, repo) { true }
        val job = launch(start = CoroutineStart.UNDISPATCHED) { holder.loadAll() }
        job.cancelAndJoin()
        assertFalse(holder.state.value.loading)
        val next = launch(start = CoroutineStart.UNDISPATCHED) { holder.loadAll() }
        holder.close(); gate.complete(Unit); next.join()
        assertTrue(holder.state.value.items.isEmpty())
        assertFalse(holder.state.value.complete)
    }

    @Test fun fullDynamicSearchRejectsBrokenCursorAndChangedAccount() = runBlocking {
        val source = Fake().apply { dynamicResult = Outcome.Success(FeedPage(emptyList(), "", true)) }
        var owner = true
        val holder = SpaceDynamicSearchStateHolder(1, source) { owner }
        holder.loadAll()
        assertNotNull(holder.state.value.error)
        assertFalse(holder.state.value.complete)
        owner = false
        holder.loadAll()
        assertEquals(1, source.requests.size)
    }

    @Test fun dynamicLikeCountsImmediatelyAndRollsBackOnFailure() = runBlocking {
        val source = Fake().apply { likeResult = Outcome.Failure(AppError.Unknown("风控")) }
        val item = dynamic("d1")
        source.dynamicResult = Outcome.Success(FeedPage(listOf(item), "", false))
        val holder = SpaceStateHolder(1, source); holder.load(false, true)
        assertTrue(holder.toggleLike(item) is Outcome.Failure)
        assertEquals(false, holder.state.value.dynamics.items.single().liked)
        assertEquals(0, holder.state.value.dynamics.items.single().like)
        source.likeResult = Outcome.Success(true)
        assertEquals(Outcome.Success(true), holder.toggleLike(holder.state.value.dynamics.items.single()))
        assertEquals(true, holder.state.value.dynamics.items.single().liked)
        assertEquals(1, holder.state.value.dynamics.items.single().like)
        assertEquals(listOf("d1" to true, "d1" to true), source.likeCalls)
    }

    @Test fun dynamicLikeIgnoresConcurrentClicksAndClosedPage() = runBlocking {
        val source = Fake()
        val item = dynamic("d1")
        source.dynamicResult = Outcome.Success(FeedPage(listOf(item), "", false))
        source.likeGate = CompletableDeferred()
        val holder = SpaceStateHolder(1, source); holder.load(false, true)
        val job = launch(start = CoroutineStart.UNDISPATCHED) { holder.toggleLike(item) }
        assertNull(holder.toggleLike(item))
        assertEquals(1, source.likeCalls.size)
        source.likeGate!!.complete(Unit); job.join()
        holder.close()
        assertNull(holder.toggleLike(holder.state.value.dynamics.items.single()))
        assertEquals(1, source.likeCalls.size)
    }

    private fun video(id: Long) = VideoItem("BV$id", id, "标题", "", "UP", "", 1, 0, 0, 1, 0)
    private fun dynamic(id: String) = FeedItem(
        id = id,
        author = FeedItemAuthor(
            name = "UP",
            face = "",
            mid = 1,
        ),
        time = "时间",
        text = "正文",
        images = emptyList(),
        video = null,
        counts = FeedCounts(
            like = 0,
            comment = 0,
            forward = 0,
        ),
    )
    private class Fake : SpaceRepository {
        override suspend fun searchVideos(mid: Long, keyword: String, page: Int) = videos(mid, page, false)
        var blockResult: Outcome<Boolean> = Outcome.Success(true)
        override suspend fun block(mid: Long) = blockResult
        var profile: Outcome<SpaceInfo> = Outcome.Success(SpaceInfo(UserProfile(1, "姓名", "", "", 1, 0.0, false, ""), emptyList()))
        var videos = emptyList<VideoItem>()
        var hook: suspend (String) -> Unit = {}
        val requests = mutableListOf<String>()
        suspend fun visit(name: String) { requests += name; hook(name) }
        var dynamicResult: Outcome<FeedPage> = Outcome.Success(FeedPage(emptyList(), "", false))
        var relation: Int? = null
        var followResult: Outcome<Boolean> = Outcome.Success(true)
        var followGate: CompletableDeferred<Unit>? = null
        var collectionGate: CompletableDeferred<Unit>? = null
        var videosGate: CompletableDeferred<Unit>? = null
        override suspend fun profile(mid: Long): Outcome<SpaceInfo> { visit("profile"); return profile }
        override suspend fun seasons(mid: Long): Outcome<List<SpaceSeason>> { visit("seasons"); return Outcome.Success(emptyList()) }
        override suspend fun dynamics(mid: Long, offset: String): Outcome<FeedPage> { visit("dynamics"); return dynamicResult }
        override suspend fun relation(mid: Long): Outcome<Int?> { visit("relation"); return Outcome.Success(relation) }
        override suspend fun videos(mid: Long, page: Int, byPlay: Boolean): Outcome<List<VideoItem>> {
            visit("videos:$page:${if (byPlay) "click" else "pubdate"}"); videosGate?.await()
            return Outcome.Success(videos)
        }
        override suspend fun articles(mid: Long, page: Int): Outcome<List<SpaceArticle>> { visit("articles:$page"); return Outcome.Success(emptyList()) }
        override suspend fun bangumi(mid: Long, page: Int): Outcome<List<SpaceBangumi>> { visit("bangumi:$page"); return Outcome.Success(emptyList()) }
        override suspend fun shop(mid: Long): Outcome<List<SpaceShopItem>> { visit("shop"); return Outcome.Success(emptyList()) }
        override suspend fun collection(mid: Long, collection: SpaceSeason): Outcome<List<VideoItem>> {
            visit("collection"); if (collection.id == 1L) collectionGate?.await()
            return Outcome.Success(videos)
        }
        override suspend fun follow(mid: Long, followed: Boolean): Outcome<Boolean> { visit("follow"); followGate?.await(); return followResult }
        var likeResult: Outcome<Boolean> = Outcome.Success(true)
        var likeGate: CompletableDeferred<Unit>? = null
        val likeCalls = mutableListOf<Pair<String, Boolean>>()
        override suspend fun likeFeed(id: String, liked: Boolean): Outcome<Boolean> {
            visit("like:$id:$liked"); likeCalls += id to liked; likeGate?.await(); return likeResult
        }
        var reportResult: Outcome<Unit> = Outcome.Success(Unit)
        val reports = mutableListOf<Triple<String, Long, com.aritxonly.bdfun.core.domain.DynamicReportReason>>()
        override suspend fun reportDynamic(
            dynamicId: String, accusedMid: Long, reason: com.aritxonly.bdfun.core.domain.DynamicReportReason,
        ): Outcome<Unit> {
            visit("report:$dynamicId"); reports += Triple(dynamicId, accusedMid, reason); return reportResult
        }
    }

    @Test fun bootstrapFallsBackToSeparateVideoFeedAndResolvesMutualFollow() = runBlocking {
        val source = Fake(); source.videos = listOf(video(1)); source.relation = 6
        val holder = SpaceStateHolder(1, source); holder.load(false, true)
        assertEquals(source.videos, holder.state.value.videos.items)
        assertTrue(holder.state.value.profile.followed)
        assertFalse(holder.state.value.profile.loading)
        assertTrue(holder.state.value.profile.settled)
    }

    @Test fun includedVideosKeepOriginalShortPageEndRule() = runBlocking {
        val source = Fake()
        source.profile = Outcome.Success((source.profile as Outcome.Success).value.copy(videos = listOf(video(1)), isFollowed = true))
        source.videos = listOf(video(2))
        val holder = SpaceStateHolder(1, source); holder.load(false, false)
        assertEquals(listOf(video(1)), holder.state.value.videos.items)
        assertTrue(holder.state.value.videos.end)
        assertTrue(holder.state.value.profile.followed)
    }

    @Test fun profileFailureExposesErrorAndSettlesLoading() = runBlocking {
        val source = Fake(); source.profile = Outcome.Failure(AppError.Network("offline"))
        val holder = SpaceStateHolder(1, source); holder.load(false, false)
        assertEquals("offline", holder.state.value.profile.error)
        assertNull(holder.state.value.profile.space)
        assertFalse(holder.state.value.profile.loading)
    }

    @Test fun failedAndCancelledFollowsRestorePreviousState() = runBlocking {
        val source = Fake(); val holder = SpaceStateHolder(1, source)
        source.followResult = Outcome.Success(false)
        assertEquals("操作失败", holder.toggleFollow())
        assertFalse(holder.state.value.profile.followed)
        source.followGate = CompletableDeferred()
        val job = launch(start = CoroutineStart.UNDISPATCHED) { holder.toggleFollow() }
        assertTrue(holder.state.value.profile.followed)
        assertNull(holder.toggleFollow())
        job.cancelAndJoin()
        assertFalse(holder.state.value.profile.followed)
        assertFalse(holder.state.value.profile.followBusy)
    }

    @Test fun lateCollectionResponseCannotReplaceNewerSelection() = runBlocking {
        val source = Fake(); source.collectionGate = CompletableDeferred()
        val holder = SpaceStateHolder(1, source)
        val first = launch(start = CoroutineStart.UNDISPATCHED) { holder.loadCollection(SpaceSeason(1, "一", "")) }
        source.videos = listOf(video(2)); holder.loadCollection(SpaceSeason(2, "二", ""))
        source.videos = listOf(video(1)); source.collectionGate!!.complete(Unit); first.join()
        assertEquals(listOf(video(2)), holder.state.value.collection.items)
        assertFalse(holder.state.value.collection.loading)
    }

    @Test fun nextVideoRequestReadsTheLatestCompletedPage() = runBlocking {
        val source = Fake(); source.videos = listOf(video(1))
        val holder = SpaceStateHolder(1, source)
        assertEquals(SpacePageRequest.Videos(2), holder.nextPage(2, 0))
        holder.loadVideos(2)
        assertEquals(SpacePageRequest.Videos(3), holder.nextPage(2, 0))
        source.videos = listOf(video(2)); holder.loadVideos(3)
        assertEquals(SpacePageRequest.Videos(4), holder.nextPage(2, 0))
    }

    @Test fun activeRequestSuppressesPagingAndCancellationRestoresIt() = runBlocking {
        val source = Fake(); source.videosGate = CompletableDeferred()
        val holder = SpaceStateHolder(1, source)
        val job = launch(start = CoroutineStart.UNDISPATCHED) { holder.loadVideos(2) }
        assertNull(holder.nextPage(2, 0))
        job.cancelAndJoin()
        assertEquals(SpacePageRequest.Videos(2), holder.nextPage(2, 0))
    }

    @Test fun reachingVideoEndStopsFurtherRequests() = runBlocking {
        val holder = SpaceStateHolder(1, Fake())
        holder.loadVideos(2)
        assertNull(holder.nextPage(2, 0))
    }

    @Test fun collectionAndOverviewModesDoNotPageTheVideoFeed() {
        val holder = SpaceStateHolder(1, Fake())
        assertNull(holder.nextPage(0, 0))
        assertNull(holder.nextPage(2, 2))
        assertNull(holder.nextPage(2, 3))
        assertNull(holder.nextPage(4, 0))
    }

    @Test fun articleAndOriginalFourthTabRequestsKeepSeparateEndStates() = runBlocking {
        val holder = SpaceStateHolder(1, Fake())
        assertEquals(SpacePageRequest.Articles(2), holder.nextPage(2, 1))
        assertEquals(SpacePageRequest.Bangumi(2), holder.nextPage(3, 0))
        holder.loadArticles(2)
        assertNull(holder.nextPage(2, 1))
        assertEquals(SpacePageRequest.Bangumi(2), holder.nextPage(3, 0))
        holder.loadBangumi(2)
        assertNull(holder.nextPage(3, 0))
    }

    @Test fun dynamicEndIsReadAtTheNextScrollEvent() = runBlocking {
        val holder = SpaceStateHolder(1, Fake())
        assertEquals(SpacePageRequest.Feeds, holder.nextPage(1, 0))
        holder.loadMoreFeeds()
        assertNull(holder.nextPage(1, 0))
    }

    @Test fun closeRejectsLateBootstrapAtEveryAwaitStage() = runBlocking {
        for (stage in listOf("profile", "seasons", "dynamics", "relation", "videos:1:pubdate")) {
            val source = Fake(); source.videos = listOf(video(9))
            val entered = CompletableDeferred<Unit>(); val gate = CompletableDeferred<Unit>()
            source.hook = { if (it == stage) { entered.complete(Unit); gate.await() } }
            val holder = SpaceStateHolder(1, source)
            val job = launch { holder.load(false, true) }; entered.await()
            holder.close(); val stopped = holder.state.value; gate.complete(Unit); job.join()
            assertTrue(stage, job.isCancelled); assertEquals(stage, stopped, holder.state.value)
            assertFalse(holder.state.value.profile.loading); assertFalse(holder.state.value.profile.followBusy)
        }
    }
    @Test fun closeRejectsEveryLateContentResponseAndReleasesFlags() = runBlocking {
        for (stage in listOf("videos:2:pubdate", "articles:2", "bangumi:2", "shop", "collection", "dynamics")) {
            val source = Fake(); source.videos = listOf(video(9))
            val entered = CompletableDeferred<Unit>(); val gate = CompletableDeferred<Unit>()
            source.hook = { if (it == stage) { entered.complete(Unit); gate.await() } }
            val holder = SpaceStateHolder(1, source)
            val job = launch { when (stage) {
                "videos:2:pubdate" -> holder.loadVideos(2)
                "articles:2" -> holder.loadArticles(2)
                "bangumi:2" -> holder.loadBangumi(2)
                "shop" -> holder.loadShop()
                "collection" -> holder.loadCollection(SpaceSeason(1, "一", ""))
                else -> holder.loadMoreFeeds()
            } }
            entered.await(); holder.close(); val stopped = holder.state.value
            gate.complete(Unit); job.join()
            assertTrue(stage, job.isCancelled); assertEquals(stage, stopped, holder.state.value)
            assertNull(holder.nextPage(2, 0))
        }
    }
    @Test fun closedPageCannotStartAnyNewReadOrFollow() = runBlocking {
        val source = Fake(); val holder = SpaceStateHolder(1, source); holder.close(); holder.close()
        holder.load(false, true); holder.loadVideos(1); holder.loadArticles(1); holder.loadBangumi(1)
        holder.loadShop(); holder.loadCollection(SpaceSeason(1, "一", "")); holder.loadMoreFeeds()
        assertNull(holder.toggleFollow()); assertNull(holder.nextPage(1, 0)); assertTrue(source.requests.isEmpty())
    }
    @Test fun closedFollowRestoresOptimisticValueAndRejectsLateSuccess() = runBlocking {
        val source = Fake(); source.followGate = CompletableDeferred()
        val holder = SpaceStateHolder(1, source)
        val job = async(start = CoroutineStart.UNDISPATCHED) { holder.toggleFollow() }
        assertTrue(holder.state.value.profile.followed)
        holder.close(); val stopped = holder.state.value; source.followGate!!.complete(Unit)
        try { job.await(); fail("closed follow must cancel") } catch (_: CancellationException) { }
        assertEquals(stopped, holder.state.value); assertFalse(stopped.profile.followed); assertFalse(stopped.profile.followBusy)
    }
    @Test fun accountRoundTripInvalidatesOldPageEvenWhenMidReturns() = runBlocking {
        var revision = 1; val initial = revision
        val source = Fake(); source.videosGate = CompletableDeferred(); source.videos = listOf(video(9))
        val holder = SpaceStateHolder(1, source) { revision == initial }
        val job = launch(start = CoroutineStart.UNDISPATCHED) { holder.loadVideos(1) }
        revision = 2; revision = 3
        source.videosGate!!.complete(Unit); job.join()
        assertTrue(job.isCancelled); assertTrue(holder.state.value.videos.items.isEmpty())
        assertFalse(holder.state.value.videos.loading); assertNull(holder.nextPage(2, 0))
        val count = source.requests.size; holder.loadVideos(1); assertEquals(count, source.requests.size)
    }
    @Test fun swallowedCancellationStillCannotPublishOrAdvancePage() = runBlocking {
        val source = Fake(); source.videos = listOf(video(9))
        source.hook = { if (it == "videos:2:pubdate") try { awaitCancellation() } catch (_: CancellationException) {} }
        val holder = SpaceStateHolder(1, source)
        val job = launch(start = CoroutineStart.UNDISPATCHED) { holder.loadVideos(2) }; job.cancelAndJoin()
        assertTrue(holder.state.value.videos.items.isEmpty()); assertEquals(1, holder.state.value.videos.page)
        assertFalse(holder.state.value.videos.loading)
    }
    @Test fun ordinaryRetryAfterCancellationKeepsOriginalPageAndMergeRules() = runBlocking {
        val source = Fake(); source.videosGate = CompletableDeferred(); source.videos = listOf(video(1))
        val holder = SpaceStateHolder(1, source)
        val job = launch(start = CoroutineStart.UNDISPATCHED) { holder.loadVideos(2) }; job.cancelAndJoin()
        source.videosGate = null; holder.loadVideos(2)
        source.videos = listOf(video(1), video(2)); holder.loadVideos(3)
        assertEquals(listOf(video(1), video(2)), holder.state.value.videos.items); assertEquals(3, holder.state.value.videos.page)
    }

    @Test fun bootstrapFeedFailureKeepsInitialPageRetryableAsInMain() = runBlocking {
        val source = Fake(); source.dynamicResult = Outcome.Failure(AppError.Network("temporary"))
        val holder = SpaceStateHolder(1, source); holder.load(false, false)
        assertFalse(holder.state.value.dynamics.end); assertEquals("", holder.state.value.dynamics.offset)
        assertNull(holder.state.value.dynamics.error); assertEquals(SpacePageRequest.Feeds, holder.nextPage(1, 0))
        source.dynamicResult = Outcome.Success(FeedPage(listOf(dynamic("retry")), "next", true))
        holder.loadMoreFeeds()
        assertEquals("next", holder.state.value.dynamics.offset); assertFalse(holder.state.value.dynamics.end)
        assertEquals(listOf(dynamic("retry")), holder.state.value.dynamics.items)
        assertEquals(2, source.requests.count { it == "dynamics" })
    }
    @Test fun failedBootstrapRefreshKeepsPreviouslyLoadedFeedCursorAndItems() = runBlocking {
        val source = Fake(); source.dynamicResult = Outcome.Success(FeedPage(listOf(dynamic("kept")), "kept", true))
        val holder = SpaceStateHolder(1, source); holder.load(false, false)
        val original = holder.state.value.dynamics
        source.dynamicResult = Outcome.Failure(AppError.Network("temporary")); holder.load(false, false)
        assertEquals(original, holder.state.value.dynamics)
    }
    @Test fun dynamicPaginationFailureStillStopsFurtherAutomaticRequestsAsInMain() = runBlocking {
        val source = Fake(); source.dynamicResult = Outcome.Failure(AppError.Network("temporary"))
        val holder = SpaceStateHolder(1, source); holder.loadMoreFeeds()
        assertTrue(holder.state.value.dynamics.end); assertNull(holder.nextPage(1, 0))
        holder.loadMoreFeeds(); assertEquals(1, source.requests.count { it == "dynamics" })
    }
}
