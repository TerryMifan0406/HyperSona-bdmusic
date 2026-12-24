package com.musicfusion.ui.library

import com.musicfusion.ui.model.Playlist
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LocalLibraryRepositoryTest {

    @Test
    fun remoteHistorySurvivesReloadImportAndEscapedMetadata() = runBlocking {
        val local = LocalAudioFile.create("C:/history/local.wav", "local.wav", 100, null)
        val store = FakeStore(listOf(local))
        val library = LocalLibraryRepository(store)
        library.initialize()
        val remote = com.musicfusion.ui.model.Track(
            id = "netease:123", title = "title\twith\nlines\\", artist = "歌手", album = "专辑",
            durationMs = 240000, format = "online", fileSizeBytes = 0, hasArtwork = true,
            isRemote = true, remoteHash = "123", remoteAlbumId = "456",
            remoteCoverUrl = "https://example.test/cover.jpg",
        )
        library.recordPlayed(remote)
        library.recordPlayed(local.id)
        library.recordPlayed(remote)
        assertEquals(listOf(remote.id, local.id), library.snapshot.value.recentTrackIds)
        assertEquals(1, library.snapshot.value.recentRemoteTracks.size)
        library.importFiles(listOf(local))
        val reloaded = LocalLibraryRepository(store)
        reloaded.initialize()
        assertEquals(listOf(remote.id, local.id), reloaded.recentTracks().map { it.id })
        assertEquals(remote, reloaded.snapshot.value.track(remote.id))
        assertEquals(listOf(local.id), reloaded.tracks().map { it.id })
    }

    @Test
    fun recoveredHistoryArtworkSurvivesReplayWithoutChangingHistoryOrder() = runBlocking {
        val store = FakeStore(emptyList())
        val library = LocalLibraryRepository(store)
        library.initialize()
        val old = com.musicfusion.ui.model.Track(
            "qq:old", "旧歌", "歌手", "专辑", 120_000L, "ONLINE", 0L, false, isRemote = true,
        )
        val recent = old.copy(id = "netease:new")
        val url = "https://example.test/album.jpg"
        library.recordPlayed(old)
        library.recordPlayed(recent)
        library.rememberHistoryCover(old.id, url)
        assertEquals(listOf(recent.id, old.id), library.snapshot.value.recentTrackIds)
        library.recordPlayed(old)
        library.recordPlayed(recent)
        val restored = LocalLibraryRepository(store).also { it.initialize() }
        assertEquals(listOf(recent.id, old.id), restored.recentTracks().map { it.id })
        val restoredOld = restored.snapshot.value.track(old.id)
        assertEquals(url, restoredOld?.remoteCoverUrl)
        assertTrue(restoredOld?.hasArtwork == true)
        assertNull(restored.snapshot.value.track(recent.id)?.remoteCoverUrl)
    }

    @Test
    fun remoteHistoryIsBoundedAndKeepsLatestMetadata() = runBlocking {
        val store = FakeStore(emptyList())
        val library = LocalLibraryRepository(store)
        library.initialize()
        repeat(62) { index ->
            library.recordPlayed(com.musicfusion.ui.model.Track(
                "kugou:$index", "song-$index", "artist", "album", 1000, "online", 0, false,
                isRemote = true, remoteHash = "hash-$index",
            ))
        }
        val updated = library.snapshot.value.track("kugou:61")!!.copy(title = "updated")
        library.recordPlayed(updated)
        val reloaded = LocalLibraryRepository(store)
        reloaded.initialize()
        assertEquals(50, reloaded.snapshot.value.recentTrackIds.size)
        assertEquals(50, reloaded.snapshot.value.recentRemoteTracks.size)
        assertNull(reloaded.snapshot.value.track("kugou:0"))
        assertEquals("updated", reloaded.recentTracks().first().title)
        assertTrue(reloaded.tracks().isEmpty())
        assertEquals("酷狗音乐", updated.sourceLabel)
    }

    @Test
    fun legacyStateAndMalformedRemoteRowsRemainReadable() {
        val decoded = LibraryCodec.decode("T\tlocal\tsong\tartist\talbum\t100\twav\t200\t0\nR\tlocal\nO\tbroken\n")
        assertEquals("local", decoded.tracks.single().id)
        assertEquals(listOf("local"), decoded.recentTrackIds)
        assertTrue(decoded.recentRemoteTracks.isEmpty())
    }

    @Test
    fun importsDeduplicatesAndPersistsFavoritesAndPlaylists() = runBlocking {
        val file = LocalAudioFile.create(
            path = "C:/private/music/tone.wav",
            displayName = "tone.wav",
            sizeBytes = 100,
            metadataBytes = null
        )
        val store = FakeStore(listOf(file))
        val library = LocalLibraryRepository(store)
        library.initialize()
        assertEquals(1, library.tracks().size)
        assertEquals("tone", library.tracks().single().title)
        assertFalse(library.tracks().single().isFavorite)
        assertFalse(file.toString().contains("private"))

        library.importFiles(listOf(file))
        assertEquals(1, library.tracks().size)

        library.toggleFavorite(file.id)
        assertTrue(library.tracks().single().isFavorite)
        assertEquals(listOf(file.id), library.favorites().map { it.id })

        val playlist = library.createPlaylist("夜间")
        assertNotNull(playlist)
        library.addToPlaylist(playlist.id, file.id)
        library.addToPlaylist(playlist.id, file.id)
        assertEquals(listOf(file.id), library.snapshot.value.playlist(playlist.id)?.trackIds)

        library.recordPlayed(file.id)
        assertEquals(listOf(file.id), library.recentTracks().map { it.id })

        val reloaded = LocalLibraryRepository(store)
        reloaded.initialize()
        assertTrue(reloaded.tracks().single().isFavorite)
        assertEquals("夜间", reloaded.snapshot.value.playlists.single().name)
        assertEquals(listOf(file.id), reloaded.snapshot.value.playlists.single().trackIds)
    }

    @Test
    fun searchIsLocalAndCaseInsensitive() = runBlocking {
        val a = LocalAudioFile.create("C:/a/alpha.mp3", "alpha.mp3", 10, null)
        val b = LocalAudioFile.create("C:/b/beta.mp3", "beta.mp3", 10, null)
        val library = LocalLibraryRepository(FakeStore(listOf(a, b)))
        library.initialize()
        assertEquals(listOf("alpha"), library.searchTracks("ALP").map { it.title })
        assertEquals(emptyList(), library.searchPlaylists("nothing"))
    }

    @Test
    fun missingFileAndLyricsDegradeSafely() = runBlocking {
        val file = LocalAudioFile.create("C:/a/empty.mp3", "empty.mp3", 0, null, sidecarLyrics = "[00:00.00]line")
        val library = LocalLibraryRepository(FakeStore(listOf(file)))
        library.initialize()
        val track = library.tracks().single()
        assertEquals(0, track.durationMs)
        assertEquals(1, library.lyricsFor(track.id)?.lines?.size)
        assertNotNull(library.playbackMedia(track.id))
        assertNull(library.playbackMedia("missing"))
    }

    private class FakeStore(
        private var files: List<LocalAudioFile>,
        private var state: String? = null
    ) : LocalFileStore {
        override suspend fun scanExisting(): List<LocalAudioFile> = files
        override suspend fun readState(): String? = state
        override suspend fun writeState(text: String) {
            state = text
        }
    }
}
