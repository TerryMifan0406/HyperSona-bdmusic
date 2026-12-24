package com.musicfusion.platform.kugou

import com.musicfusion.network.JsonValue

internal data class KugouSelectedPlaybackUrl(
    val url: String,
    val quality: String,
    val bitrate: Int?,
    val extension: String?,
)

/**
 * md3Music playback URL protocols:
 * - `song_url_new.rs` -> `/v6/priv_url` (VIP/full-quality tracker)
 * - `song_url.rs` -> `/v5/url` (standard trackercdn resolver)
 */
internal object KugouPlaybackProtocol {
    val QUALITIES = listOf(
        "128",
        "320",
        "flac",
        "high",
        "multitrack",
        "viper_atmos",
        "viper_tape",
        "viper_clear",
        "super",
    )

    fun buildPrivUrlBody(
        clienttimeMs: Long,
        track: KugouCloudTrack,
        hash: String,
        credential: KugouApiCredential?,
        freePart: Boolean,
    ): String {
        val normalizedHash = hash.lowercase()
        val userId = userIdNumber(credential)
        val trackerMid = credential?.mid
            ?.takeIf { it.isNotBlank() && it != "-" }
            ?: "undefined"
        val vipToken = credential?.vipToken.orEmpty()
        val cookieVipType = credential?.vipType ?: 0
        val vipType = if (vipToken.isBlank()) {
            cookieVipType
        } else if (cookieVipType != 0) {
            cookieVipType
        } else {
            6
        }
        val trackerKey = signKey(
            hash = normalizedHash,
            mid = trackerMid,
            userId = userId.toString(),
            appid = "3116",
        )
        return buildString {
            append("{\"area_code\":\"1\",\"behavior\":\"play\",\"qualities\":[")
            QUALITIES.forEachIndexed { index, quality ->
                if (index > 0) append(',')
                append('"').append(quality).append('"')
            }
            append("],\"resource\":{")
            track.albumAudioId?.takeIf { it.isNotBlank() }?.let {
                append("\"album_audio_id\":\"")
                append(jsonEscapeForKugou(it))
                append("\",")
            }
            append("\"collect_list_id\":\"3\",\"collect_time\":")
            append(clienttimeMs)
            append(",\"hash\":\"")
            append(jsonEscapeForKugou(normalizedHash))
            append("\",\"id\":0,\"page_id\":1,\"type\":\"audio\"},")
            append("\"token\":\"")
            append(jsonEscapeForKugou(credential?.token.orEmpty()))
            append("\",\"tracker_param\":{\"all_m\":1,\"auth\":\"\",\"is_free_part\":")
            append(if (freePart) 1 else 0)
            append(",\"key\":\"")
            append(trackerKey)
            append("\",\"module_id\":0,\"need_climax\":1,\"need_xcdn\":1,")
            append("\"open_time\":\"\",\"pid\":\"411\",\"pidversion\":\"3001\",")
            append("\"priv_vip_type\":\"6\",\"viptoken\":\"")
            append(jsonEscapeForKugou(vipToken))
            append("\"},\"userid\":\"")
            append(userId)
            append("\",\"vip\":")
            append(vipType)
            append('}')
        }
    }

    fun buildV5Params(
        track: KugouCloudTrack,
        hash: String,
        quality: String,
        credential: KugouApiCredential?,
        freePart: Boolean,
    ): LinkedHashMap<String, String> {
        val normalizedHash = hash.lowercase()
        val safeQuality = quality.takeIf { it in QUALITIES } ?: "128"
        val userId = userIdNumber(credential)
        val mid = credential?.mid?.takeIf { it.isNotBlank() } ?: "-"
        val key = signKey(
            hash = normalizedHash,
            mid = mid,
            userId = userId.toString(),
            appid = "3116",
        )
        return linkedMapOf(
            "album_id" to (track.albumId?.toLongOrNull() ?: 0L).toString(),
            "area_code" to "1",
            "hash" to normalizedHash,
            "ssa_flag" to "is_fromtrack",
            "version" to "11430",
            "page_id" to "967177915",
            "quality" to safeQuality,
            "album_audio_id" to (track.albumAudioId?.toLongOrNull() ?: 0L).toString(),
            "behavior" to "play",
            "pid" to "411",
            "cmd" to "26",
            "pidversion" to "3001",
            "IsFreePart" to if (freePart) "1" else "0",
            "ppage_id" to "356753938,823673182,967485191",
            "cdnBackup" to "1",
            "module" to "",
            "clientver" to "11430",
            "key" to key,
        )
    }

    fun signKey(
        hash: String,
        mid: String,
        userId: String,
        appid: String,
    ): String {
        val safeAppId = appid.ifBlank { "3116" }
        val safeUserId = userId.ifBlank { "0" }
        return md5HexUtf8(
            "$hash$SIGN_KEY_STR$safeAppId$mid$safeUserId"
        )
    }

    fun extractPlaybackData(root: JsonValue.ObjectValue): JsonValue.ObjectValue? =
        when (val data = root.get("data")) {
            is JsonValue.ObjectValue -> data
            is JsonValue.ArrayValue ->
                data.values().firstOrNull() as? JsonValue.ObjectValue
            else -> root
        }

