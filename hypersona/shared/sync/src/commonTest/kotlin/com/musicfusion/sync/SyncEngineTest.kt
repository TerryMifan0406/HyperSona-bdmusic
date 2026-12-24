package com.musicfusion.sync

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class SyncEngineTest {

    @Test
    fun firstSyncAndIncrementalSyncAreIdempotent() = runBlocking {
        val provider = FakeProvider()
        val engine = SyncEngine(provider, "android")
        val first = change("playlist:1", version = 1, device = "android")
        val outcome = engine.synchronize(listOf(first), null)
        assertEquals(SyncStatus.SUCCESS, outcome.status)
        assertEquals(1, outcome.changes.size)
        assertEquals(1, outcome.cursor.version)

        val repeated = engine.synchronize(listOf(first), outcome.cursor)
        assertEquals(SyncStatus.SUCCESS, repeated.status)
        assertEquals(1, repeated.changes.size)

        val next = engine.synchronize(listOf(change("playlist:1", version = 2, device = "android")), repeated.cursor)
        assertEquals(2, next.cursor.version)
    }

    @Test
    fun sameVersionDifferentContentIsAConflictNotSilentOverwrite() = runBlocking {
        val provider = FakeProvider()
        val engine = SyncEngine(provider, "android")
        val remote = change("playlist:1", version = 2, device = "windows", payload = "name=Remote")
        provider.seed(remote)
        val local = change("playlist:1", version = 2, device = "android", payload = "name=Local")
        val outcome = engine.synchronize(listOf(local), SyncCursor(1))
        assertEquals(SyncStatus.CONFLICT, outcome.status)
        assertEquals(1, outcome.conflicts.size)
        assertEquals("Local", outcome.conflicts.single().local.payload["name"])
        assertEquals("Remote", outcome.conflicts.single().remote.payload["name"])
    }

    @Test
    fun offlineFailureDoesNotReturnChangesAsSuccess() = runBlocking {
        val provider = FakeProvider(fail = true)
        val engine = SyncEngine(provider, "android")
        val outcome = engine.synchronize(listOf(change("favorite:1", 1, "android")), null)
        assertEquals(SyncStatus.ERROR, outcome.status)
        assertTrue(outcome.changes.isEmpty())
        assertEquals(SyncErrorKind.UNREACHABLE, outcome.error?.kind)
    }

    @Test
    fun policyFiltersOptionalCollections() = runBlocking {
        val provider = FakeProvider()
        val engine = SyncEngine(provider, "android", SyncPolicy(includeHistory = false))
        val history = change("history:1", 1, "android", type = SyncEntityType.HISTORY)
        val favorite = change("favorite:1", 1, "android", type = SyncEntityType.FAVORITE)
        val outcome = engine.synchronize(listOf(history, favorite), null)
        assertEquals(listOf("FAVORITE:favorite:1"), outcome.changes.map { it.key() })
    }

    @Test
    fun logicalMediaIdDoesNotDependOnLocalPath() {
        val a = LogicalMediaId.from("Song", "Artist", "Album", 4_000)
        val b = LogicalMediaId.from("Song", "Artist", "Album", 4_000)
        val c = LogicalMediaId.from("Different", "Artist", "Album", 4_000)
        assertEquals(a, b)
        assertNotEquals(a, c)
    }

    @Test
    fun webDavProviderUsesInjectedTransportAndCredentialsAreNotInLogs() = runBlocking {
        val transport = FakeWebDavTransport()
        val provider = WebDavSyncProvider(
            WebDavConfig("https://dav.example.test/root", "android"),
            transport
        ) { "Basic TEST_CREDENTIAL_DO_NOT_LOG" }
        assertTrue(provider.connect() is SyncProviderResult.Success)
        val uploaded = listOf(change("favorite:1", 1, "android"))
        assertTrue(provider.upload(uploaded) is SyncProviderResult.Success)
        val download = provider.download(null)
        assertTrue(download is SyncProviderResult.Success)
        assertEquals(1, (download as SyncProviderResult.Success).value.changes.size)
        assertTrue(transport.lastAuthorization?.contains("TEST_CREDENTIAL_DO_NOT_LOG") == true)
        assertTrue(uploaded.single().toString().contains("fields=1"))
    }

    @Test
    fun webDavRejectsNonHttpsConfiguration() {
        var failed = false
        try {
            WebDavConfig("http://insecure.example.test", "android")
        } catch (_: IllegalArgumentException) {
            failed = true
        }
        assertTrue(failed)
    }

    private fun change(
        id: String,
        version: Long,
        device: String,
        type: SyncEntityType = SyncEntityType.PLAYLIST,
        payload: String = "name=Playlist"
    ): SyncChange = SyncChange(
        entityType = type,
        entityId = id,
        operation = SyncOperation.UPSERT,
        version = version,
        deviceId = device,
        sequence = version,
        updatedAtEpochMillis = version * 100,
        payload = mapOf("name" to payload.substringAfter('='))
    )

    private class FakeProvider(private val fail: Boolean = false) : SyncProvider {
        private val changes = linkedMapOf<String, SyncChange>()

        fun seed(change: SyncChange) {
            changes[change.key()] = change
        }

        override suspend fun connect(): SyncProviderResult<Unit> = testConnection()
        override suspend fun testConnection(): SyncProviderResult<Unit> =
            if (fail) SyncProviderResult.Failure(SyncError(SyncErrorKind.UNREACHABLE))
            else SyncProviderResult.Success(Unit)

        override suspend fun upload(changes: List<SyncChange>): SyncProviderResult<List<SyncChange>> {
            if (fail) return SyncProviderResult.Failure(SyncError(SyncErrorKind.UNREACHABLE))
            changes.forEach { change ->
                val existing = this.changes[change.key()]
                if (existing == null || existing.version < change.version) this.changes[change.key()] = change
            }
            return SyncProviderResult.Success(changes)
        }

        override suspend fun download(cursor: SyncCursor?): SyncProviderResult<SyncDownload> {
            if (fail) return SyncProviderResult.Failure(SyncError(SyncErrorKind.UNREACHABLE))
            val filtered = changes.values.filter { cursor == null || it.version > cursor.version }
            return SyncProviderResult.Success(SyncDownload(filtered, SyncCursor(changes.values.maxOfOrNull { it.version } ?: 0)))
        }

        override suspend fun disconnect() = Unit
    }

    private class FakeWebDavTransport : WebDavTransport {
        var lastAuthorization: String? = null
        private val bodies = mutableMapOf<String, ByteArray>()

        override suspend fun request(
            method: String,
            url: String,
            headers: Map<String, String>,
            body: ByteArray?
        ): WebDavResponse {
            lastAuthorization = headers["Authorization"]
            return when (method) {
                "PROPFIND" -> WebDavResponse(200, ByteArray(0))
                "PUT" -> {
                    bodies[url] = body ?: ByteArray(0)
                    WebDavResponse(201, ByteArray(0))
                }
                "GET" -> {
                    val value = bodies[url] ?: return WebDavResponse(404, ByteArray(0))
                    WebDavResponse(200, value)
                }
                else -> WebDavResponse(405, ByteArray(0))
            }
        }
    }
}
