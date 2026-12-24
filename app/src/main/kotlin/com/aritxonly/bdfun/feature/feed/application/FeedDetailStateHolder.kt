package com.aritxonly.bdfun.feature.feed.application

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.common.messageOr
import com.aritxonly.bdfun.core.domain.FeedDetailRepository
import com.aritxonly.bdfun.core.model.feed.FeedItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal data class FeedDetailUiState(
    val detail: FeedItem,
    val liked: Boolean = detail.liked,
    val likeCount: Int = detail.like,
    val favorited: Boolean = detail.counts.favorited,
    val favoriteCount: Int? = detail.counts.favoriteCount,
    val repostCount: Int = detail.forward,
    val favoriteBusy: Boolean = false,
    val repostBusy: Boolean = false,
)

internal class FeedDetailStateHolder(private val repository: FeedDetailRepository, initial: FeedItem) {
    private val mutable = MutableStateFlow(FeedDetailUiState(initial))
    val state = mutable.asStateFlow()
    private val id = initial.id
    private var closed = false
    private var revision = 0
    private var favoriteChanged = false

    fun close() { closed = true; revision++ }

    suspend fun load() {
        if (closed) return
        val ticket = ++revision
        val result = repository.detail(id)
        if (closed || ticket != revision) return
        if (result is Outcome.Success) result.value?.let { detail ->
            mutable.update { current ->
                FeedDetailUiState(detail).copy(
                    favorited = if (favoriteChanged || current.favoriteBusy) current.favorited else detail.counts.favorited,
                    favoriteCount = if (favoriteChanged || current.favoriteBusy) current.favoriteCount else detail.counts.favoriteCount,
                    repostCount = maxOf(current.repostCount, detail.forward),
                    favoriteBusy = current.favoriteBusy,
                    repostBusy = current.repostBusy,
                )
            }
        }
    }

    suspend fun loadIpLocation() {
        if (closed) return
        val detail = mutable.value.detail
        if (detail.ipLocation.isNotBlank() || detail.mid <= 0L) return
        val result = repository.userIpLocation(detail.mid)
        if (closed) return
        if (result is Outcome.Success && result.value.isNotBlank()) mutable.update { current ->
            if (current.detail.mid == detail.mid && current.detail.ipLocation.isBlank())
                current.copy(
                    detail = current.detail.copy(
                        author = current.detail.author.copy(
                            ipLocation = result.value,
                        ),
                    ),
                ) else current
        }
    }

    /** 点击时立即更新，发送仍由原 UI 协程执行；保留连续点击的并发语义。 */
    fun beginLike(): Boolean? {
        if (closed) return null
        val current = mutable.value
        val next = !current.liked
        mutable.value = current.copy(liked = next, likeCount = current.likeCount + if (next) 1 else -1)
        return next
    }

    suspend fun commitLike(next: Boolean): String? {
        if (closed) return null
        val result = repository.like(mutable.value.detail.id, next)
        if (closed) return null
        if (result is Outcome.Success && result.value) return if (next) "点赞成功" else "已取消赞"
        // 原入口按当前计数加反向增量，不用快照覆盖期间发生的其它点击或详情补全。
        mutable.update { it.copy(liked = !next, likeCount = it.likeCount + if (!next) 1 else -1) }
        return "点赞失败"
    }

    suspend fun toggleFavorite(): String? {
        if (closed || mutable.value.favoriteBusy) return null
        val previous = mutable.value
        val saved = !previous.favorited
        mutable.update {
            it.copy(
                favorited = saved,
                favoriteCount = previous.favoriteCount?.let { count -> (count + if (saved) 1 else -1).coerceAtLeast(0) },
                favoriteBusy = true,
            )
        }
        try {
            val result = repository.favorite(id, saved)
            if (closed) return null
            if (result is Outcome.Failure) {
                mutable.update { it.copy(favorited = previous.favorited, favoriteCount = previous.favoriteCount) }
                return result.error.messageOr("收藏失败")
            }
            favoriteChanged = true
            return if (saved) "已收藏" else "已取消收藏"
        } finally {
            if (!closed) mutable.update { it.copy(favoriteBusy = false) }
        }
    }

    suspend fun repost(message: String): String? {
        if (closed || mutable.value.repostBusy) return null
        mutable.update { it.copy(repostBusy = true) }
        try {
            val result = repository.repost(id, message)
            if (closed) return null
            if (result is Outcome.Success) mutable.update { it.copy(repostCount = it.repostCount + 1) }
            return (result as? Outcome.Failure)?.error?.messageOr("转发失败")
        } finally {
            if (!closed) mutable.update { it.copy(repostBusy = false) }
        }
    }
}
