package com.aritxonly.bdfun.feature.space.application

import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.model.feed.FeedItem
import kotlinx.coroutines.CancellationException

/**
 * 空间页的动态点赞规则，和首页动态保持一致：先乐观改计数再请求，失败回滚；
 * 页面/账号失效或同一条正在请求时直接忽略（返回 null，界面不弹提示）。
 */
internal class SpaceFeedLikeStateHolder(private val isActive: () -> Boolean) {
    private val pending = mutableSetOf<String>()

    /**
     * [item] 必须是列表里的当前条目（计数以它为准）；[write] 把新计数写回各自的列表。
     * 返回是否变成已赞，让调用方决定提示文案。
     */
    suspend fun toggle(
        item: FeedItem,
        like: suspend (id: String, liked: Boolean) -> Outcome<Boolean>,
        write: (FeedItem) -> Unit,
    ): Outcome<Boolean>? {
        if (!isActive() || item.id in pending) return null
        val next = !item.liked
        val liked = item.copy(counts = item.counts.copy(
            liked = next,
            like = (item.like + if (next) 1 else -1).coerceAtLeast(0),
        ))
        pending += item.id
        write(liked)
        fun rollback() { if (isActive()) write(item) }
        return try {
            when (val result = like(item.id, next)) {
                is Outcome.Success -> if (result.value) Outcome.Success(next) else {
                    rollback()
                    Outcome.Failure(AppError.Unknown("点赞失败"))
                }
                is Outcome.Failure -> { rollback(); result }
            }
        } catch (cancel: CancellationException) {
            rollback()
            throw cancel
        } finally { pending -= item.id }
    }
}