    fun selectPrivUrl(
        data: JsonValue.ObjectValue,
        requestedQuality: String,
    ): KugouSelectedPlaybackUrl? {
        if (data.rawInt("priv_status") == 0) return null
        if (data.hasFailProcess()) return null
        val fileSize = data.longAny("fileSize", "file_size") ?: 0L
        if (fileSize in 1 until TRIAL_FILE_SIZE_BYTES) return null
        val urls = data.urlStrings() ?: return null
        if (urls.isEmpty()) return null
        val desiredIndex = QUALITIES.indexOf(requestedQuality).takeIf { it >= 0 } ?: 0
        var index = desiredIndex.coerceAtMost(urls.lastIndex)
        while (index > 0 && urls[index].isBlank()) index--
        val url = urls[index].takeIf { it.isNotBlank() } ?: return null
        val actualQuality = if (urls.size > 1 && desiredIndex == index) {
            QUALITIES[index]
        } else {
            qualityFromBitrate(data, requestedQuality)
        }
        return selected(data, url, actualQuality)
    }

    fun selectV5Url(
        data: JsonValue.ObjectValue,
        requestedQuality: String,
    ): KugouSelectedPlaybackUrl? {
        if (data.hasFailProcess()) return null
        val url = data.urlStrings()?.firstOrNull { it.isNotBlank() } ?: return null
        val hasBitrate = (data.num("bitRate") ?: data.num("bit_rate"))
            ?.toDoubleOrNull()
            ?.let { it > 0.0 }
            ?: false
        val actualQuality = if (hasBitrate) {
            qualityFromBitrate(data, requestedQuality)
        } else {
            requestedQuality.takeIf { it in QUALITIES } ?: "128"
        }
        return selected(data, url, actualQuality)
    }

    fun qualityFromBitrate(
        data: JsonValue.ObjectValue,
        fallback: String,
    ): String {
        val fileSize = data.num("fileSize") ?: data.num("file_size")
        val timeLength = data.num("timeLength") ?: data.num("time_length")
        var bps = if (
            fileSize != null &&
            timeLength != null &&
            fileSize.toDoubleOrNull() != null &&
            timeLength.toDoubleOrNull() != null
        ) {
            fileSize.toDouble() * 8.0 / timeLength.toDouble()
        } else {
            0.0
        }
        if (bps <= 0.0) {
            bps = (data.num("bitRate") ?: data.num("bit_rate"))
                ?.toDoubleOrNull()
                ?: 0.0
            if (bps in 0.0..999.999) bps *= 1000.0
        }
        val kbps = bps / 1000.0
        val extension = (data.str("extName") ?: data.str("extname"))
            ?.lowercase()
            .orEmpty()
        if (extension in LOSSLESS_CONTRADICTIONS) {
            return if (kbps <= 200.0) "128" else "320"
        }
        if (kbps <= 200.0) return "128"
        if (kbps <= 500.0) return "320"
        if (kbps > 1500.0) return "high"
        return "flac"
    }

    fun userIdNumber(credential: KugouApiCredential?): Long =
        credential?.userId?.trim()?.toLongOrNull() ?: 0L

    private fun selected(
        data: JsonValue.ObjectValue,
        url: String,
        quality: String,
    ): KugouSelectedPlaybackUrl {
        val rawBitrate = data.rawInt("bitRate") ?: data.rawInt("bit_rate")
        val bitrate = rawBitrate?.let { if (it >= 1_000) it / 1_000 else it }
        return KugouSelectedPlaybackUrl(
            url = url.trim(),
            quality = quality,
            bitrate = bitrate,
            extension = data.str("extName") ?: data.str("extname"),
        )
    }

    private fun JsonValue.ObjectValue.urlStrings(): List<String>? =
        when (val value = get("url")) {
            is JsonValue.StringValue -> listOf(value.value())
            is JsonValue.ArrayValue -> value.values().map { item ->
                (item as? JsonValue.StringValue)?.value().orEmpty()
            }
            else -> null
        }

    private fun JsonValue.ObjectValue.hasFailProcess(): Boolean =
        when (val value = get("fail_process")) {
            is JsonValue.ArrayValue -> value.values().any {
                (it as? JsonValue.StringValue)?.value()?.isNotBlank() == true
            }
            is JsonValue.StringValue -> value.value().isNotBlank()
            else -> false
        }

    private fun JsonValue.ObjectValue.str(name: String): String? =
        (get(name) as? JsonValue.StringValue)?.value()

    private fun JsonValue.ObjectValue.num(name: String): String? =
        when (val value = get(name)) {
            is JsonValue.NumberValue ->
                if (value.value % 1.0 == 0.0) value.value.toLong().toString() else value.value.toString()
            is JsonValue.StringValue -> value.value()
            else -> null
        }

    private fun JsonValue.ObjectValue.rawInt(name: String): Int? =
        when (val value = get(name)) {
            is JsonValue.NumberValue -> value.value.toInt()
            is JsonValue.StringValue -> value.value().trim().toIntOrNull()
            else -> null
        }

    private fun JsonValue.ObjectValue.longAny(vararg names: String): Long? {
        for (name in names) {
            when (val value = get(name)) {
                is JsonValue.NumberValue -> return value.value.toLong()
                is JsonValue.StringValue ->
                    value.value().trim().toLongOrNull()?.let { return it }
                else -> Unit
            }
        }
        return null
    }

    private const val SIGN_KEY_STR = "185672dd44712f60bb1736df5a377e82"
    private const val TRIAL_FILE_SIZE_BYTES = 200L * 1024L
    private val LOSSLESS_CONTRADICTIONS = setOf("ogg", "mp3", "aac", "m4a", "wma")
}
