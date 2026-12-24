package com.musicfusion.watch

/**
 * Playback state reported by the watch's own Media3 engine. This watch is an
 * independent client; there is no phone-remote state and no cross-device
 * message protocol.
 */
enum class WatchPlaybackState {
    IDLE,
    PLAYING,
    PAUSED,
    STOPPED,
    COMPLETED,
    ERROR
}
