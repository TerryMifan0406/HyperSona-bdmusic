package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.SearchRepository
import com.aritxonly.bdfun.core.domain.SearchRequest
import kotlinx.coroutines.CancellationException
import com.aritxonly.bdfun.core.model.user.SearchUser

class BiliSearchRepository(private val backend: BiliBackend) : SearchRepository {
    override suspend fun hotKeywords() = searchOutcome { backend.hotKeywords() }
    override suspend fun discoveryKeywords() = searchOutcome { backend.searchDiscovery() }
    override suspend fun suggestions(query: String) = searchOutcome { backend.searchSuggest(query) }
    suspend fun mentionUsers(keyword: String) = searchOutcome { backend.mentionUsers(keyword) }
    override suspend fun users(keyword: String, page: Int) = searchOutcome {
        val users = backend.searchUsers(keyword, page)
        if (!backend.isLoggedIn || users.isEmpty()) users else withRelations(users)
    }

    private suspend fun withRelations(users: List<SearchUser>): List<SearchUser> {
        val ids = users.map { it.mid }.distinct().joinToString(",")
        val data = kotlinx.coroutines.withTimeoutOrNull(1200) {
            cancellableCatching {
                backend.api.dataRequest("/x/relation/relations", mapOf("fids" to ids))
            }.getOrNull()
        } ?: return users
        return users.map { user ->
            val attr = data.optJSONObject(user.mid.toString())?.optInt("attribute")
            if (attr == null) user else user.copy(followed = attr == 2 || attr == 6)
        }
    }
    override suspend fun popularUsers(keyword: String) = searchOutcome {
        val users = backend.searchPopularUsers(keyword).distinctBy { it.mid }.take(3)
        if (!backend.isLoggedIn || users.isEmpty()) users else withRelations(users)
    }
    override suspend fun videos(request: SearchRequest) = searchOutcome {
        backend.search(request.keyword, page = request.page, order = request.order, duration = request.duration,
            pubtimeBegin = request.pubtimeBegin, pubtimeEnd = request.pubtimeEnd)
    }
    override suspend fun pgc(keyword: String, bangumi: Boolean, page: Int) =
        searchOutcome { backend.searchPgc(keyword, bangumi, page) }
}

/** 搜索页原样展示异常 message；领域化后仍保留服务器原文和缺失时的原兜底。 */
internal suspend fun <T> searchOutcome(block: suspend () -> T): Outcome<T> = try {
    Outcome.Success(block())
} catch (cancel: CancellationException) {
    throw cancel
} catch (failure: Throwable) {
    Outcome.Failure(AppError.Unknown(failure.message ?: "搜索失败"))
}
