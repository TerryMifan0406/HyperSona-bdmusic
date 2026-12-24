package com.aritxonly.bdfun.core.application.rollout

import com.aritxonly.bdfun.core.domain.rollout.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class RemoteSettingsControllerTest {
    private fun document(revision: Int, enabled: Boolean) = RemoteSettingsDocument(
        revision.toString(), RemoteSettingsConfig(revision, mapOf("design_style" to SettingExposure(enabled))),
    )

    @Test fun retainsFreshCacheRejectsOlderRevisionAndClosesAfterExpiry() = runBlocking {
        var wall = 1000L
        var elapsed = 0L
        val existing = document(4, true)
        val store = MemoryStore(CachedRemoteSettings(existing.content, wall))
        var response: RemoteSettingsDocument? = document(3, false)
        val controller = RemoteSettingsController(
            RemoteSettingsSource { response }, store, RemoteSettingsCodec { existing.config }, 20, { wall }, { elapsed },
        )
        assertTrue(controller.exposure.value.explicitlyVisible("design_style"))
        controller.refresh()
        assertTrue(controller.exposure.value.explicitlyVisible("design_style"))
        assertEquals(existing.content, store.latest?.content)

        elapsed += 15 * 60 * 1000L
        wall += 24 * 60 * 60 * 1000L
        response = null
        controller.refresh()
        assertFalse(controller.exposure.value.explicitlyVisible("design_style"))

        elapsed += 15 * 60 * 1000L
        response = document(5, true)
        controller.refresh()
        assertTrue(controller.exposure.value.explicitlyVisible("design_style"))
        assertEquals("5", store.latest?.content)
    }

    @Test fun concurrentForegroundRefreshFetchesOnceAndAppliesRollback() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val response = CompletableDeferred<RemoteSettingsDocument>()
        val previous = document(1, true)
        var fetches = 0
        val controller = RemoteSettingsController(
            RemoteSettingsSource { fetches++; started.complete(Unit); response.await() },
            MemoryStore(CachedRemoteSettings(previous.content, 1000L)),
            RemoteSettingsCodec { previous.config }, 20, { 1000L }, { 0L },
        )
        val first = launch { controller.refresh() }
        started.await()
        controller.refresh()
        response.complete(document(2, false))
        first.join()
        controller.refresh()
        assertEquals(1, fetches)
        assertFalse(controller.exposure.value.explicitlyVisible("design_style"))
    }

    private class MemoryStore(var latest: CachedRemoteSettings? = null) : RemoteSettingsStore {
        override val bucket = 0
        override fun read() = latest
        override fun write(value: CachedRemoteSettings) { latest = value }
    }
}
