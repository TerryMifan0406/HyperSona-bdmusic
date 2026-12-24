package com.aritxonly.bdfun.feature.home.application

import com.aritxonly.bdfun.core.model.video.VideoDetailOwner

import com.aritxonly.bdfun.core.model.video.VideoDetailInfo

import com.aritxonly.bdfun.core.model.video.VideoDetailCounts

import com.aritxonly.bdfun.core.model.video.VideoItemExtras

import com.aritxonly.bdfun.core.common.*
import com.aritxonly.bdfun.core.domain.*
import com.aritxonly.bdfun.core.model.feed.FeedPage
import com.aritxonly.bdfun.core.model.video.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class HomeActionsStateHolderTest {
    private val video = VideoItem(
        bvid = "one",
        aid = 42,
        title = "one",
        cover = "",
        ownerName = "UP",
        ownerFace = "",
        ownerMid = 7,
        play = 0,
        danmaku = 0,
        duration = 0,
        pubdate = 0,
        extras = VideoItemExtras(
            categoryName = "游戏",
        ),
    )
    @Test fun missingDateUsesDetailWithoutReplacingTheCardCategory() = runBlocking {
        var requests = 0
        val repository = object : VideoRepository {
            override suspend fun videoDetail(bvid: String): Outcome<VideoDetail> {
                requests++
                return Outcome.Success(VideoDetail(
                    bvid, 42, "one", "", "", VideoDetailOwner("UP", "", 7, ""),
                    VideoDetailCounts(0, 0, 0, 0, 0, 0, 0),
                    VideoDetailInfo(1700000000L, 20, 1, "其它", emptyList()),
                ))
            }
            override suspend fun related(bvid: String): Outcome<List<VideoItem>> = error("unused")
        }
        val holder = HomeActionsStateHolder(repository, Actions(), feed(video))
        holder.select(video)
        assertEquals(1700000000L, holder.state.value.publishedAt)
        assertEquals("游戏", holder.state.value.category)
        holder.select(video.copy(pubdate = 1600000000L))
        assertEquals(1600000000L, holder.state.value.publishedAt)
        assertEquals(1, requests)
    }

    private class Actions : RecommendationActionsRepository {
        val reasons = mutableListOf<RecommendationReason>()
        val cancelled = mutableListOf<String>()
        var fail = false
        var watch: suspend () -> Outcome<Boolean> = { Outcome.Success(true) }
        override suspend fun addWatchLater(aid: Long) = watch()
        override suspend fun dislike(video: VideoItem, reason: RecommendationReason): Outcome<Unit> {
            reasons += reason
            return if (fail) Outcome.Failure(AppError.Network("offline")) else Outcome.Success(Unit)
        }
        override suspend fun cancelDislike(video: VideoItem, reason: RecommendationReason): Outcome<Unit> {
            cancelled += "${video.bvid}:${reason.id}"
            return Outcome.Success(Unit)
        }
    }
    private val videos = object : VideoRepository {
        override suspend fun videoDetail(bvid: String): Outcome<VideoDetail> = Outcome.Failure(AppError.Network("offline"))
        override suspend fun related(bvid: String): Outcome<List<VideoItem>> = Outcome.Success(emptyList())
    }
    private fun feed(vararg items: VideoItem) = HomeFeedStateHolder(object : FeedRepository {
        override suspend fun recommend(page: Int): Outcome<List<VideoItem>> = Outcome.Success(items.toList())
        override suspend fun dynamics(offset: String): Outcome<FeedPage> = error("unused")
    }, videos)

    @Test fun webFeedbackUsesExistingReasonAndOnlyThenFilters() = runBlocking {
        val feed = feed(video)
        feed.ensureLoaded()
        val actions = Actions()
        val state = HomeActionsStateHolder(videos, actions, feed)
        state.select(video)
        assertEquals(Outcome.Success("将为您减少相关推荐"), state.perform(HomeVideoAction.HideVideo))
        assertEquals(1L, actions.reasons.single().id)
        // 撤销窗口内卡片仍留在列表里（UI 只做模糊），真正过滤在 commitDismissed 后。
        assertEquals(listOf(video), feed.state.value.videos)
        assertFalse(state.state.value.busy)
        // 撤销要真的撤回服务端反馈，而不是只把本地卡片恢复。
        assertEquals(Outcome.Success(Unit), feed.undoDismissed(video.bvid))
        assertEquals(listOf("one:1"), actions.cancelled)
    }
    @Test fun twoDismissalsKeepIndependentUndoCallbacks() = runBlocking {
        val second = video.copy(bvid = "two", aid = 43, title = "two")
        val feed = feed(video, second); feed.ensureLoaded()
        var firstUndo = 0
        var secondUndo = 0
        feed.dismissRecommendation(video, undo = { firstUndo++; Outcome.Success(Unit) })
        feed.dismissRecommendation(second, undo = { secondUndo++; Outcome.Success(Unit) })
        assertEquals(Outcome.Success(Unit), feed.undoDismissed(video.bvid))
        assertEquals(1, firstUndo)
        assertEquals(0, secondUndo)
        assertEquals(Outcome.Success(Unit), feed.undoDismissed(second.bvid))
        assertEquals(1, secondUndo)
    }

    @Test fun failedFeedbackLeavesVisibleVideoAndCanRetry() = runBlocking {
        val feed = feed(video); feed.ensureLoaded()
        val actions = Actions().apply { fail = true }
        val state = HomeActionsStateHolder(videos, actions, feed)
        state.select(video)
        assertEquals(Outcome.Failure(AppError.Network("offline")), state.perform(HomeVideoAction.HideCreator))
        assertEquals(video, feed.state.value.videos.single())
        actions.fail = false
        state.perform(HomeVideoAction.HideCreator)
        feed.commitDismissed()
        assertTrue(feed.state.value.videos.isEmpty())
        assertEquals(listOf(4L, 4L), actions.reasons.map { it.id })
    }
    @Test fun appFeedbackNeverInventsMissingServerReasons() = runBlocking {
        val target = video.copy(
            extras = video.extras.copy(
                appRecommendation = true,
            ),
        )
        val feed = feed(target); feed.ensureLoaded()
        val actions = Actions()
        val state = HomeActionsStateHolder(videos, actions, feed)
        state.select(target)
        assertTrue(state.perform(HomeVideoAction.HideVideo) is Outcome.Failure)
        assertTrue(actions.reasons.isEmpty())
        assertEquals(target, feed.state.value.videos.single())
    }
    @Test fun categoryWithoutServerReasonIsFilteredOnlyForThisSession() = runBlocking {
        val feed = feed(video); feed.ensureLoaded()
        val actions = Actions()
        val state = HomeActionsStateHolder(videos, actions, feed)
        state.select(video)
        assertEquals(Outcome.Success("本次浏览不再显示 游戏 推荐"), state.perform(HomeVideoAction.HideCategory))
        assertTrue(actions.reasons.isEmpty())
        feed.commitDismissed()
        assertTrue(feed.state.value.videos.isEmpty())
    }
    @Test fun unavailableCategoryStaysUnknownAndDoesNotCreateFeedback() = runBlocking {
        val state = HomeActionsStateHolder(videos, Actions(), feed())
        state.select(video.copy(
            extras = video.extras.copy(
                categoryName = "",
            ),
        ))
        assertEquals("", state.state.value.category)
        assertFalse(state.state.value.categoryLoading)
        assertTrue(state.perform(HomeVideoAction.HideCategory) is Outcome.Failure)
    }
    @Test fun pendingActionCannotBeSubmittedTwiceAndCancellationUnlocksIt() = runBlocking {
        val pending = CompletableDeferred<Outcome<Boolean>>()
        var calls = 0
        val actions = Actions().apply { watch = { calls++; pending.await() } }
        val state = HomeActionsStateHolder(videos, actions, feed())
        state.select(video)
        val running = launch(start = CoroutineStart.UNDISPATCHED) { state.perform(HomeVideoAction.WatchLater) }
        assertTrue(state.state.value.busy)
        assertNull(state.perform(HomeVideoAction.WatchLater))
        assertEquals(1, calls)
        running.cancelAndJoin()
        assertFalse(state.state.value.busy)
    }

    @Test fun closeRejectsLateWatchLaterToastAndFutureActions() = runBlocking {
        val pending = CompletableDeferred<Outcome<Boolean>>()
        val actions = Actions().apply { watch = { pending.await() } }
        val state = HomeActionsStateHolder(videos, actions, feed(video)); state.select(video)
        val request = async(start = CoroutineStart.UNDISPATCHED) { state.perform(HomeVideoAction.WatchLater) }
        state.close(); pending.complete(Outcome.Success(true))
        assertNull(request.await()); assertFalse(state.state.value.busy)
        state.select(video.copy(bvid = "other"))
        assertEquals(video, state.state.value.video); assertNull(state.perform(HomeVideoAction.WatchLater))
    }
    @Test fun closeRejectsLateCategoryResponseAndReleasesLoading() = runBlocking {
        val pending = CompletableDeferred<Outcome<VideoDetail>>()
        val repository = object : VideoRepository {
            override suspend fun videoDetail(bvid: String) = pending.await()
            override suspend fun related(bvid: String): Outcome<List<VideoItem>> = error("unused")
        }
        val state = HomeActionsStateHolder(repository, Actions(), feed(video))
        val request = launch(start = CoroutineStart.UNDISPATCHED) { state.select(video.copy(
            extras = video.extras.copy(
                categoryName = "",
            ),
        )) }
        state.close(); pending.complete(Outcome.Success(VideoDetail(
            bvid = "one",
            aid = 42,
            title = "one",
            cover = "",
            desc = "",
            owner = VideoDetailOwner(
                ownerName = "UP",
                ownerFace = "",
                ownerMid = 7,
                ownerSign = "",
            ),
            counts = VideoDetailCounts(
                play = 0,
                danmaku = 0,
                like = 0,
                coin = 0,
                favorite = 0,
                share = 0,
                reply = 0,
            ),
            info = VideoDetailInfo(
                pubdate = 0,
                duration = 0,
                cid = 0,
                tname = "迟到分类",
                pages = emptyList(),
            ),
        ))); request.join()
        assertFalse(state.state.value.categoryLoading); assertEquals("", state.state.value.category)
    }
    @Test fun closePreventsLateDislikeFromFilteringFeed() = runBlocking {
        val pending = CompletableDeferred<Outcome<Unit>>()
        val actions = object : RecommendationActionsRepository {
            override suspend fun addWatchLater(aid: Long): Outcome<Boolean> = error("unused")
            override suspend fun dislike(video: VideoItem, reason: RecommendationReason) = pending.await()
            override suspend fun cancelDislike(video: VideoItem, reason: RecommendationReason): Outcome<Unit> =
                error("unused")
        }
        val feed = feed(video); feed.ensureLoaded()
        val state = HomeActionsStateHolder(videos, actions, feed); state.select(video)
        val request = async(start = CoroutineStart.UNDISPATCHED) { state.perform(HomeVideoAction.HideVideo) }
        state.close(); pending.complete(Outcome.Success(Unit))
        try { request.await(); fail("closed action must cancel") } catch (_: CancellationException) { }
        assertEquals(listOf(video), feed.state.value.videos); assertFalse(state.state.value.busy)
    }
}
