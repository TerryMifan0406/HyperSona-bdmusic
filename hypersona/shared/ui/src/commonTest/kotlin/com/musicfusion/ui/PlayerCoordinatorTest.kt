package com.musicfusion.ui

import com.musicfusion.playback.api.MediaSourceType
import com.musicfusion.playback.api.PlaybackCapabilities
import com.musicfusion.playback.api.PlaybackDevice
import com.musicfusion.playback.api.PlaybackEngine
import com.musicfusion.playback.api.PlaybackErrorKind
import com.musicfusion.playback.api.PlaybackListener
import com.musicfusion.playback.api.PlaybackMedia
import com.musicfusion.playback.api.PlaybackProgress
import com.musicfusion.playback.api.PlaybackResult
import com.musicfusion.playback.api.PlaybackState
import com.musicfusion.ui.library.LocalAudioFile
import com.musicfusion.ui.library.LocalFileStore
import com.musicfusion.ui.library.LocalLibraryRepository
import com.musicfusion.ui.model.RepeatMode
import com.musicfusion.ui.model.Track
import com.musicfusion.ui.player.PlayerCoordinator
import com.musicfusion.ui.player.RemoteMediaResolution
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayerCoordinatorTest {

    @Test
    fun mapsPlaybackStateProgressSeekAndQueueToUiState() = runBlocking {
        val first = LocalAudioFile.create("C:/a/first.mp3", "first.mp3", 10, null, "[00:01.00]first lyric")
        val second = LocalAudioFile.create("C:/b/second.mp3", "second.mp3", 10, null)
        val library = LocalLibraryRepository(FakeStore(listOf(first, second)))
        library.initialize()
        val engine = FakeEngine()
        val coordinator = PlayerCoordinator(engine, library)
        val tracks = library.tracks()
        val firstTrack = tracks.first { it.title == "first" }
        val secondTrack = tracks.first { it.title == "second" }

        coordinator.playTrack(firstTrack, tracks, 0)
        assertTrue(coordinator.state.value.hasTrack)
        assertEquals(PlaybackState.PLAYING, coordinator.state.value.playbackState)
        assertEquals(2, coordinator.state.value.queue.size)
        assertEquals(0, coordinator.state.value.queueIndex)

        engine.position = 1_500
        coordinator.onProgress(PlaybackProgress(1_500, 4_000, 2_000, true, 1f, 2_000))
        assertEquals(1_500, coordinator.state.value.positionMs)
        assertEquals(4_000, coordinator.state.value.durationMs)
        assertEquals(0, coordinator.state.value.currentLyricIndex)

        assertTrue(coordinator.seekToWithResult(2_500))
        assertEquals(2_500, coordinator.state.value.positionMs)
        assertEquals(2_500, engine.position)

        coordinator.togglePlayPause()
        assertEquals(PlaybackState.PAUSED, coordinator.state.value.playbackState)
        coordinator.togglePlayPause()
        assertEquals(PlaybackState.PLAYING, coordinator.state.value.playbackState)

        coordinator.next()
        assertEquals(secondTrack.id, coordinator.state.value.currentTrack?.id)
        assertEquals(1, coordinator.state.value.queueIndex)

        coordinator.cycleRepeat()
        assertEquals(RepeatMode.ALL, coordinator.state.value.repeatMode)
        coordinator.toggleShuffle()
        assertTrue(coordinator.state.value.shuffle)

        coordinator.release()
        assertEquals(PlaybackState.RELEASED, coordinator.state.value.playbackState)
        assertNull(coordinator.state.value.currentTrack)
        assertEquals(0, engine.listeners.size)
    }

    @Test
    fun prepareFailureSurfacesSafeMessageAndMissingEngineShowsUnavailable() = runBlocking {
        val file = LocalAudioFile.create("C:/a/fail.mp3", "fail.mp3", 10, null)
        val library = LocalLibraryRepository(FakeStore(listOf(file)))
        library.initialize()
        val engine = FakeEngine(prepareFailure = true)
        val coordinator = PlayerCoordinator(engine, library)
        coordinator.playTrack(library.tracks().single())
        assertEquals(PlaybackErrorKind.UNKNOWN, coordinator.state.value.errorKind)
        assertNotNull(coordinator.state.value.message)

        val unavailable = PlayerCoordinator(null, library)
        assertTrue(!unavailable.state.value.engineAvailable)
        unavailable.playTrack(library.tracks().single())
        assertTrue(unavailable.state.value.message != null)
    }

    @Test
    fun favoriteAndPlaylistChangesReachUiState() = runBlocking {
        val file = LocalAudioFile.create("C:/a/fav.mp3", "fav.mp3", 10, null)
        val library = LocalLibraryRepository(FakeStore(listOf(file)))
        library.initialize()
        val engine = FakeEngine()
        val coordinator = PlayerCoordinator(engine, library)
        val track = library.tracks().single()
        coordinator.playTrack(track)
        coordinator.toggleFavorite(track)
        delay(100)
        assertTrue(library.tracks().single().isFavorite)
        assertTrue(coordinator.state.value.currentTrack?.isFavorite == true)
        coordinator.release()
    }

    @Test
    fun playingEngineProgressIsPolledIntoUiState() = runBlocking {
        val file = LocalAudioFile.create("C:/a/progress.mp3", "progress.mp3", 10, null)
        val library = LocalLibraryRepository(FakeStore(listOf(file)))
        library.initialize()
        val engine = FakeEngine()
        val coordinator = PlayerCoordinator(engine, library)
        coordinator.playTrack(library.tracks().single())

        engine.position = 1_750
        delay(450)

        assertEquals(1_750, coordinator.state.value.positionMs)
        coordinator.release()
    }

    @Test
    fun remoteTrackResolvesThroughInjectedResolver() = runBlocking {
        val library = LocalLibraryRepository(FakeStore(emptyList()))
        library.initialize()
        val engine = FakeEngine()
        val remote = Track(
            id = "kugou:hash-1",
            title = "Online Song",
            artist = "Online Artist",
            album = "Online Album",
            durationMs = 180_000,
            format = "ONLINE",
            fileSizeBytes = 0,
            hasArtwork = false,
            isRemote = true,
            remoteHash = "HASH1",
            remoteAlbumAudioId = "123"
        )
        val coordinator = PlayerCoordinator(
            engine,
            library,
            remoteMediaResolver = {
                RemoteMediaResolution.Ready(
                    PlaybackMedia(
                        id = it.id,
                        title = it.title,
                        sourceType = MediaSourceType.REMOTE_URL,
                        remoteUrl = "https://cdn.example.test/audio.mp3"
                    )
                )
            }
        )
        coordinator.playTrack(remote, listOf(remote), 0)
        repeat(20) {
            if (coordinator.state.value.isPlaying) return@repeat
            delay(25)
        }
        assertEquals(remote.id, coordinator.state.value.currentTrack?.id)
        assertEquals(MediaSourceType.REMOTE_URL, engine.preparedMedia?.sourceType)
        assertTrue(coordinator.state.value.isPlaying)
        coordinator.release()
    }

    @Test
    fun remoteResolverFailureMessageReachesUiState() = runBlocking {
        val library = LocalLibraryRepository(FakeStore(emptyList()))
        library.initialize()
        val coordinator = PlayerCoordinator(
            FakeEngine(),
            library,
            remoteMediaResolver = {
                RemoteMediaResolution.Failure("在线音源不可用（pay_type=3）")
            }
        )
        val remote = Track(
            id = "kugou:paid",
            title = "Paid Song",
            artist = "Artist",
            album = "",
            durationMs = 0,
            format = "ONLINE",
            fileSizeBytes = 0,
            hasArtwork = false,
            isRemote = true
        )
        coordinator.playTrack(remote)
        repeat(20) {
            if (coordinator.state.value.message?.contains("pay_type=3") == true) return@repeat
            delay(25)
        }
        assertEquals(
            "在线音源不可用（pay_type=3）",
            coordinator.state.value.message
        )
        coordinator.release()
    }

    @Test
    fun retryableRemoteFailureRetriesBeforeShowingError() = runBlocking {
        val library = LocalLibraryRepository(FakeStore(emptyList()))
        library.initialize()
        val engine = FakeEngine()
        var attempts = 0
        val coordinator = PlayerCoordinator(
            engine,
            library,
            remoteMediaResolver = {
                attempts++
                if (attempts == 1) {
                    RemoteMediaResolution.RetryableFailure("在线音源不可用（url=missing）")
                } else {
                    RemoteMediaResolution.Ready(
                        PlaybackMedia(
                            id = it.id,
                            title = it.title,
                            sourceType = MediaSourceType.REMOTE_URL,
                            remoteUrl = "https://cdn.example.test/retry.mp3"
                        )
                    )
                }
            }
        )
        val remote = Track(
            id = "kugou:retry",
            title = "Retry Song",
            artist = "Artist",
            album = "",
            durationMs = 0,
            format = "ONLINE",
            fileSizeBytes = 0,
            hasArtwork = false,
            isRemote = true
        )
        coordinator.playTrack(remote)
        repeat(60) {
            if (coordinator.state.value.isPlaying) return@repeat
            delay(50)
        }
        assertTrue(attempts >= 2)
        assertTrue(coordinator.state.value.isPlaying)
        assertNull(coordinator.state.value.message)
        coordinator.release()
    }

    private class FakeStore(private val files: List<LocalAudioFile>) : LocalFileStore {
        private var state: String? = null
        override suspend fun scanExisting(): List<LocalAudioFile> = files
        override suspend fun readState(): String? = state
        override suspend fun writeState(text: String) {
            state = text
        }
    }

    private class FakeEngine(private val prepareFailure: Boolean = false) : PlaybackEngine {
        var stateValue: PlaybackState = PlaybackState.IDLE
        var position: Long = 0
        var preparedMedia: PlaybackMedia? = null
        val listeners = mutableListOf<PlaybackListener>()

        override fun prepare(media: PlaybackMedia): PlaybackResult<Unit> {
            preparedMedia = media
            return if (prepareFailure) PlaybackResult.Failure(
                com.musicfusion.core.model.SafeCode.PLAYBACK_FAILED,
                PlaybackErrorKind.UNKNOWN
            ) else {
                stateValue = PlaybackState.READY
                PlaybackResult.Success(Unit)
            }
        }

        override fun play(): PlaybackResult<Unit> {
            stateValue = PlaybackState.PLAYING
            listeners.forEach { it.onStateChanged(stateValue) }
            return PlaybackResult.Success(Unit)
        }

        override fun pause(): PlaybackResult<Unit> {
            stateValue = PlaybackState.PAUSED
            listeners.forEach { it.onStateChanged(stateValue) }
            return PlaybackResult.Success(Unit)
        }

        override fun resume(): PlaybackResult<Unit> = play()

        override fun stop(): PlaybackResult<Unit> {
            stateValue = PlaybackState.STOPPED
            listeners.forEach { it.onStateChanged(stateValue) }
            return PlaybackResult.Success(Unit)
        }

        override fun seekTo(positionMs: Long): PlaybackResult<Unit> {
            position = positionMs
            return PlaybackResult.Success(Unit)
        }

        override fun setVolume(volume: Float) = PlaybackResult.Success(Unit)
        override fun setMuted(muted: Boolean) = PlaybackResult.Success(Unit)
        override fun setPlaybackSpeed(speed: Float) = PlaybackResult.Success(Unit)
        override fun state(): PlaybackState = stateValue

        override fun progress(): PlaybackProgress = PlaybackProgress(
            positionMs = position,
            durationMs = 4_000,
            bufferedPositionMs = 2_000,
            isPlaying = stateValue == PlaybackState.PLAYING,
            speed = 1f,
            updatedAtEpochMillis = 2_000
        )

        override fun capabilities() = PlaybackCapabilities(true, true, true, false, true)
        override fun outputDevices() = PlaybackResult.Success(emptyList<PlaybackDevice>())
        override fun setOutputDevice(deviceId: String) = PlaybackResult.Success(Unit)
        override fun addListener(listener: PlaybackListener): PlaybackResult<Unit> {
            listeners += listener
            return PlaybackResult.Success(Unit)
        }

        override fun removeListener(listener: PlaybackListener): PlaybackResult<Unit> {
            listeners -= listener
            return PlaybackResult.Success(Unit)
        }

        override fun release(): PlaybackResult<Unit> {
            stateValue = PlaybackState.RELEASED
            return PlaybackResult.Success(Unit)
        }
    }
}
