package com.aritxonly.bdfun.ui

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** 投屏和播放恢复共用同一条带音地址，失败允许下次重试。 */
internal class OnDemandStream(initial: String?, private val load: suspend () -> String?) {
    private val lock = Mutex()
    private var resolved = initial?.takeIf { it.isNotBlank() }

    suspend fun resolve(): String? = lock.withLock {
        resolved ?: try {
            load()?.takeIf { it.isNotBlank() }?.also { resolved = it }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }
}
