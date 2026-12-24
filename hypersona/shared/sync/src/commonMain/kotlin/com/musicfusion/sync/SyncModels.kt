package com.musicfusion.sync

enum class SyncEntityType {
    TRACK_METADATA,
    PLAYLIST,
    FAVORITE,
    HISTORY,
    PROGRESS,
    PREFERENCE
}

enum class SyncOperation { UPSERT, DELETE }

enum class SyncStatus { IDLE, CONNECTING, SYNCING, SUCCESS, CONFLICT, ERROR, DISABLED }

enum class DeviceType { ANDROID_PHONE, ANDROID_TABLET, WINDOWS_DESKTOP, ANDROID_WATCH, UNKNOWN }

enum class DeviceStatus { ONLINE, OFFLINE, CONNECTING, SYNCING, ERROR, UNKNOWN }

data class DeviceInfo(
    val id: String,
    val name: String,
    val type: DeviceType,
    val status: DeviceStatus = DeviceStatus.UNKNOWN,
    val lastSeenEpochMillis: Long = 0L,
    val lastSyncEpochMillis: Long = 0L
) {
    fun safeString(): String = "DeviceInfo(id=$id,type=$type,status=$status)"
    override fun toString(): String = safeString()
}

enum class SyncErrorKind {
    NOT_CONFIGURED,
    AUTH_FAILED,
    UNREACHABLE,
    SERVER_ERROR,
    INVALID_RESPONSE,
    CONFLICT,
    CANCELLED,
    UNSUPPORTED
}

class SyncError(val kind: SyncErrorKind) {
    fun safeString(): String = "SyncError(kind=$kind)"
    override fun toString(): String = safeString()
}

data class SyncCursor(val version: Long = 0L)

/**
 * A sync change carries only logical media metadata and user library state.
 * It must never contain a device file path, Cookie, Token, QR content or
 * platform credential.
 */
class SyncChange(
    val entityType: SyncEntityType,
    val entityId: String,
    val operation: SyncOperation,
    val version: Long,
    val deviceId: String,
    val sequence: Long,
    val updatedAtEpochMillis: Long,
    val payload: Map<String, String> = emptyMap()
) {
    fun key(): String = "${entityType.name}:$entityId"

    fun safeString(): String =
        "SyncChange(type=$entityType,id=$entityId,op=$operation,version=$version,fields=${payload.size})"
    override fun toString(): String = safeString()

    fun sameContent(other: SyncChange): Boolean =
        operation == other.operation && payload == other.payload
}

data class SyncConflict(
    val key: String,
    val local: SyncChange,
    val remote: SyncChange
) {
    fun safeString(): String = "SyncConflict(key=$key,localVersion=${local.version},remoteVersion=${remote.version})"
    override fun toString(): String = safeString()
}

data class SyncPolicy(
    val includeHistory: Boolean = false,
    val includeProgress: Boolean = false,
    val includePreferences: Boolean = false
) {
    fun allows(type: SyncEntityType): Boolean = when (type) {
        SyncEntityType.HISTORY -> includeHistory
        SyncEntityType.PROGRESS -> includeProgress
        SyncEntityType.PREFERENCE -> includePreferences
        else -> true
    }
}

data class SyncOutcome(
    val status: SyncStatus,
    val cursor: SyncCursor,
    val changes: List<SyncChange>,
    val conflicts: List<SyncConflict>,
    val error: SyncError?
) {
    fun safeString(): String =
        "SyncOutcome(status=$status,cursor=${cursor.version},changes=${changes.size},conflicts=${conflicts.size},error=${error?.kind})"
    override fun toString(): String = safeString()
}

sealed interface SyncProviderResult<out T> {
    data class Success<T>(val value: T) : SyncProviderResult<T>
    data class Failure(val error: SyncError) : SyncProviderResult<Nothing>
}

data class SyncDownload(val changes: List<SyncChange>, val cursor: SyncCursor)

interface SyncProvider {
    suspend fun connect(): SyncProviderResult<Unit>
    suspend fun testConnection(): SyncProviderResult<Unit>
    suspend fun upload(changes: List<SyncChange>): SyncProviderResult<List<SyncChange>>
    suspend fun download(cursor: SyncCursor?): SyncProviderResult<SyncDownload>
    suspend fun disconnect()
}
