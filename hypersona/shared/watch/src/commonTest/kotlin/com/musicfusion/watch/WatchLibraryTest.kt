package com.musicfusion.watch

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WatchLibraryTest {

    @Test
    fun searchesTitleArtistAndAlbumIgnoringCase() {
        val library = WatchLibrary()
        library.addTrack(track("a", "Night Drive", "Aster", "Neon"))
        library.addTrack(track("b", "Morning", "Nova", "Drive"))
        assertEquals(listOf("a", "b"), library.search("drive").map { it.id })
        assertEquals(listOf("a"), library.search("ASTER").map { it.id })
        assertEquals(listOf("a"), library.search("neon").map { it.id })
        assertEquals(2, library.search("  ").size)
        assertTrue(library.search("missing").isEmpty())
    }

    @Test
    fun managesPlaylistsAndCascadesTrackDeletion() {
        val library = WatchLibrary()
        library.addTrack(track("a", "A", "Artist"))
        library.addTrack(track("b", "B", "Artist"))
        val playlist = library.createPlaylist(" 离线 ")
        assertEquals("离线", playlist.name)
        assertTrue(library.addToPlaylist(playlist.id, "a"))
        assertFalse(library.addToPlaylist(playlist.id, "a"))
        assertFalse(library.addToPlaylist(playlist.id, "missing"))
        assertEquals(listOf("a"), library.playlistTracks(playlist.id).map { it.id })
        assertTrue(library.renamePlaylist(playlist.id, "收藏"))
        assertFalse(library.renamePlaylist(playlist.id, " "))
        assertEquals("收藏", library.playlist(playlist.id)?.name)
        assertTrue(library.removeFromPlaylist(playlist.id, "a"))
        assertFalse(library.removeFromPlaylist(playlist.id, "a"))
        assertTrue(library.addToPlaylist(playlist.id, "b"))
        assertTrue(library.removeTrack("b"))
        assertTrue(library.playlistTracks(playlist.id).isEmpty())
        assertTrue(library.deletePlaylist(playlist.id))
        assertNull(library.playlist(playlist.id))
    }

    @Test
    fun favoritesAndRecentAreBoundedAndOrdered() {
        val library = WatchLibrary(maxRecent = 2)
        library.addTrack(track("a", "A", "Artist"))
        library.addTrack(track("b", "B", "Artist"))
        library.addTrack(track("c", "C", "Artist"))
        library.markPlayed("a")
        library.markPlayed("b")
        library.markPlayed("a")
        assertEquals(listOf("a", "b"), library.recent().map { it.id })
        library.markPlayed("c")
        assertEquals(listOf("c", "a"), library.recent().map { it.id })
        library.markPlayed("missing")
        assertEquals(listOf("c", "a"), library.recent().map { it.id })

        assertTrue(library.toggleFavorite("a"))
        assertTrue(library.isFavorite("a"))
        assertEquals(listOf("a"), library.favorites().map { it.id })
        assertFalse(library.toggleFavorite("a"))
        assertFalse(library.isFavorite("a"))
        library.toggleFavorite("b")
        library.removeTrack("b")
        assertTrue(library.favorites().isEmpty())
    }

    @Test
    fun offlineFilterRequiresALocalPath() {
        val library = WatchLibrary()
        library.addTrack(track("local", "Local", "Artist", localPath = "C:/watch/local.wav"))
        library.addTrack(
            track("cached", "Cached", "Artist", origin = WatchTrackOrigin.OFFLINE_CACHE, localPath = "C:/watch/cache.wav")
        )
        library.addTrack(track("broken", "Broken", "Artist", localPath = null))
        assertEquals(setOf("local", "cached"), library.offlineTracks().map { it.id }.toSet())
        assertFalse(library.track("broken")!!.offlinePlayable())
    }

    private fun track(
        id: String,
        title: String,
        artist: String,
        album: String = "",
        origin: WatchTrackOrigin = WatchTrackOrigin.LOCAL_FILE,
        localPath: String? = "C:/watch/$id.wav"
    ) = WatchTrack(
        id = id,
        title = title,
        artist = artist,
        album = album,
        durationMs = 4_000,
        localPath = localPath,
        origin = origin
    )
}
