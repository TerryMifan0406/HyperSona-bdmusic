package com.musicfusion.platform

import com.musicfusion.auth.AuthenticationProvider

class PlatformAccountId(val provider: AuthenticationProvider, val value: String) {
    init { require(value.isNotBlank()) { "account id required" } }
    fun safeString(): String = "PlatformAccountId(provider=$provider,idLength=${value.length})"
    override fun toString(): String = safeString()
}

class PlatformAccount(
    val accountId: PlatformAccountId,
    val displayName: String?,
    val avatarUrl: String? = null
) {
    fun safeString(): String =
        "PlatformAccount(id=$accountId,displayNameLength=${displayName?.length ?: 0},hasAvatar=${avatarUrl != null})"
    override fun toString(): String = safeString()
}

class PlatformTrack(
    val platform: AuthenticationProvider,
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val artworkUrl: String? = null
) {
    init {
        require(trackId.isNotBlank()) { "track id required" }
        require(durationMs >= 0) { "invalid duration" }
    }
    fun safeString(): String =
        "PlatformTrack(platform=$platform,idLength=${trackId.length},titleLength=${title.length},duration=$durationMs)"
    override fun toString(): String = safeString()
}

class PlatformPlaylist(
    val platform: AuthenticationProvider,
    val playlistId: String,
    val name: String,
    val trackIds: List<String>
) {
    fun safeString(): String =
        "PlatformPlaylist(platform=$platform,idLength=${playlistId.length},nameLength=${name.length},tracks=${trackIds.size})"
    override fun toString(): String = safeString()
}

class PlatformPlaybackSource(
    val track: PlatformTrack,
    val url: String,
    val expiresAtEpochMillis: Long?,
    val drmProtected: Boolean
) {
    fun safeString(): String =
        "PlatformPlaybackSource(track=${track.trackId},urlPresent=${url.isNotBlank()},drm=$drmProtected)"
    override fun toString(): String = safeString()
}

enum class PlatformPlaybackEndReason { COMPLETED, STOPPED, FAILED, APP_EXIT, DISCONNECTED, UNKNOWN }

enum class PlaybackUploadStatus { PENDING, UPLOADING, UPLOADED, FAILED, EXPIRED, DUPLICATE }

class PlatformPlaybackEvent(
    val sessionId: String,
    val platform: AuthenticationProvider,
    val accountId: PlatformAccountId,
    val trackId: String,
    val deviceId: String,
    val startedAtEpochMillis: Long,
    val endedAtEpochMillis: Long?,
    val actualPlayedDurationMs: Long,
    val pauseDurationMs: Long,
    val seekCount: Int,
    val endReason: PlatformPlaybackEndReason,
    var uploadStatus: PlaybackUploadStatus = PlaybackUploadStatus.PENDING
) {
    init {
        require(actualPlayedDurationMs >= 0) { "invalid played duration" }
        require(pauseDurationMs >= 0) { "invalid pause duration" }
        require(seekCount >= 0) { "invalid seek count" }
    }

    fun dedupeKey(): String =
        "$platform|${accountId.value}|$trackId|$deviceId|$sessionId"

    fun safeString(): String =
        "PlatformPlaybackEvent(session=$sessionId,platform=$platform,trackIdLength=${trackId.length}," +
            "device=$deviceId,played=$actualPlayedDurationMs,pauses=$pauseDurationMs,seeks=$seekCount," +
            "reason=$endReason,status=$uploadStatus)"
    override fun toString(): String = safeString()
}

interface PlatformAccountClient {
    suspend fun accountProfile(): PlatformResult<PlatformAccount>
    suspend fun playlists(): PlatformResult<List<PlatformPlaylist>>
    suspend fun playlistTracks(playlistId: String): PlatformResult<List<PlatformTrack>>
    suspend fun favorites(): PlatformResult<List<PlatformTrack>>
    suspend fun recentPlayed(): PlatformResult<List<PlatformTrack>>
    suspend fun playbackSource(trackId: String): PlatformResult<PlatformPlaybackSource>
    suspend fun reportPlayback(event: PlatformPlaybackEvent): PlatformResult<Unit>
}

/**
 * Strict default until a real platform protocol is verified. Mock implementations
 * are allowed only in tests and must never be installed as a production client.
 */
object UnsupportedPlatformAccountClient : PlatformAccountClient {
    private fun <T> unsupported(): PlatformResult<T> =
        PlatformResult.Failure(com.musicfusion.core.model.SafeCode.INPUT_INVALID, PlatformFailureKind.UNSUPPORTED)

    override suspend fun accountProfile() = unsupported<PlatformAccount>()
    override suspend fun playlists() = unsupported<List<PlatformPlaylist>>()
    override suspend fun playlistTracks(playlistId: String) = unsupported<List<PlatformTrack>>()
    override suspend fun favorites() = unsupported<List<PlatformTrack>>()
    override suspend fun recentPlayed() = unsupported<List<PlatformTrack>>()
    override suspend fun playbackSource(trackId: String) = unsupported<PlatformPlaybackSource>()
    override suspend fun reportPlayback(event: PlatformPlaybackEvent) = unsupported<Unit>()
}
