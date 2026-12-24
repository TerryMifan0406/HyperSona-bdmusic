package com.aritxonly.bdfun.core.application.rollout

import com.aritxonly.bdfun.core.domain.rollout.CachedRemoteSettings
import com.aritxonly.bdfun.core.domain.rollout.RemoteSettingsCodec
import com.aritxonly.bdfun.core.domain.rollout.RemoteSettingsSource
import com.aritxonly.bdfun.core.domain.rollout.RemoteSettingsStore
import com.aritxonly.bdfun.core.domain.rollout.SettingsExposure
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex

class RemoteSettingsController(
    private val source: RemoteSettingsSource,
    private val store: RemoteSettingsStore,
    codec: RemoteSettingsCodec,
    private val versionCode: Int,
    private val wallTime: () -> Long,
    private val elapsedTime: () -> Long,
) {
    private var cached = store.read()?.let { entry ->
        codec.decode(entry.content)?.let { it to entry.fetchedAtMillis }
    }
    private val visibleSettings = MutableStateFlow(currentExposure())
    val exposure = visibleSettings.asStateFlow()
    private val refreshLock = Mutex()
    private var lastAttempt: Long? = null

    suspend fun refresh() {
        if (!refreshLock.tryLock()) return
        try {
            visibleSettings.value = currentExposure()
            val now = elapsedTime()
            if (lastAttempt?.let { now - it < REFRESH_INTERVAL_MILLIS } == true) return
            lastAttempt = now
            val previous = cached?.first
            val document = source.fetch(previous)
            if (document != null && document.config.canReplace(previous)) {
                val fetchedAt = wallTime()
                store.write(CachedRemoteSettings(document.content, fetchedAt))
                cached = document.config to fetchedAt
            }
            visibleSettings.value = currentExposure()
        } finally {
            refreshLock.unlock()
        }
    }

    private fun currentExposure(): SettingsExposure {
        val (config, fetchedAt) = cached ?: return SettingsExposure()
        val age = wallTime() - fetchedAt
        if (age !in 0 until CACHE_TTL_MILLIS) return SettingsExposure()
        return config.exposure(store.bucket, versionCode)
    }

    companion object {
        private const val REFRESH_INTERVAL_MILLIS = 15 * 60 * 1000L
        private const val CACHE_TTL_MILLIS = 24 * 60 * 60 * 1000L
    }
}
