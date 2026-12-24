package com.aritxonly.bdfun.feature.mine.application

import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.MineRepository
import com.aritxonly.bdfun.core.model.user.UserProfile
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class MineUiState(val profile: UserProfile?, val loading: Boolean = false)

/** 三个读请求沿用原顺序与逐字段兜底，不把补全资料写回登录态。 */
internal class MineStateHolder(
    private val initial: UserProfile?, private val repository: MineRepository,
    private val cache: MineProfileStore, private val currentOwner: () -> Boolean = { true },
) {
    private val mutable = MutableStateFlow(MineUiState(initial?.let { cache.snapshot(it.mid) ?: it }))
    val state = mutable.asStateFlow()
    private var closed = false
    private val active get() = !closed && currentOwner()
    fun close() { closed = true; mutable.value = mutable.value.copy(loading = false) }
    suspend fun load() {
        val profile = initial ?: return
        if (!active || mutable.value.loading) return
        cache.cached(profile.mid)?.let { mutable.value = MineUiState(it); return }
        val startedAt = cache.timestamp()
        mutable.value = mutable.value.copy(loading = true)
        try {
            val nav = request { repository.profile() }
            val relation = request { repository.relationStat(profile.mid) }
            val likes = request { repository.likes(profile.mid) }
            // 装扮请求本身成功就够了：值可能是 null（没有装扮），也应当写缓存；
            // 只有请求失败时才跳过缓存，免得把"没头图"粘住五分钟。
            checkActive()
            val decorationOutcome = repository.decoration(profile.mid)
            checkActive()
            val decoration = (decorationOutcome as? Outcome.Success)?.value
            val previous = mutable.value.profile ?: profile
            val selected = nav ?: previous
            val previousDecoration = previous.decoration
            // 现在只取头图两支：认证/粉丝牌等沿用上一次，避免局部接口把整块资料清空。
            val mergedDecoration = decoration?.let {
                previousDecoration.copy(
                    banner = it.banner.ifBlank { previousDecoration.banner },
                    bannerFallbacks = it.bannerFallbacks.ifEmpty { previousDecoration.bannerFallbacks },
                )
            } ?: previousDecoration
            val merged = selected.copy(decoration = mergedDecoration, stats = selected.stats.copy(
                following = relation?.first ?: previous.following,
                follower = relation?.second ?: previous.follower, likes = likes ?: previous.likes))
            mutable.value = MineUiState(merged)
            // 装扮失败时不写缓存：否则接下来五分钟都会拿着一份没有头图的资料，看起来像"接口坏了"。
            if (decorationOutcome is Outcome.Success) cache.put(profile.mid, merged, startedAt)
        } finally { mutable.value = mutable.value.copy(loading = false) }
    }
    private suspend fun <T> request(action: suspend () -> Outcome<T>): T? {
        checkActive()
        val result = action()
        checkActive()
        return (result as? Outcome.Success)?.value
    }
    private suspend fun checkActive() {
        currentCoroutineContext().ensureActive()
        if (!active) throw kotlinx.coroutines.CancellationException("个人页已失效")
    }
}
