package com.aritxonly.bdfun.feature.search.application

import android.content.Context
import com.aritxonly.bdfun.account.HyperSonaAuthBackend
import com.aritxonly.bdfun.account.HyperSonaAccountStore
import com.aritxonly.bdfun.account.HyperSonaProvider
import com.aritxonly.bdfun.account.HyperSonaTrack
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class MusicSearchUiState(
    val provider: HyperSonaProvider = HyperSonaProvider.KUGOU,
    val results: List<HyperSonaTrack> = emptyList(),
    val loading: Boolean = false,
    val loadedOnce: Boolean = false,
    val error: String? = null,
)

internal class MusicSearchStateHolder(context: Context) {
    private val store = HyperSonaAccountStore(context.applicationContext)
    private val backend = HyperSonaAuthBackend.get(context.applicationContext)
    private val mutable = MutableStateFlow(MusicSearchUiState(provider = store.activeProvider()))
    val state = mutable.asStateFlow()
    private var revision = 0

    suspend fun search(keyword: String) {
        val provider = store.activeProvider()
        val query = keyword.trim()
        val current = ++revision
        mutable.update { it.copy(provider = provider, results = emptyList(), loading = query.isNotBlank(), loadedOnce = false, error = null) }
        if (query.isBlank()) return
        delay(90)
        if (current != revision) return
        runCatching { backend.search(provider, query) }
            .onSuccess { rows -> if (current == revision) mutable.update { it.copy(provider = provider, results = rows, loading = false, loadedOnce = true) } }
            .onFailure { error -> if (current == revision) mutable.update { it.copy(provider = provider, loading = false, loadedOnce = true, error = error.message ?: "搜索失败") } }
    }

    fun clear() { revision++; mutable.update { it.copy(results = emptyList(), loading = false, loadedOnce = false, error = null) } }
}
