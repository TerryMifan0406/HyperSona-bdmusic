package com.musicfusion.platform.kugou

/**
 * One user-uploaded track returned by MD3Music's `/user/cloud` route.
 *
 * The cloud list uses a different shape from regular playlists: `kv_id` is the
 * cloud file identifier and the display name can come from `filename`.
 */
class KugouCloudDriveTrack(
    val title: String,
    val artist: String,
    val hash: String?,
    val albumAudioId: String? = null,
    val albumId: String? = null,
    val audioId: String? = null,
    val kvId: String? = null,
    val filename: String? = null,
    val fileSizeBytes: Long = 0L,
    val durationMs: Long? = null,
    val coverUrl: String? = null,
) {
    fun stableId(): String =
        hash?.takeIf { it.isNotBlank() }
            ?: kvId?.takeIf { it.isNotBlank() }?.let { "kv:$it" }
            ?: "$title|$artist"

    fun safeString(): String =
        "KugouCloudDriveTrack(titleLength=${title.length},artistLength=${artist.length}," +
            "fileSize=$fileSizeBytes,hasHash=${!hash.isNullOrBlank()})"

    override fun toString(): String = safeString()
}

class KugouCloudDrivePage(
    val items: List<KugouCloudDriveTrack>,
    val page: Int,
    val pageSize: Int,
    val usedBytes: Long?,
    val quotaBytes: Long?,
    val total: Int,
    val hasMore: Boolean,
) {
    fun safeString(): String =
        "KugouCloudDrivePage(items=${items.size},page=$page,pageSize=$pageSize," +
            "total=$total,hasMore=$hasMore)"

    override fun toString(): String = safeString()
}
