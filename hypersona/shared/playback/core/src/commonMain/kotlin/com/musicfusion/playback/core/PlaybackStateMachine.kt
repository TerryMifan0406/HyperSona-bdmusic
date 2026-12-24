package com.musicfusion.playback.core

import com.musicfusion.core.model.SafeCode
import com.musicfusion.playback.api.PlaybackErrorKind
import com.musicfusion.playback.api.PlaybackResult
import com.musicfusion.playback.api.PlaybackState

enum class PlaybackEvent {
    BEGIN_INIT,
    PREPARED,
    PLAY,
    PAUSE,
    RESUME,
    STOP,
    BUFFERING,
    COMPLETED,
    FAIL,
    RELEASE
}

class PlaybackStateMachine(initialState: PlaybackState = PlaybackState.IDLE) {
    private var currentState: PlaybackState = initialState

    val state: PlaybackState get() = currentState

    fun transition(event: PlaybackEvent): PlaybackResult<PlaybackState> {
        if (currentState == PlaybackState.RELEASED && event != PlaybackEvent.RELEASE) {
            return failure(SafeCode.INPUT_INVALID, PlaybackErrorKind.RELEASED)
        }
        if (event == PlaybackEvent.RELEASE) {
            currentState = PlaybackState.RELEASED
            return PlaybackResult.Success(currentState)
        }
        val next = when (event) {
            PlaybackEvent.BEGIN_INIT ->
                if (currentState == PlaybackState.IDLE) PlaybackState.INITIALIZING else null
            PlaybackEvent.PREPARED ->
                if (currentState == PlaybackState.INITIALIZING || currentState == PlaybackState.PREPARING) PlaybackState.READY else null
            PlaybackEvent.PLAY ->
                if (currentState in setOf(PlaybackState.READY, PlaybackState.PAUSED, PlaybackState.STOPPED, PlaybackState.COMPLETED)) PlaybackState.PLAYING else null
            PlaybackEvent.PAUSE ->
                if (currentState == PlaybackState.PLAYING || currentState == PlaybackState.BUFFERING) PlaybackState.PAUSED else null
            PlaybackEvent.RESUME ->
                if (currentState == PlaybackState.PAUSED) PlaybackState.PLAYING else null
            PlaybackEvent.STOP ->
                if (currentState in setOf(PlaybackState.PLAYING, PlaybackState.PAUSED, PlaybackState.BUFFERING, PlaybackState.READY)) PlaybackState.STOPPED else null
            PlaybackEvent.BUFFERING ->
                if (currentState == PlaybackState.PLAYING) PlaybackState.BUFFERING else null
            PlaybackEvent.COMPLETED ->
                if (currentState == PlaybackState.PLAYING) PlaybackState.COMPLETED else null
            PlaybackEvent.FAIL ->
                if (currentState != PlaybackState.RELEASED && currentState != PlaybackState.ERROR) PlaybackState.ERROR else null
            PlaybackEvent.RELEASE -> PlaybackState.RELEASED
        }
        if (next == null) return failure(SafeCode.INPUT_INVALID, PlaybackErrorKind.INVALID_STATE)
        currentState = next
        return PlaybackResult.Success(next)
    }

    fun markPreparing(): PlaybackResult<PlaybackState> {
        if (currentState != PlaybackState.INITIALIZING) {
            return failure(SafeCode.INPUT_INVALID, PlaybackErrorKind.INVALID_STATE)
        }
        currentState = PlaybackState.PREPARING
        return PlaybackResult.Success(currentState)
    }

    private fun failure(code: SafeCode, kind: PlaybackErrorKind): PlaybackResult.Failure =
        PlaybackResult.Failure(code, kind)
}
