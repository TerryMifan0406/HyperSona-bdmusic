package com.aritxonly.bdfun.presentation

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.snapshots.Snapshot
import com.aritxonly.bdfun.core.application.CommentLikeStore
import com.aritxonly.bdfun.core.model.comment.CommentItem
import kotlinx.coroutines.*

/** 按 rpid 投影，点赞只使订阅该评论的行失效，保留原来的列表重组范围。 */
internal class CommentLikePresentationState(store: CommentLikeStore, scope: CoroutineScope) {
    val likedMap = mutableStateMapOf<Long, Boolean>()
    val dislikedMap = mutableStateMapOf<Long, Boolean>()
    val countMap = mutableStateMapOf<Long, Int>()
    init {
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            store.state.collect { entries ->
                // 同一次快照里发布赞踩，避免切换时出现一帧双选。
                Snapshot.withMutableSnapshot {
                    likedMap.keys.removeAll { it !in entries }
                    dislikedMap.keys.removeAll { it !in entries }
                    countMap.keys.removeAll { it !in entries }
                    entries.forEach { (id, value) ->
                        likedMap[id] = value.liked
                        dislikedMap[id] = value.disliked
                        countMap[id] = value.count
                    }
                }
            }
        }
    }
    fun isLiked(item: CommentItem) = likedMap[item.rpid] ?: item.liked
    fun likeCount(item: CommentItem) = countMap[item.rpid] ?: item.like
}
