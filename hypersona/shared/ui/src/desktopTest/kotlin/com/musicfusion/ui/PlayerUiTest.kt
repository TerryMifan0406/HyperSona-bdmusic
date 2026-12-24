package com.musicfusion.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import com.musicfusion.playback.api.PlaybackCapabilities
import com.musicfusion.playback.api.PlaybackState
import com.musicfusion.ui.components.MiniPlayer
import com.musicfusion.ui.components.PlaybackControls
import com.musicfusion.ui.components.SuperIslandPlayerCard
import com.musicfusion.ui.design.MfTheme
import com.musicfusion.ui.model.PlayerUiState
import com.musicfusion.ui.model.Track
import com.musicfusion.ui.screens.FullPlayerScreen
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class PlayerUiTest {

    private val track = Track(
        id = "t1",
        title = "Test Song",
        artist = "Test Artist",
        album = "Test Album",
        durationMs = 4_000,
        format = "WAV",
        fileSizeBytes = 1024,
        hasArtwork = false
    )

    @Test
    fun miniPlayerShowsEmptyState() = runComposeUiTest {
        setContent {
            MfTheme {
                MiniPlayer(
                    state = PlayerUiState(),
                    artworkBytes = null,
                    onExpand = {},
                    onPlayPause = {},
                    onNext = {}
                )
            }
        }
        onNodeWithText("还没有播放中的歌曲").assertExists()
    }

    @Test
    fun miniPlayerBindsPlayPause() = runComposeUiTest {
        var toggled = false
        setContent {
            MfTheme {
                MiniPlayer(
                    state = playingState(),
                    artworkBytes = null,
                    onExpand = {},
                    onPlayPause = { toggled = true },
                    onNext = {}
                )
            }
        }
        onNodeWithText("Test Song").assertExists()
        onNodeWithContentDescription("暂停").performClick()
        assertTrue(toggled)
    }

    @Test
    fun fullPlayerShowsControlsAndEmptyLyrics() = runComposeUiTest {
        var favorite = false
        setContent {
            MfTheme {
                FullPlayerScreen(
                    state = playingState(),
                    lyrics = null,
                    artworkBytes = null,
                    onBack = {},
                    onPlayPause = {},
                    onPrevious = {},
                    onNext = {},
                    onSeek = {},
                    onVolume = {},
                    onToggleMute = {},
                    onRepeat = {},
                    onShuffle = {},
                    onFavorite = { favorite = true },
                    onOpenQueue = {}
                )
            }
        }
        onNodeWithText("Test Song").assertExists()
        onNodeWithContentDescription("收藏").performClick()
        assertTrue(favorite)
        onNodeWithText("歌词").performClick()
        onNodeWithText("暂无歌词").assertExists()
    }

    @Test
    fun superIslandCardExpandsWithoutSystemIntegration() = runComposeUiTest {
        setContent {
            MfTheme {
                SuperIslandPlayerCard(
                    state = playingState(),
                    artworkBytes = null,
                    onPlayPause = {},
                    onExpand = {},
                    onSeek = {}
                )
            }
        }
        onNodeWithText("MusicFusion 正在播放").assertExists()
        onNodeWithContentDescription("展开播放卡片").performClick()
        onNodeWithText("打开完整播放器").assertExists()
    }

    @Test
    fun playbackControlsDispatchExplicitActions() = runComposeUiTest {
        var next = false
        var repeat = false
        setContent {
            MfTheme {
                PlaybackControls(
                    state = playingState(),
                    onPlayPause = {},
                    onPrevious = {},
                    onNext = { next = true },
                    onRepeat = { repeat = true },
                    onShuffle = {}
                )
            }
        }
        onNodeWithContentDescription("下一首").performClick()
        onNodeWithContentDescription("切换播放模式（当前 顺序播放）").performClick()
        assertTrue(next)
        assertTrue(repeat)
    }

    private fun playingState() = PlayerUiState(
        engineAvailable = true,
        playbackState = PlaybackState.PLAYING,
        currentTrack = track,
        queue = listOf(track),
        queueIndex = 0,
        positionMs = 1_000,
        durationMs = 4_000,
        isPlaying = true,
        capabilities = PlaybackCapabilities(true, true, true, false, true)
    )
}
