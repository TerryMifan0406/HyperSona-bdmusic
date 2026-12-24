package com.aritxonly.bdfun.core.application

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CommentLike(val liked: Boolean, val count: Int, val disliked: Boolean = false)

/** 账号内共享的有限点赞快照；令牌阻止账号切换前的写操作恢复旧账号状态。 */
class CommentLikeStore(private val capacity: Int = 300) {
    init { require(capacity > 0) }
    private val mutableState = MutableStateFlow<Map<Long, CommentLike>>(emptyMap())
    val state = mutableState.asStateFlow()
    private val mutableGeneration = MutableStateFlow(0L)
    val generationState = mutableGeneration.asStateFlow()
    val generation: Long get() = mutableGeneration.value

    private val pending = mutableSetOf<Long>()
    @Synchronized fun acquire(rpid: Long, token: Long): Boolean = token == generation && pending.add(rpid)
    @Synchronized fun release(rpid: Long, token: Long) { if (token == generation) pending.remove(rpid) }
    @Synchronized
    fun put(rpid: Long, liked: Boolean, count: Int, token: Long = generation, disliked: Boolean = false) {
        if (token != generation) return
        val next = LinkedHashMap(mutableState.value)
        next[rpid] = CommentLike(liked, count, disliked && !liked)
        while (next.size > capacity) next.remove(next.keys.first())
        mutableState.value = next
    }

    @Synchronized fun clear() { mutableGeneration.value++; pending.clear(); mutableState.value = emptyMap() }
}
